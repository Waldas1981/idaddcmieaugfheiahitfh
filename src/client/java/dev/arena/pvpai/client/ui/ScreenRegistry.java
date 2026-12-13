package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.Compat;
import dev.arena.pvpai.client.PvpAiClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Owns the mod's UI.
 *
 * <p>Because a 26.3 mod cannot find the screen the client is showing ({@code Minecraft} has no
 * accessor for it), this class tracks the screen it opened itself. That is all the state it needs:
 * the panel is always either the screen we last showed, or gone.
 */
public final class ScreenRegistry {

    private static Screen current;
    private static PvpAiScreen surface;

    /** True when the mod asked the client to close its own screen, so a stop is not blamed on it. */
    private static boolean closing;

    private ScreenRegistry() {}

    /** Called once during client init. Kept for symmetry with the other registries. */
    public static void register() { }

    public static void openDashboard() {
        open(false);
    }

    public static void openSettings() {
        open(true);
    }

    /**
     * Opens the panel, or switches an already-open panel between dashboard and settings.
     *
     * <p>Switching uses {@link #rebuild()} rather than showing a new screen, so the panel never
     * flickers through "no screen" and the world does not re-apply its input state twice.
     */
    private static void open(boolean settings) {
        if (surface != null && surface.isSettings() != settings) {
            if (settings) surface.showSettings(); else surface.showDashboard();
            return;
        }
        if (surface != null) return;
        Screen screen = settings ? PvpAiScreen.settings() : PvpAiScreen.dashboard();
        current = screen;
        surface = (PvpAiScreen) screen;
        Compat.showScreen(Minecraft.getInstance(), screen);
    }

    /** Re-lays-out the open panel in place, used when a tab changes. */
    public static void refresh() {
        if (surface != null) surface.rebuildNow();
    }

    public static void close() {
        if (closing) return;
        closing = true;
        try {
            Minecraft mc = Minecraft.getInstance();
            // Unconditional: the panel is the screen this mod opened, so closing it needs no
            // "is it still there?" check - and the only such check available always says no.
            if (!Compat.dismissScreen(mc)) {
                // If the setter could not be reached, the screen must be dropped anyway or the
                // mod would believe a panel is open that the player closed.
                PvpAiClient.loggerWarn("Could not close the panel; the screen setter was not found");
            }
        } finally {
            current = null;
            surface = null;
            closing = false;
        }
    }

    /** Called by the client when its own screen closes for any reason (Escape, world unload). */
    public static void forget() {
        current = null;
        surface = null;
    }

    public static boolean isOpen() { return surface != null; }
}
