package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;

/**
 * Priority arbitration. The ordering is fixed and mirrors the design document:
 * survival first, then healing, then defence, then offence, then position, then loot.
 *
 * <p>A low priority action can never pre-empt a higher one - that single rule is what stops
 * the AI from looting while it is on fire.
 */
public final class GoalSelector {

    public record Selection(Goal goal, EntityState target, String reason, double confidence) {}

    private int fightingTicks;
    private int hopPhase;

    public Selection select(WorldSnapshot w, PvpConfig cfg, ThreatAssessor.Assessment threat,
                            EntityState candidate, HealController heal, CombatController combat) {
        SelfState self = w.self;

        // 1. Absolute survival.
        if (self.inLava || (self.onFire && self.health < 8) || (self.health <= cfg.healing.emergencyHealth
                && threat.immediate() > 0.6 && threat.nearTerm() > 0.6)) {
            return new Selection(Goal.SURVIVE_IMMEDIATE, candidate, "in immediate danger", 0.95);
        }
        if (!self.onGround && self.velocity.y() < -0.9 && self.fallDistance > 3.2) {
            return new Selection(Goal.SURVIVE_IMMEDIATE, candidate, "dangerous fall", 0.9);
        }

        if (candidate == null) {
            fightingTicks = 0;
            if (w.inventory.hasHealing() && self.health < cfg.healing.healAtHealth) {
                return new Selection(Goal.HEAL, null, "out of combat, topping up", 0.8);
            }
            return new Selection(Goal.IDLE, null, "no target in range", 0.5);
        }

        fightingTicks++;

        // 2. Healing when it is achievable.
        HealController.HealDecision healDecision = heal.evaluate(w, cfg, candidate);
        if (healDecision.heal()) {
            boolean canHealNow = candidate.distance > cfg.healing.safeHealDistance
                    || self.health <= cfg.healing.emergencyHealth
                    || !candidate.lineOfSight;
            if (canHealNow) {
                return new Selection(Goal.HEAL, candidate, healDecision.why(), healDecision.urgency());
            }
            return new Selection(Goal.DEFEND, candidate, "need space before healing", 0.7);
        }

        // 3. Defend when we are losing the exchange and cannot heal.
        if (combat.shouldDisengage(w, cfg, threat, candidate)) {
            if (self.health <= cfg.combat.retreatHealth || threat.immediate() > 0.8) {
                return new Selection(Goal.RETREAT, candidate, "losing the exchange", 0.8);
            }
            return new Selection(Goal.DEFEND, candidate, "stabilising", 0.65);
        }

        // 4. Offence.
        double dist = self.pos.horizontalDistance(candidate.pos);
        double reach = Math.min(cfg.combat.attackReach, CombatController.VANILLA_ATTACK_REACH);
        if (!candidate.lineOfSight && cfg.targeting.requireLineOfSight) {
            return new Selection(Goal.APPROACH, candidate, "target behind cover", 0.5);
        }
        // Anything outside reach closes, full stop. There used to be a dead band between
        // "reach + 0.3" and "reach + 1.2" where no branch matched: the AI fell through to
        // REPOSITION, which does not move towards the target, so it hovered at ~4 blocks and
        // flipped APPROACH/REPOSITION every tick without ever closing. A target that heals or kites
        // could then stand off and win. The distance bands are now contiguous by construction.
        if (dist > reach + 0.25) {
            if (cfg.combat.rangedEnabled && cfg.activeKit().ranged
                    && dist > cfg.combat.rangedMinDistance && dist < cfg.combat.rangedMaxDistance
                    && hasRanged(w)) {
                return new Selection(Goal.POKE, candidate, "ranged pressure while closing", 0.6);
            }
            return new Selection(Goal.APPROACH, candidate, "closing to melee range", 0.7);
        }
        if (candidate.blocking && cfg.combat.shieldBreakWithAxe && w.inventory.has("axe")) {
            return new Selection(Goal.EXPLOIT, candidate, "shield is up, breaking it", 0.8);
        }
        if (candidate.blocking && !w.inventory.has("axe")) {
            // Swinging into a raised shield is a free hit for the opponent. Reset instead: put our
            // own shield up, top up health, and re-engage when their guard drops.
            if (w.inventory.hasHealing() && self.health < cfg.healing.healAtHealth) {
                return new Selection(Goal.HEAL, candidate, "shielded opponent: heal while we wait", 0.7);
            }
            return new Selection(Goal.DEFEND, candidate, "shielded opponent: hold guard, do not feed it", 0.6);
        }
        return new Selection(Goal.ATTACK, candidate, "in reach", 0.75);

    }

    /**
     * Looting only ever happens instead of repositioning, never instead of fighting: the caller
     * decides whether there is time to spare. Kept separate so the fight branches stay distance
     * complete - every distance has a branch, which is the property a test asserts.
     */
    public Selection lootOrReposition(WorldSnapshot w, PvpConfig cfg, EntityState candidate,
                                      ThreatAssessor.Assessment threat) {
        SelfState self = w.self;
        if (candidate != null && cfg.looting.enabled
                && self.health > cfg.looting.minHealthToLoot && threat.nearTerm() < 0.4) {
            EntityState item = w.nearest(EntityKind.ITEM, cfg.looting.maxPickupDistance);
            // Only divert for loot that is roughly on the way: a detour away from the fight is a
            // position loss, not a gain. The dot product keeps the check honest.
            if (item != null && sameDirection(self, candidate, item)) {
                return new Selection(Goal.LOOT, candidate, "picking up loot on the way", 0.4);
            }
        }
        return new Selection(Goal.REPOSITION, candidate, "improving the angle", 0.5);
    }

    /**
     * True when the loot lies in front of us rather than behind: the angle between "towards the
     * opponent" and "towards the item" is under 90 degrees.
     */
    private boolean sameDirection(SelfState self, EntityState target, EntityState item) {
        if (self == null || self.pos == null) return true;
        Vec3 toItem = item.pos.sub(self.pos).horizontalNormalized();
        Vec3 toTarget = target == null ? toItem : target.pos.sub(self.pos).horizontalNormalized();
        return toTarget.dot(toItem) > 0;
    }

    /**
     * A ranged weapon is only usable with ammo. Claiming "ranged pressure" while holding a bow and
     * no arrows produced a POKE goal the executor could never satisfy.
     */
    private boolean hasRanged(WorldSnapshot w) {
        boolean launcher = w.inventory.has("bow") || w.inventory.has("crossbow");
        if (launcher && w.inventory.count("arrow") <= 0) return false;
        return launcher || w.inventory.has("trident");
    }

    public void reset() { fightingTicks = 0; }
}
