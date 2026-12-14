package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.Compat;
import dev.arena.pvpai.client.PvpAiClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Owns the mod's panel and knows, exactly, whether it is on screen.
 *
 * <p>Earlier versions tracked the open panel by remembering what they had opened, and nothing
 * ever told them when the player pressed Escape. The consequence was concrete: after closing the
 * panel once, the menu key saw "already open" and did nothing forever - the panel could be opened
 * exactly one time per game session.
 *
 * <p>Now the panel's own lifecycle reports back. The screen is remembered when it is opened, and
 * forgotten when its {@code removed()} runs (Escape, the Close button, a resize rebuild, leaving
 * the world). That is the same hook vanilla uses to know a screen has closed, so the state cannot
 * drift from reality.
 */
public final class ScreenRegistry {

    private static PvpAiScreen panel;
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

    private static void open(boolean settings) {
        // If a panel is up, switch its page in place rather than replacing the screen: no flicker
        // through "no screen", and the AI does not see the world's input state re-applied.
        if (panel != null) {
            if (panel.isSettings() != settings) {
                if (settings) panel.showSettings(); else panel.showDashboard();
            }
            return;
        }
        panel = settings ? PvpAiScreen.settings() : PvpAiScreen.dashboard();
        Compat.showScreen(Minecraft.getInstance(), panel);
    }

    /** Called by the panel itself when its {@code removed()} runs. */
    public static void onPanelRemoved(PvpAiScreen screen) {
        if (panel == screen) panel = null;
    }

    /** True when the panel is open; the terminal's current layout depends on this. */
    public static boolean isOpen() {
        return panel != null;
    }

    /** True when the panel is open and sitting on its Settings page. */
    public static boolean settingsOpen() {
        return panel != null && panel.isSettings();
    }

    public static void refresh() {
        if (panel != null) panel.rebuildNow();
    }

    public static void close() {
        if (closing) return;
        closing = true;
        try {
            // The panel sets closingScreen when it closes itself, so the running-AI check does not
            // mistake "player closed the settings page" for "player opened a foreign screen".
            Minecraft mc = Minecraft.getInstance();
            if (!Compat.dismissScreen(mc)) {
                PvpAiClient.loggerWarn("Could not close the panel; the screen setter was not found");
            }
        } finally {
            panel = null;
            closing = false;
        }
    }
}
