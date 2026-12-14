package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;
import dev.arena.pvpai.nav.PathFinder;

import java.util.Random;

/**
 * Decides where to put the player's feet this tick: approach, orbit, retreat, dodge, or recover
 * from being stuck. All navigation is obstacle aware - it probes the real terrain instead of
 * walking blindly at a coordinate.
 */
public final class MovementPlanner {

    private final Random random;
    private PathFinder pathFinder;
    private BlockProbe probe;

    private int strafeDirection = 1;
    private int strafeTimer;
    private PathFinder.Path currentPath = PathFinder.Path.EMPTY;
    private int pathTimer;
    private Vec3 lastPos = Vec3.ZERO;
    private int stuckCounter;
    private Vec3 unstuckDirection;

    public MovementPlanner(long seed) {
        this.random = new Random(seed);
    }

    public MovementPlanner(long seed, BlockProbe probe) {
        this(seed);
        this.probe = probe;
        this.pathFinder = new PathFinder(probe);
    }

    private PathFinder paths(WorldSnapshot w) {
        if (pathFinder == null || probe != w.terrain) {
            probe = w.terrain;
            pathFinder = new PathFinder(probe);
        }
        return pathFinder;
    }

    public record Move(Vec3 direction, boolean sprint, boolean jump, boolean sneak, String why) {}

