package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;

/**
 * Melee logic: timing, reach, critical hits, sprint resets, shield breaking and follow-ups.
 *
 * <p>The rule that drives everything here is "do not swing unless the hit will land". A wasted
 * swing costs the full cooldown and is exactly how a naive macro loses fights.
 */
public final class CombatController {

    /** Vanilla reach for a player attack is 3.0 blocks; a little margin avoids ghost misses. */
    public static final double VANILLA_ATTACK_REACH = 3.0;

    private int sinceSwing;
    private int critCooldown;
    private int switchCooldown;
    private int lastTargetId = -1;
    private int comboStage;

    public record Swing(boolean attack, boolean jumpForCrit, String why, String weaponWanted, double confidence) {}

    public Swing evaluate(WorldSnapshot w, PvpConfig cfg, EntityState target, ThreatAssessor.Assessment threat) {
        SelfState self = w.self;
        PvpConfig.Combat c = cfg.combat;
        sinceSwing++;
        if (critCooldown > 0) critCooldown--;
        if (switchCooldown > 0) switchCooldown--;

        if (target == null) return new Swing(false, false, "no target", "", 0.0);
        if (target.id != lastTargetId) { lastTargetId = target.id; comboStage = 0; }

        double dist = self.pos.horizontalDistance(target.pos);
        double maxReach = Math.min(c.attackReach, VANILLA_ATTACK_REACH) - c.reachSafetyMargin;

        if (!target.lineOfSight && cfg.targeting.requireLineOfSight) {
            return new Swing(false, false, "no line of sight", "", 0.15);
        }
        if (dist > maxReach) {
            return new Swing(false, false, String.format("out of reach (%.1f > %.1f)", dist, maxReach), "", 0.2);
        }
        if (self.attackCooldown < 0.92f) {
            return new Swing(false, false, String.format("cooldown %.0f%%", self.attackCooldown * 100), "", 0.55);
        }

        String weapon = chooseWeapon(w.inventory, target, cfg);
        if (weapon == null) {
            return new Swing(false, false, "no usable weapon", "", 0.1);
        }
        if (!weapon.isEmpty() && !matchesHeld(self.heldItem, weapon) && switchCooldown == 0) {
            switchCooldown = c.weaponSwitchCooldownTicks;
            return new Swing(false, false, "switching to " + weapon, weapon, 0.7);
        }

        // Shield handling: an axe hit disables a shield for 5 s in vanilla, so the axe is the
        // correct tool against a turtle. Without an axe, do not feed the shield for free.
        if (target.blocking && c.shieldBreakWithAxe) {
            if (w.inventory.has("axe")) {
                return new Swing(true, false, "shield is up: axe to stun", "axe", 0.85);
            }
            if (threat.nearTerm() > 0.7) {
                return new Swing(false, false, "shield up and no axe: wait it out", "", 0.4);
            }
        }

        // Critical hit: only when the geometry is right and we are already airborne/falling.
        boolean wantCrit = c.criticalHits && critCooldown == 0
                && self.onGround && dist < maxReach - 0.4
                && !self.sprinting && !target.blocking;
        if (wantCrit) {
            return new Swing(false, true, "jumping for a critical hit", weapon, 0.7);
        }

        double confidence = 0.6;
        if (!self.sprinting && c.sprintReset && w.self.onGround) confidence += 0.05;
        if (target.jumping) confidence -= 0.1;
        if (target.blocking) confidence -= 0.2;
        if (self.isCriticalPossible()) confidence += 0.15;
        if (threat.losingExchange() && self.health < c.retreatHealth) confidence -= 0.1;

        String why = self.isCriticalPossible() ? "critical hit" : "timed swing";
        comboStage++;
        return new Swing(true, false, why + " (stage " + comboStage + ")", weapon, Math.max(0, Math.min(1, confidence)));
    }

    /** Picks the weapon for the current situation, respecting the user's priority list. */
    public String chooseWeapon(InventorySnapshot inv, EntityState target, PvpConfig cfg) {
        boolean hasAxe = inv.has("axe");
        boolean hasSword = inv.has("sword");
        boolean hasMace = inv.has("mace");
        boolean hasTrident = inv.has("trident");

        if (target != null && target.blocking && cfg.combat.shieldBreakWithAxe && hasAxe) return "axe";
        for (String pref : cfg.combat.weaponPriority) {
            switch (pref) {
                case "sword" -> { if (hasSword) return "sword"; }
                case "axe" -> { if (hasAxe) return "axe"; }
                case "mace" -> { if (hasMace) return "mace"; }
                case "spear" -> { /* spears are not part of 26.3 vanilla; never selected implicitly */ }
                case "trident" -> { if (hasTrident) return "trident"; }
                default -> { if (inv.has(pref)) return pref; }
            }
        }
        return null;
    }

    private boolean matchesHeld(String held, String wanted) {
        if (held == null || held.isEmpty()) return false;
        return held.toLowerCase().contains(wanted.toLowerCase());
    }

    public void onSwingLanded(boolean critical) {
        sinceSwing = 0;
        critCooldown = 0;
    }

    public void onCritJump() { critCooldown = 24; }

    /** True when the AI should stop swinging and reset instead of feeding hits. */
    public boolean shouldDisengage(WorldSnapshot w, PvpConfig cfg, ThreatAssessor.Assessment threat, EntityState target) {
        SelfState self = w.self;
        if (self.health <= cfg.combat.retreatHealth && threat.losingExchange()) return true;
        if (threat.immediate() > 0.8 && self.health < 10) return true;
        if (target != null && target.distance > cfg.combat.maxPursueDistance) return true;
        return false;
    }
}
