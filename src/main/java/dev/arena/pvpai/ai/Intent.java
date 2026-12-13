package dev.arena.pvpai.ai;

import dev.arena.pvpai.math.Vec3;

/** What the behaviour layer wants to do this tick, expressed without touching Minecraft. */
public final class Intent {
    /** Move direction, horizontal unit vector (zero = stand still). */
    public Vec3 move = Vec3.ZERO;
    public boolean sprint;
    public boolean sneak;
    public boolean jump;

    public boolean attack;
    public boolean useItem;
    public boolean releaseUse;
    public boolean blocking;
    public boolean swapHands;

    /** Absolute yaw/pitch the AI wants the player to look at. */
    public double yaw;
    public double pitch;
    /** Optional explicit point to look at (overrides yaw/pitch when set). */
    public Vec3 lookAt;

    /** Whole-item keyword to select in the hotbar, or null. */
    public String switchToKeyword;
    /** Weapon class to switch to ("sword", "axe", ...), or null. */
    public String switchToWeapon;

    /** Placement request: position to place at plus which item keyword to use. */
    public Vec3 placeAt;
    public String placeItem;

    public String reason = "";
    public Goal goal = Goal.IDLE;

    /** Convenience for callers that only need a halt. */
    public static Intent halt(String why) {
        Intent i = new Intent();
        i.goal = Goal.HALT;
        i.reason = why;
        return i;
    }

    /** True when the AI asked to swing this tick (whether or not the meter was ready). */
    public boolean attacking() { return attack; }

    /** True when the intent asks for any horizontal movement this tick. */
    public boolean moving() { return move != null && move.lengthSqr() > 1e-6; }

    public Intent clearActions() {
        attack = false;
        useItem = false;
        releaseUse = false;
        blocking = false;
        placeAt = null;
        placeItem = null;
        return this;
    }

    public Intent copy() {
        Intent c = new Intent();
        c.move = move;
        c.sprint = sprint;
        c.sneak = sneak;
        c.jump = jump;
        c.attack = attack;
        c.useItem = useItem;
        c.releaseUse = releaseUse;
        c.blocking = blocking;
        c.swapHands = swapHands;
        c.yaw = yaw;
        c.pitch = pitch;
        c.lookAt = lookAt;
        c.switchToKeyword = switchToKeyword;
        c.switchToWeapon = switchToWeapon;
        c.placeAt = placeAt;
        c.placeItem = placeItem;
        c.reason = reason;
        c.goal = goal;
        return c;
    }

    @Override public String toString() {
        return "Intent[" + goal + " move=" + move + (attack ? " ATTACK" : "")
                + (useItem ? " USE" : "") + (blocking ? " BLOCK" : "") + (jump ? " JUMP" : "")
                + (placeAt != null ? " PLACE@" + placeAt : "") + " reason=" + reason + "]";
    }
}