    public Move plan(WorldSnapshot w, PvpConfig cfg, EntityState target, Goal goal) {
        SelfState self = w.self;
        PvpConfig.Movement m = cfg.movement;

        detectStuck(self, m);

        if (goal == Goal.SURVIVE_IMMEDIATE) return escapeHazard(w, cfg);

        if (target == null) {
            if (goal == Goal.LOOT) return new Move(Vec3.ZERO, false, false, false, "no target");
            return new Move(Vec3.ZERO, false, false, false, "holding position");
        }

        Vec3 toTarget = target.pos.sub(self.pos).horizontalNormalized();
        Vec3 lateral = toTarget.perpendicularXZ().scale(strafeDirection);
        double distance = self.pos.horizontalDistance(target.pos);
        double preferred = cfg.activeKit().preferredRange;

        if (strafeTimer-- <= 0) {
            strafeTimer = m.strafeSwitchTicks + random.nextInt(Math.max(1, m.strafeSwitchTicks / 2));
            if (random.nextDouble() < m.strafeRandomness) strafeDirection = -strafeDirection;
        }

        Vec3 dir;
        boolean sprint = m.sprint;
        String why;

        switch (goal) {
            case APPROACH -> {
                dir = toTarget.add(lateral.scale(0.25));
                why = "closing distance";
            }
            case ATTACK, EXPLOIT -> {
                // Inside the hitbox is inside the opponent's reach too: back off before orbiting.
                if (distance < cfg.combat.minSpacing) {
                    dir = toTarget.scale(-1).add(lateral.scale(0.8));
                    why = "too close: resetting spacing";
                    sprint = false;
                } else if (distance > preferred + 0.4) {
                    dir = toTarget.add(lateral.scale(0.45));
                    why = "moving into reach";
                    // A target that is backing away is only catchable at a full sprint; walking
                    // after a kiter keeps the AI permanently 0.2 blocks short of its own reach.
                    boolean retreating = target.velocity.horizontalNormalized().dot(toTarget.scale(-1)) > 0.35;
                    if (retreating && distance < cfg.combat.attackReach + 2.5) sprint = true;
                } else if (distance < preferred - 0.7) {
                    dir = toTarget.scale(-0.6).add(lateral);
                    why = "backing out of body block";
                } else {
                    dir = lateral;
                    why = "orbiting at reach";
                }
                sprint = m.sprint && distance > preferred + 1.2;
            }
            case DEFEND -> {
                // Defending has two shapes. Out of reach, it means hold the line with the shield up
                // and re-engage the moment the opponent's guard drops (a turtling opponent is only
                // vulnerable when it swings). Inside reach, it means slide out of the attack line.
                if (distance > preferred + 0.8) {
                    dir = toTarget.scale(0.35).add(lateral.scale(0.5));
                    sprint = false;
                    why = "holding guard, waiting out the shield";
                } else {
                    dir = lateral.scale(0.8).add(toTarget.scale(-0.4));
                    sprint = false;
                    why = "sliding out of the attack line";
                }
            }
            case RETREAT -> {
                dir = fleePath(w, cfg, target);
                sprint = m.sprint;
                why = "breaking the fight off";
            }
            case HEAL -> {
                // Healing and closing distance are mutually exclusive: the whole point of the heal
                // goal is to buy time, so it never walks into the opponent to do it.
                if (distance < cfg.healing.safeHealDistance + 1.5) {
                    dir = awayRoute(w, cfg, target);
                    why = "creating space to heal";
                } else {
                    dir = lateral.scale(0.4);
                    why = "holding safe distance";
                }
                sprint = distance < cfg.healing.safeHealDistance + 2.0;
            }
            case POKE -> {
                if (distance < cfg.combat.rangedMinDistance) {
                    dir = toTarget.scale(-1).add(lateral.scale(0.6));
                    why = "kiting for ranged";
                } else {
                    dir = lateral.scale(0.8);
                    why = "strafing while drawing";
                }
                sprint = false;
            }
            case REPOSITION -> {
                dir = lateral.add(toTarget.scale(0.3));
                why = "improving position";
            }
            default -> {
                dir = Vec3.ZERO;
                why = "no movement";
            }
        }

        if (unstuckDirection != null) {
            dir = unstuckDirection;
            why = "unstick";
        }

        dir = dir.horizontalNormalized();
        if (dir.lengthSqr() < 1e-6) return new Move(Vec3.ZERO, false, false, false, why);

        // Hazard check: never walk into lava, fire or off a ledge we cannot survive.
        if (m.avoidHazards) {
            Vec3 ahead = self.pos.add(dir.scale(0.9));
            BlockProbe.BlockInfo info = w.terrain.at(ahead);
            if (info.isHazard()) {
                Vec3 alt = lateral.horizontalNormalized();
                if (w.terrain.at(self.pos.add(alt.scale(0.9))).isHazard()) alt = alt.scale(-1);
                dir = alt;
                why = "avoided hazard (" + why + ")";
            }
        }
        boolean jump = false;
        if (m.jumpForObstacles) {
            Vec3 ahead = self.pos.add(dir.scale(0.85));
            boolean blocked = w.terrain.at(ahead).blocksMovement();
            boolean stepUpFree = !w.terrain.at(ahead.add(0, 1, 0)).blocksMovement();
            if (blocked && stepUpFree) {
                jump = true;
                why += " + jumping obstacle";
            } else if (blocked) {
                // Route around with A* instead of headbutting the wall.
                dir = pathAround(w, cfg, self.pos, self.pos.add(dir.scale(3)));
                why += " + rerouting";
            }
        }
        if (m.avoidEdges && !self.onGround && self.velocity.y() < -0.4 && m.fallSaveWater) {
            why += " + falling";
        }
        // Sprint is a real commitment: it changes knockback and the crit conditions. Near a target
        // the AI keeps sprinting only when it is still closing, and halts it otherwise.
        boolean sprintAllowed = sprint;
        if (cfg.combat.sprintReset && distance < preferred + 0.5 && goal.isCombat()) sprintAllowed = false;
        return new Move(dir, sprintAllowed, jump, false, why);
    }

