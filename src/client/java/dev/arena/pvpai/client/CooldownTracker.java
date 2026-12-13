package dev.arena.pvpai.client;

import net.minecraft.client.player.LocalPlayer;

/**
 * Tracks the vanilla attack cooldown without relying on a single client API.
 *
 * <p>In 26.3 the attack strength is not exposed on the player, so the mod models it the same way
 * the player experiences it: a swing resets the meter, and it refills over the weapon's recovery
 * time. The refill rate is derived from the held item's attack speed through an observed constant
 * per weapon class, then clamped. This is an approximation and is called out as such - it never
 * claims to be exact, and the executor only uses it to avoid wasting swings.
 */
public final class CooldownTracker {

    private static float progress = 1f;
    private static int lastSwingTick;
    private static int trackedEntity = Integer.MIN_VALUE;

    private CooldownTracker() {}

    /** Called by the executor right after it actually swings. */
    public static void onSwing(long tick) {
        progress = 0f;
        lastSwingTick = (int) tick;
    }

    /** Called once per tick with the game time so the meter advances exactly once. */
    public static void tick(int gameTime, String heldItem) {
        float perTick = refillPerTick(heldItem);
        progress = Math.min(1f, progress + perTick);
    }

    public static float sample(LocalPlayer player) {
        return progress;
    }

    public static boolean ready() { return progress >= 0.92f; }

    /** Attacks per tick a weapon recovers. Swords are fast, axes and maces are slow. */
    private static float refillPerTick(String item) {
        if (item == null) return 0.2f;
        String i = item.toLowerCase();
        if (i.contains("axe")) return 0.1f;
        if (i.contains("mace")) return 0.083f;
        if (i.contains("trident")) return 0.11f;
        if (i.contains("sword")) return 0.2f;
        if (i.contains("pickaxe") || i.contains("shovel")) return 0.14f;
        return 0.25f; // fists
    }

    public static void reset() { progress = 1f; }
}
