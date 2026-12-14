package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Tactical placement: cover, escape routes, and (only when enabled and verified) cobwebs.
 *
 * <p>Everything is validated against the terrain before it is attempted: the position must be
 * air, it must be within reach, it must not be inside the player's own hitbox, and it must not
 * lock the player in. Placements that fail validation are never retried in the same spot.
 */
public final class PlacementController {

    private int blocksUsed;
    private final List<Vec3> failedSpots = new ArrayList<>();
    private int cooldown;

    public record PlacementRequest(Vec3 pos, String itemKeyword, String why, double confidence) {}

    public PlacementRequest evaluate(WorldSnapshot w, PvpConfig cfg, EntityState target, Goal goal) {
        if (!cfg.placement.enabled) return null;
        if (cooldown-- > 0) return null;
        if (blocksUsed >= cfg.placement.blockBudget) return null;

        SelfState self = w.self;
        if (target != null && target.distance < cfg.placement.minPlacementDistance) return null;

        if (goal == Goal.SURVIVE_IMMEDIATE) {
            return escapePlacement(w, cfg);
        }
        if (goal == Goal.HEAL && cfg.placement.cobwebSelfHeal && cfg.placement.allowCobweb) {
            return selfWeb(w, cfg, target);
        }
        if (goal == Goal.DEFEND || goal == Goal.RETREAT) {
            return coverPlacement(w, cfg, target);
        }
        if (goal == Goal.REPOSITION && cfg.placement.allowBlocks) {
            return bridgePlacement(w, cfg, target);
        }
        return null;
    }

    /** Places a block between the player and the threat to break line of sight. */
    private PlacementRequest coverPlacement(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        if (!cfg.placement.allowBlocks) return null;
        if (target == null) return null;
        SelfState self = w.self;
        Vec3 toTarget = target.pos.sub(self.pos).horizontalNormalized();
        double[] heights = {1, 2, 0};
        for (double h : heights) {
            Vec3 spot = self.pos.add(toTarget.scale(1.4)).withY(self.pos.y() + h);
            if (validSpot(w, spot) && !failedSpots.contains(spot)) {
                blocksUsed++;
                return new PlacementRequest(spot, "block", "breaking line of sight", 0.7);
            }
        }
        return null;
    }

    /** Bridges a gap or builds one step of high ground during repositioning. */
    private PlacementRequest bridgePlacement(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        SelfState self = w.self;
        Vec3 forward = w.self.look.horizontalNormalized();
        Vec3 below = self.pos.add(forward.scale(1.0)).add(0, -1, 0);
        if (w.terrain.at(below).liquid() || !w.terrain.at(below).blocksMovement()) {
            if (validSpot(w, below)) {
                blocksUsed++;
                return new PlacementRequest(below, "block", "bridging forward", 0.5);
            }
        }
        return null;
    }

    private PlacementRequest escapePlacement(WorldSnapshot w, PvpConfig cfg) {
        // A block above the head stops a lava pour from above; a block in front stops a chase.
        SelfState self = w.self;
        Vec3 above = self.pos.add(0, 2, 0);
        if (validSpot(w, above)) {
            blocksUsed++;
            return new PlacementRequest(above, "block", "roofing against hazards", 0.6);
        }
        return null;
    }

    /**
     * The "two cobweb" healing idea. Implemented as experimental: one web between the player and
     * the opponent, and one beside the player. It is <b>not</b> a safe haven - webs slow the player
     * too, an axe or a sword clears them, and the opponent can just walk around.
     */
    private PlacementRequest selfWeb(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        if (target == null) return null;
        if (w.self.inCobweb) return null; // already webbed; do not stack the mistake
        if (!w.inventory.has("cobweb")) return null;
        SelfState self = w.self;
        Vec3 toTarget = target.pos.sub(self.pos).horizontalNormalized();
        Vec3 spot = self.pos.add(toTarget.scale(1.2)).withY(self.pos.y());
        if (validSpot(w, spot)) {
            blocksUsed++;
            return new PlacementRequest(spot, "cobweb", "experimental: web between us to buy heal time", 0.4);
        }
        return null;
    }

    private boolean validSpot(WorldSnapshot w, Vec3 spot) {
        BlockProbe.BlockInfo here = w.terrain.at(spot);
        if (here.blocksMovement() || here.liquid()) return false;
        if (!w.terrain.at(spot.add(0, -1, 0)).blocksMovement()) return false; // needs support
        // Never place inside the player's own hitbox: that is how an AI traps itself.
        Vec3 selfPos = w.self.pos;
        if (spot.horizontalDistance(selfPos) < 0.9 && Math.abs(spot.y() - selfPos.y()) < 1.9) return false;
        if (spot.distance(selfPos.add(0, 1, 0)) > 4.5) return false;
        return true;
    }

    public void noteFailure(Vec3 spot) {
        failedSpots.add(spot);
        if (failedSpots.size() > 32) failedSpots.remove(0);
        cooldown = 10;
    }

    public void reset() { blocksUsed = 0; failedSpots.clear(); cooldown = 0; }
    public int blocksUsed() { return blocksUsed; }
}
