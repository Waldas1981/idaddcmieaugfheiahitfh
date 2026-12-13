package dev.arena.pvpai.core;

import dev.arena.pvpai.math.Vec3;

/** Snapshot of another entity as a normal player could perceive it. */
public final class EntityState {
    public int id;
    public EntityKind kind = EntityKind.OTHER;
    public String name = "";
    public Vec3 pos = Vec3.ZERO;
    public Vec3 velocity = Vec3.ZERO;
    public float health = 20f;
    /** Health is only known for entities that show it (boss bars, server scoreboards). */
    public boolean healthKnown;

    public double distance;
    public boolean visible;
    public boolean lineOfSight;

    public boolean blocking;
    public boolean sprinting;
    public boolean jumping;
    public boolean sneaking;
    public boolean usingItem;
    public boolean onGround = true;
    public boolean inWater;
    public boolean burning;

    public String heldItem = "";
    public String offhandItem = "";
    public String armourSummary = "";
    public boolean hasShield;

    /** Milliseconds since this entity was first seen in the current fight. */
    public int seenTicks;
    /** Perceived hostility: does it currently target the player? */
    public boolean targetingPlayer;

    public boolean isPlayer() { return kind == EntityKind.PLAYER; }

    @Override public String toString() {
        return "Entity[" + kind + " " + name + " d=" + String.format("%.1f", distance) + "]";
    }
}
