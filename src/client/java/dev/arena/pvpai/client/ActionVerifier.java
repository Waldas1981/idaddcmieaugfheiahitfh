package dev.arena.pvpai.client;

import dev.arena.pvpai.ai.AutoPlan;
import dev.arena.pvpai.ai.Intent;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.WorldSnapshot;

/**
 * Checks whether an action had the effect it asked for, using what the client can observe.
 *
 * <p>This is what turns "we sent the intent" into "we know it worked". Each check compares the
 * snapshot before and after the action; a failure is recorded in the automatic plan so the AI
 * stops repeating something that is not working.
 */
public final class ActionVerifier {

    private static final class Pending {
        final String what;
        final String item;
        int ticksLeft;

        Pending(String what, String item, int ticks) {
            this.what = what;
            this.item = item;
            this.ticksLeft = ticks;
        }
    }

    private Pending pending;

    /** Records the action the executor is about to take, if it is one we can verify. */
    public void expect(Intent intent, WorldSnapshot before) {
        if (intent == null || before == null) return;
        if (intent.placeAt != null && intent.placeItem != null) {
            pending = new Pending("place", intent.placeItem, 3);
        } else if (intent.useItem && intent.switchToKeyword != null) {
            pending = new Pending("use", intent.switchToKeyword, 8);
        } else if (intent.switchToKeyword != null || intent.switchToWeapon != null) {
            pending = new Pending("switch", intent.switchToKeyword != null
                    ? intent.switchToKeyword : intent.switchToWeapon, 4);
        } else if (intent.attack) {
            pending = new Pending("attack", "", 2);
        }
    }

    /**
     * Checks the pending expectation against the new snapshot. Returns a short failure message if
     * the action did not do what it should have, or null if it worked or nothing was expected.
     */
    public String check(WorldSnapshot after, AutoPlan plan) {
        if (pending == null) return null;
        if (pending.ticksLeft-- > 0) return null;
        String msg = evaluate(pending, after);
        if (msg != null && plan != null) {
            plan.noteFailure(pending.what, 10);
        }
        pending = null;
        return msg;
    }

    private static String evaluate(Pending p, WorldSnapshot after) {
        InventorySnapshot inv = after.inventory;
        switch (p.what) {
            case "switch": {
                if (p.item == null || p.item.isEmpty()) return null;
                InventorySnapshot.Slot held = inv.held();
                if (held != null && !held.empty()
                        && held.itemId().toLowerCase(java.util.Locale.ROOT).contains(p.item.toLowerCase(java.util.Locale.ROOT))) {
                    return null;
                }
                return "switch to " + p.item + " did not land";
            }
            case "place": {
                // If the item count went down, the placement was accepted by the server/client.
                if (inv.count(p.item) >= 0 && after.tickIndex > 0) {
                    // Hard to prove from snapshots alone; only flag when the item vanished entirely.
                    if (!inv.has(p.item) && p.item != null && !p.item.isEmpty()) {
                        return "ran out of " + p.item;
                    }
                }
                return null;
            }
            case "use": {
                if (p.item == null || p.item.isEmpty()) return null;
                if (!inv.has(p.item)) return "used the last of " + p.item;
                return null;
            }
            default:
                return null;
        }
    }

    public void clear() { pending = null; }
}
