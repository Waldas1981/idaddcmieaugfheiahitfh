package dev.arena.pvpai.ai;

import dev.arena.pvpai.math.AngleMath;
import dev.arena.pvpai.math.Vec3;

/**
 * Safety gate between the planner and the keyboard.
 *
 * <p>It does three jobs:
 * <ol>
 *   <li>Reaction delay: an action decided this tick is not pressed until its delay expires, so the
 *       AI cannot react faster than a human.</li>
 *   <li>De-duplication: a held input is not re-sent every tick, only when it changes.</li>
 *   <li>Release bookkeeping: {@link #releaseAll()} guarantees every synthetic input is let go,
 *       which is what the emergency stop relies on.</li>
 * </ol>
 */
public final class InputSequencer {

    public record Applied(Intent intent, boolean changed) {}

    private Intent current = new Intent();
    private Intent pending;
    private int pendingTicks;
    private long lastActionTick;

    /** Number of ticks an action waits before it is allowed through. */
    private int reactionTicks = 2;
    private int jitterTicks = 1;

    public void configure(int reactionTicks, int jitterTicks) {
        this.reactionTicks = Math.max(0, reactionTicks);
        this.jitterTicks = Math.max(0, jitterTicks);
    }

    public Applied push(Intent wanted, long tick) {
        if (pending == null) {
            pending = wanted.copy();
            int jitter = jitterTicks == 0 ? 0 : (int) (tick % (jitterTicks + 1));
            pendingTicks = reactionTicks + jitter;
        }
        if (pendingTicks > 0) {
            pendingTicks--;
            return new Applied(current, false);
        }
        boolean changed = !sameActions(current, pending);
        if (changed) lastActionTick = tick;
        current = pending;
        pending = null;
        return new Applied(current, changed);
    }

    /** Immediately replaces the current intent, bypassing reaction delay (used for survival). */
    public void force(Intent wanted) {
        pending = null;
        pendingTicks = 0;
        current = wanted.copy();
    }

    public Intent releaseAll() {
        pending = null;
        pendingTicks = 0;
        Intent released = new Intent();
        released.goal = Goal.HALT;
        released.reason = "emergency release";
        current = released;
        return released;
    }

    public Intent current() { return current; }
    public long lastActionTick() { return lastActionTick; }

    private static boolean sameActions(Intent a, Intent b) {
        return a.attack == b.attack
                && a.useItem == b.useItem
                && a.jump == b.jump
                && a.sprint == b.sprint
                && a.sneak == b.sneak
                && a.blocking == b.blocking
                && Math.abs(AngleMath.delta(a.yaw, b.yaw)) < 0.5
                && Math.abs(a.pitch - b.pitch) < 0.5
                && a.move.distance(b.move) < 0.05
                && java.util.Objects.equals(a.switchToWeapon, b.switchToWeapon)
                && java.util.Objects.equals(a.switchToKeyword, b.switchToKeyword)
                && similar(a.placeAt, b.placeAt);
    }

    private static boolean similar(Vec3 a, Vec3 b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.distance(b) < 0.05;
    }
}
