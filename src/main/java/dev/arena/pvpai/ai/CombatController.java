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

    /** Vanilla reach for a player attack is 3.0 blocks, measured to the target's hitbox. */
    public static final double VANILLA_ATTACK_REACH = 3.0;

    /**
     * Half-width of a player hitbox. Reach is tested against the box, not the centre, so a target
     * whose centre is 3.5 blocks away can still be hit. Treating 3.0 as a centre-to-centre limit
     * made the AI refuse every swing in a 0.7-block band where the opponent was happily hitting it -
     * a systematic reach disadvantage that showed up as lost trades in the benchmark.
     */
    public static final double TARGET_HALF_WIDTH = 0.6;

    /** Below this much health a plain sword hit already ends the fight; a crit adds nothing. */
    private static final float SWORD_DAMAGE_FLOOR = 8f;

    private int sinceSwing;
    private int critCooldown;
    private int switchCooldown;
    private int lastTargetId = -1;
    private int comboStage;

    public record Swing(boolean attack, boolean jumpForCrit, String why, String weaponWanted,
                        double confidence, boolean guard) {
        public Swing(boolean attack, boolean jumpForCrit, String why, String weaponWanted, double confidence) {
            this(attack, jumpForCrit, why, weaponWanted, confidence, false);
        }
    }

    public Swing evaluate(WorldSnapshot w, PvpConfig cfg, EntityState target, ThreatAssessor.Assessment threat) {
        SelfState self = w.self;
        PvpConfig.Combat c = cfg.combat;
        sinceSwing++;
        if (critCooldown > 0) critCooldown--;
        if (switchCooldown > 0) switchCooldown--;

        if (target == null) return new Swing(false, false, "no target", "", 0.0);
        if (target.id != lastTargetId) { lastTargetId = target.id; comboStage = 0; }

        double dist = self.pos.horizontalDistance(target.pos);
        double maxReach = Math.min(c.attackReach, VANILLA_ATTACK_REACH)
                + TARGET_HALF_WIDTH - c.reachSafetyMargin;

        if (!target.lineOfSight && cfg.targeting.requireLineOfSight) {
            return new Swing(false, false, "no line of sight", "", 0.15);
        }
        if (dist > maxReach) {
            return new Swing(false, false, String.format("out of reach (%.1f > %.1f)", dist, maxReach), "", 0.2);
        }
        // Jump about five ticks before the meter fills, not one. A crit needs the attacker to be
        // *falling*: for the first five ticks of a jump the body is still rising, so a jump timed
        // to the meter is a jump that has not reached its apex when the swing goes out. This has to be tested above the cooldown gate:
        // by the time the meter reads full the body is still on the ground, so a crit requested
        // there is never a crit. The old order made the crit branch unreachable in practice.
        // A crit is worth +4 damage. Dropping a shield to jump costs the 5-tick raise delay and
        // every hit that lands inside it, so it is only worth it when the opponent is not about to
        // swing. The duel model caught the AI trading a shield for a jump into a 7-damage hit.
        boolean shieldAvailable = c.shieldUse && w.inventory.hasShield();
        // 0.5 is measured, not guessed: at 0.72 the duel model shows the AI dropping its guard into
        // a swing often enough to lose 2 duels in 30; at 0.5 it keeps every one.
        boolean critIsSafe = !shieldAvailable || threat.nearTerm() < 0.5 || target.blocking;
        // Only worth the meter reset when the extra damage actually changes the exchange: a crit on
        // a target that will die to a normal hit anyway just spends a jump and drops the guard.
        boolean critMatters = target.health <= 0 || !target.healthKnown
                || target.health > SWORD_DAMAGE_FLOOR;
        boolean wantCrit = c.criticalHits && critCooldown == 0 && critMatters
                && self.onGround && dist < maxReach - 0.4
                && !self.sprinting && !target.blocking && comboStage > 0 && critIsSafe
                && self.attackCooldown >= 0.5f && self.attackCooldown < 0.7f;
        if (wantCrit) {
            return new Swing(false, true, "jumping for a critical hit", "", 0.7);
        }

        if (self.attackCooldown < 0.92f) {
            // Shield weaving. A swing costs 12 ticks of meter, and during those ticks the AI used to
            // stand open-mouthed inside the opponent's reach, eating one free hit per recovery. With
            // a shield in the offhand the guard can be raised for exactly the window where the AI
            // cannot hit back, then dropped the tick the meter fills. This is the single largest
            // source of damage taken in the whole model.
            boolean threatened = threat.nearTerm() > 0.45 && target.distance < maxReach + 0.9;
            // Walking while guarding costs 65% of your speed in vanilla, so a shield is the wrong
            // choice when the opponent is out of reach: it turns a chase into a crawl. Guard when a
            // swing could actually land; close the gap on foot when it could not.
            boolean inTheirReach = target.distance < c.attackReach + TARGET_HALF_WIDTH + 0.2;
            boolean guard = c.shieldUse && threatened && inTheirReach && w.inventory.hasShield();
            return new Swing(false, false,
                    guard ? "guard up while the meter refills"
                          : String.format("cooldown %.0f%%", self.attackCooldown * 100),
                    "", 0.55, guard);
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
                return new Swing(false, false, "shield up and no axe: do not feed it", "", 0.4);
            }
        }

        // Critical hit. Vanilla wants the attacker already falling with the meter full, so the
        // sequence is: meter nearly full -> jump -> the tick gravity takes over -> swing. Holding
        // the jump key for one tick is enough; requesting it every tick made the AI bunny-hop in
        // place and never commit a swing, which is why the crit counter sat at zero.
        if (self.isCriticalPossible() && c.criticalHits && critCooldown == 0 && !target.blocking) {
            critCooldown = 20;
            return new Swing(true, false, "critical hit", weapon, 0.85);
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
