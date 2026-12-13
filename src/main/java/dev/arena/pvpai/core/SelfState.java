package dev.arena.pvpai.core;

import dev.arena.pvpai.math.Vec3;

import java.util.LinkedHashSet;
import java.util.Set;

/** Snapshot of everything the AI may legally know about its own player. */
public final class SelfState {
    public Vec3 pos = Vec3.ZERO;
    public Vec3 velocity = Vec3.ZERO;
    public Vec3 look = Vec3.fromYawPitch(0, 0);
    public float yaw;
    public float pitch;

    /** Health in half-hearts (vanilla max 20). */
    public float health = 20f;
    /** Maximum health, needed when a server or an effect raises it above 20. */
    public float maxHealth = 20f;
    public float absorption = 0f;
    public int food = 20;
    public float saturation = 5f;

    public boolean onGround = true;
    public boolean sprinting;
    public boolean sneaking;
    public boolean usingItem;
    public boolean blocking;
    public boolean inWater;
    public boolean onFire;
    public boolean inCobweb;
    public boolean inLava;
    public boolean alive = true;

    /** Fraction of attack cooldown already recovered, 1 = fully charged. */
    public float attackCooldown = 1f;
    /** Ticks until the shield can block again (0 when ready). */
    public int shieldDisabledTicks;

    /** Fall distance in blocks, needed to know whether a mace smash or crit is possible. */
    public double fallDistance;
    /** Ticks since the last damage taken; used to detect sustained pressure. */
    public int ticksSinceDamage = 200;
    /** Ticks left before an imminent threat (e.g. an incoming entity/arrow). */
    public int incomingThreatTicks = -1;

    public String heldItem = "";
    public String offhandItem = "";
    public String armourSummary = "";
    public float heldItemDurabilityPct = 1f;

    public Set<String> effects = new LinkedHashSet<>();
    public boolean hasTotem;

    public boolean hasEffect(String name) {
        for (String e : effects) if (e.equalsIgnoreCase(name)) return true;
        return false;
    }

    public boolean isLowHealth(double threshold) { return health <= threshold; }

    public boolean isCriticalPossible() {
        // Vanilla: a crit needs the attacker falling, not on the ground, not in water/lava,
        // not on a ladder/vine, not riding, not sprinting-modified, and cooldown >= 90%.
        return fallDistance > 0.0 && !onGround && !inWater && !inLava && attackCooldown >= 0.9f;
    }

    @Override public String toString() {
        return "SelfState[hp=" + health + " pos=" + pos + " held=" + heldItem + " cd=" + String.format("%.2f", attackCooldown) + "]";
    }
}