    private Move escapeHazard(WorldSnapshot w, PvpConfig cfg) {
        SelfState self = w.self;
        Vec3 best = Vec3.ZERO;
        double bestScore = Double.NEGATIVE_INFINITY;
        double[][] dirs = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
        for (double[] d : dirs) {
            Vec3 candidate = new Vec3(d[0], 0, d[1]).horizontalNormalized();
            Vec3 spot = self.pos.add(candidate.scale(1.2));
            BlockProbe.BlockInfo info = w.terrain.at(spot);
            double score = 0;
            if (info.isHazard()) score -= 10;
            if (info.blocksMovement()) score -= 5;
            if (w.terrain.at(spot.add(0, 1, 0)).blocksMovement()) score -= 5;
            score += w.terrain.clearLine(self.pos, spot) ? 1 : 0;
            // Prefer staying on solid ground.
            if (w.terrain.at(spot.add(0, -0.2, 0)).blocksMovement()) score += 1;
            if (score > bestScore) { bestScore = score; best = candidate; }
        }
        return new Move(best, true, true, false, "escaping hazard");
    }

    /**
     * Direction that increases distance from the target.
     *
     * <p>Deliberately not routed through the path finder: a path is for reaching a place, and while
     * retreating the only thing that matters is which way is <em>away</em>. Going through A* here
     * produced directions that pointed at the target half the time, because the route's first step
     * can be sideways or even towards the threat.
     */
    private Vec3 awayRoute(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        Vec3 away = w.self.pos.sub(target.pos).horizontalNormalized();
        if (away.lengthSqr() < 1e-9) away = target.pos.sub(w.self.pos).horizontalNormalized();
        // Add a strafe component so retreating is not a straight, readable line.
        return away.add(away.perpendicularXZ().scale(strafeDirection * 0.5)).normalized();
    }

    private Vec3 fleePath(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        if (pathTimer-- <= 0 || currentPath.points().isEmpty()) {
            pathTimer = cfg.movement.pathRefreshTicks;
            Vec3 goal = w.self.pos.add(w.self.pos.sub(target.pos).horizontalNormalized().scale(6));
            PathFinder.Options opts = new PathFinder.Options();
            opts.maxNodes = cfg.movement.pathMaxNodes;
            currentPath = paths(w).find(w.self.pos, goal, opts);
        }
        Vec3 next = currentPath.next();
        if (next == null) return w.self.pos.sub(target.pos).horizontalNormalized();
        return next.sub(w.self.pos).horizontalNormalized();
    }

    /** Ticks remaining before another A* reroute is allowed; stops per-tick pathfinding storms. */
    private int aroundCooldown;

    private Vec3 pathAround(WorldSnapshot w, PvpConfig cfg, Vec3 from, Vec3 to) {
        // Throttled: this runs inside the per-tick movement plan whenever an obstacle is ahead, and
        // it used to start a fresh A* search every single tick. Reuse the last answer in between.
        if (aroundCooldown > 0 && aroundDir != null) {
            aroundCooldown--;
            return aroundDir;
        }
        PathFinder.Options opts = new PathFinder.Options();
        opts.maxNodes = Math.max(120, cfg.movement.pathMaxNodes / 3);
        PathFinder.Path p = paths(w).find(from, to, opts);
        Vec3 next = p.next();
        Vec3 result = next == null ? Vec3.ZERO : next.sub(from).horizontalNormalized();
        aroundDir = result;
        aroundCooldown = Math.max(2, cfg.movement.pathRefreshTicks);
        return result;
    }

    private Vec3 aroundDir;

    private void detectStuck(SelfState self, PvpConfig.Movement m) {
        double moved = self.pos.horizontalDistance(lastPos);
        if (moved < 0.02) stuckCounter++;
        else stuckCounter = 0;
        lastPos = self.pos;
        if (stuckCounter > m.stuckTicks) {
            unstuckDirection = new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5).horizontalNormalized();
            if (stuckCounter > m.stuckTicks + 8) stuckCounter = 0;
        } else if (stuckCounter == 0) {
            unstuckDirection = null;
        }
    }

    public boolean isStuck() { return stuckCounter > 0; }
    public PathFinder.Path currentPath() { return currentPath; }
}
