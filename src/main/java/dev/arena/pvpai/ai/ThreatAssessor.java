package dev.arena.pvpai.ai;

import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;

import java.util.List;

/**
 * Turns raw observations into a small set of numbers the rest of the AI can reason about:
 * how much danger there is now, how much there will be in the next second, and whether the
 * player is currently losing the exchange.
 *
 * <p>Everything here uses only information a player can see: positions, visible gear, whether
 * an entity is winding up a swing, and the player's own health.
 */
public final class ThreatAssessor {

    public record Assessment(double immediate, double nearTerm, double pressure,
                             EntityState biggestThreat, boolean losingExchange,
                             int incomingProjectiles) {
        public boolean urgent() { return immediate > 0.72 || nearTerm > 0.85; }
    }

    public Assessment assess(WorldSnapshot world) {
        SelfState self = world.self;
        EntityState threat = null;
        double immediate = 0;
        double nearTerm = 0;
        int dmgWindows = 0;

        for (EntityState e : world.entities) {
            if (e.kind != EntityKind.PLAYER && e.kind != EntityKind.HOSTILE_MOB) continue;
            if (e.distance > 18) continue;

            double score = threatScore(self, e);
            if (score > immediate) {
                immediate = score;
                threat = e;
            }

            // A player inside reach whose swing is off cooldown is a next-second threat. A blocking
            // opponent is not harmless: it drops the shield to swing, and that is exactly the tick
            // the AI used to be standing in it unguarded. Discounted, never skipped.
            if (e.distance < 4.0) {
                double wind = 0.55 + Math.max(0, (4.0 - e.distance) / 4.0) * 0.35;
                if (e.sprinting) wind += 0.08;
                if (e.jumping) wind += 0.05;
                // An airborne opponent that is closing is setting up a falling crit, which hits for
                // half again as much. It has to read as more dangerous than one standing still,
                // otherwise the AI trades a shield for a jump and loses the exchange outright.
                if (!e.onGround && e.distance < 4.5) wind += 0.15;
                if (e.blocking) wind *= 0.8;
                nearTerm = Math.max(nearTerm, wind);
                dmgWindows++;
            }
        }

        int projectiles = 0;
        for (EntityState e : world.entities) {
            if (e.kind != EntityKind.PROJECTILE) continue;
            if (e.distance > 24) continue;
            projectiles++;
            // Approximate whether the arrow is on a course to intersect the player.
            if (aboutToHit(self, e)) {
                immediate = Math.max(immediate, 0.8);
                nearTerm = Math.max(nearTerm, 0.9);
            }
        }

        if (self.inLava) immediate = Math.max(immediate, 0.95);
        if (self.onFire && self.health < 8) immediate = Math.max(immediate, 0.7);
        if (self.inCobweb && self.health < 10) nearTerm = Math.max(nearTerm, 0.7);
        if (self.health < 6) nearTerm = Math.max(nearTerm, 0.75);

        double pressure = 1.0 / (1.0 + self.ticksSinceDamage / 20.0);
        boolean losing = self.ticksSinceDamage < 30 && self.health < 12 && dmgWindows > 0;

        return new Assessment(clamp(immediate), clamp(nearTerm), clamp(pressure), threat, losing, projectiles);
    }

    private double threatScore(SelfState self, EntityState e) {
        double d = Math.max(0.3, e.distance);
        double proximity = Math.max(0, 1.0 - d / 6.0);          // 0 far .. 1 on top of us
        double lethality = self.health < 8 ? 1.0 : self.health < 14 ? 0.7 : 0.45;
        double weapon = weaponThreat(e.heldItem);
        double attitude = e.targetingPlayer || e.isPlayer() ? 1.0 : 0.35;
        double blockingPenalty = e.blocking ? 0.7 : 1.0;
        double score = 0.45 * proximity * lethality * weapon * attitude * blockingPenalty;
        if (e.kind == EntityKind.EXPLOSIVE) score = Math.max(score, 0.6);
        return score;
    }

    private double weaponThreat(String held) {
        if (held == null) return 0.6;
        String h = held.toLowerCase();
        if (h.contains("netherite_sword") || h.contains("netherite_axe")) return 1.0;
        if (h.contains("diamond_sword") || h.contains("diamond_axe")) return 0.95;
        if (h.contains("mace")) return 1.0;
        if (h.contains("iron_axe") || h.contains("iron_sword")) return 0.85;
        if (h.contains("axe") || h.contains("sword")) return 0.8;
        if (h.contains("bow") || h.contains("crossbow") || h.contains("trident")) return 0.7;
        if (h.contains("air")) return 0.5;
        return 0.65;
    }

    private boolean aboutToHit(SelfState self, EntityState projectile) {
        Vec3 rel = self.pos.sub(projectile.pos);
        double dist = rel.length();
        if (dist > 12) return false;
        Vec3 closing = projectile.velocity.scale(-1);
        double closingSpeed = closing.length();
        if (closingSpeed < 0.2) return false;
        // Cone test: is the projectile heading roughly at us?
        double cos = rel.normalized().dot(closing.normalized());
        return cos > 0.965 && dist < 6.5;
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    /** Convenience for the UI: a short human sentence describing the current threat. */
    public static String describe(Assessment a, List<EntityState> entities) {
        if (a.urgent()) {
            return "Immediate danger" + (a.biggestThreat != null ? " from " + a.biggestThreat.name : "");
        }
        if (a.nearTerm > 0.6) return "Under pressure";
        if (!entities.isEmpty()) return "Watching for openings";
        return "No threats nearby";
    }
}
