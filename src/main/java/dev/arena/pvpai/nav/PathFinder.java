package dev.arena.pvpai.nav;

import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.math.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Small 3D A* over walkable nodes. This is not a full voxel nav-mesh: it evaluates a bounded
 * neighbourhood around the start point, which is both fast enough to run on the client tick
 * budget and good enough to route around a wall, a pit or a lava pool in a fight.
 *
 * <p>Every node costs: flat movement 1, a step up 1.6, a drop 1.2, and hazards are either
 * forbidden or heavily penalised depending on configuration.
 */
public final class PathFinder {

    public static final class Options {
        public int maxNodes = 900;
        public int horizontalRadius = 10;
        public int verticalRadius = 4;
        public boolean allowHazards = false;
        public double hazardPenalty = 40.0;
        public double dropPenalty = 1.2;
        public double climbPenalty = 1.6;
        public boolean requireSupport = true;
        /**
         * Hard wall-clock ceiling for one search. The node cap alone was not enough: probing a
         * block is cheap in a test but can be a chunk lookup in the game, so 900 nodes could take
         * long enough to stutter or freeze a frame. A search that runs out of time returns the best
         * partial path, exactly as it does when it runs out of nodes.
         */
        public long timeBudgetNanos = 10_000_000L; // 10 ms
    }

    public record Path(List<Vec3> points, boolean complete, int nodesExplored) {
        public static final Path EMPTY = new Path(List.of(), false, 0);
        public Vec3 next() {
            if (points.size() < 2) return null;
            return points.get(1);
        }
    }

    private final BlockProbe probe;

    public PathFinder(BlockProbe probe) { this.probe = probe; }

    /** Finds a route from {@code start} (feet position, usually block centred) to near {@code goal}. */
    public Path find(Vec3 start, Vec3 goal, Options opts) {
        Vec3 s = snap(start);
        Vec3 g = snap(goal);
        if (s.equals(g)) return new Path(List.of(s), true, 0);

        PriorityQueue<Node> open = new PriorityQueue<>();
        Map<Vec3, Node> known = new HashMap<>();
        Set<Vec3> closed = new HashSet<>();
        Node startNode = new Node(s, null, 0, heuristic(s, g));
        open.add(startNode);
        known.put(s, startNode);
        int explored = 0;
        long deadline = System.nanoTime() + Math.max(2_000_000L, opts.timeBudgetNanos);
        int sinceTimeCheck = 0;

        while (!open.isEmpty() && explored < opts.maxNodes) {
            // Checking the clock every 16 nodes keeps the overhead negligible while still stopping
            // within a fraction of a millisecond of the budget.
            if ((++sinceTimeCheck & 15) == 0 && System.nanoTime() > deadline) break;
            Node cur = open.poll();
            if (closed.contains(cur.pos)) continue;
            closed.add(cur.pos);
            explored++;

            if (cur.pos.horizontalDistance(g) < 1.6 && Math.abs(cur.pos.y() - g.y()) <= 2.5) {
                return new Path(reconstruct(cur), true, explored);
            }

            for (Vec3 n : neighbours(cur.pos, opts, g)) {
                if (closed.contains(n)) continue;
                double step = stepCost(cur.pos, n, opts);
                if (Double.isInfinite(step)) continue;
                double gScore = cur.g + step;
                Node existing = known.get(n);
                if (existing == null || gScore < existing.g) {
                    Node node = new Node(n, cur, gScore, heuristic(n, g));
                    known.put(n, node);
                    open.add(node);
                }
            }
        }
        // No complete route: return a partial path to the best node we saw so the AI still moves.
        Node best = null;
        for (Node n : known.values()) {
            if (best == null || n.h < best.h) best = n;
        }
        if (best == null || best.parent == null) return Path.EMPTY;
        return new Path(reconstruct(best), false, explored);
    }

    private List<Vec3> neighbours(Vec3 p, Options o, Vec3 goal) {
        List<Vec3> out = new ArrayList<>(14);
        int[][] dirs = {{1,0},{0,1},{-1,0},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
        for (int[] d : dirs) {
            Vec3 flat = p.add(d[0], 0, d[1]);
            if (flat.horizontalDistance(p) > 0 && flat.distance(goal) > o.horizontalRadius + 2) continue;
            if (walkable(flat, p, o)) { out.add(flat); continue; }
            // Try step up one block.
            Vec3 up = flat.add(0, 1, 0);
            if (walkable(up, p, o) && headroom(p)) out.add(up);
            // Try drop up to two blocks.
            for (int drop = 1; drop <= 2; drop++) {
                Vec3 down = flat.add(0, -drop, 0);
                if (walkable(down, p, o)) { out.add(down); break; }
            }
        }
        // Vertical for climbing ladders/scaffolds and jumping down.
        out.add(p.add(0, 1, 0));
        return out;
    }

    private boolean headroom(Vec3 p) {
        BlockProbe.BlockInfo above = probe.at(p.add(0, 2, 0));
        return !above.blocksMovement();
    }

    private boolean walkable(Vec3 node, Vec3 from, Options o) {
        if (Math.abs(node.y() - from.y()) > o.verticalRadius) return false;
        // An unloaded chunk is not walkable terrain: treat it as a wall rather than stalling the
        // client thread trying to load it.
        if (!probe.loaded(node)) return false;
        BlockProbe.BlockInfo feet = probe.at(node);
        BlockProbe.BlockInfo head = probe.at(node.add(0, 1, 0));
        if (feet.blocksMovement() || head.blocksMovement()) return false;
        if (feet.isHazard() && !o.allowHazards) return false;
        if (o.requireSupport) {
            BlockProbe.BlockInfo floor = probe.at(node.add(0, -0.2, 0));
            if (!floor.blocksMovement() && !floor.liquid() && node.y() > from.y()) return false;
        }
        return true;
    }

    private double stepCost(Vec3 from, Vec3 to, Options o) {
        double dy = to.y() - from.y();
        double base = from.horizontalDistance(to);
        if (dy > 0.5) base += o.climbPenalty * dy;
        else if (dy < -0.5) base += o.dropPenalty * Math.abs(dy);
        BlockProbe.BlockInfo at = probe.at(to);
        if (at.isHazard()) {
            if (!o.allowHazards) return Double.POSITIVE_INFINITY;
            base += o.hazardPenalty;
        }
        if (at.liquid()) base += 2.0;
        return base;
    }

    private double heuristic(Vec3 a, Vec3 b) {
        return a.horizontalDistance(b) + Math.abs(a.y() - b.y()) * 1.2;
    }

    private Vec3 snap(Vec3 v) {
        return new Vec3(Math.floor(v.x()) + 0.5, Math.floor(v.y()), Math.floor(v.z()) + 0.5);
    }

    private List<Vec3> reconstruct(Node n) {
        List<Vec3> out = new ArrayList<>();
        for (Node c = n; c != null; c = c.parent) out.add(c.pos);
        Collections.reverse(out);
        return out;
    }

    private record Node(Vec3 pos, Node parent, double g, double h) implements Comparable<Node> {
        @Override public int compareTo(Node o) { return Double.compare(g + h, o.g + o.h); }
    }
}
