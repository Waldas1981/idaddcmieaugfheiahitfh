package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Owns the mod's two UI surfaces and the screen they are hosted on.
 *
 * <p>26.3 asks mods not to subclass {@code Screen}; instead the mod attaches widgets to an existing
 * vanilla screen. Chat is used as the neutral host when no other screen is open, because it is a
 * plain, always-available screen that does not run its own game logic.
 */
public final class ScreenRegistry {

    private static long nextId = 1;
    private static Screen host;
    private static long hostSurface = -1;
    private static boolean settingsOpen;
    private static boolean closing;

    private ScreenRegistry() {}

    /** Called once during client init. Kept for symmetry and future screen hooks. */
    public static void register() { }

    public static void openDashboard() {
        open(null);
    }

    public static void openSettings() {
        open(Boolean.TRUE);
    }

    public static void refresh() {
        if (host == null) return;
        long id = hostSurface;
        clearWidgets(host);
        hostSurface = -1;
        attach(host, id);
    }

    private static void open(Boolean settings) {
        Minecraft mc = Minecraft.getInstance();
        settingsOpen = settings != null;
        closing = false;
        Screen current = Compat.currentScreen(mc);
        if (host == null || current != host) {
            // 26.3 renders screens through a different pipeline and Minecraft no longer exposes a
            // plain settable `screen` field, so the screen is reached through Compat.
            host = current != null ? current : Compat.hostScreen(mc);
            Compat.showScreen(mc, host);
        }
        hostSurface = -1;
        attach(host, nextId++);
    }

    /**
     * Removes this mod's widgets from a screen.
     *
     * <p>Screen.clearWidgets() is protected in 26.3, so it cannot be called from here directly.
     * Compat resolves whatever the current name is; if the method cannot be found this becomes a
     * no-op rather than a crash, and refresh() re-attaches on top, which is the safe failure.
     */
    private static void clearWidgets(Screen screen) {
        Compat.clearScreenWidgets(screen);
    }

    private static void attach(Screen screen, long id) {
        if (hostSurface == id) return;
        hostSurface = id;
        if (settingsOpen) SettingsSurface.attach(screen, id);
        else AiSurface.attach(screen, id);
    }

    public static void close() {
        if (closing) return;
        closing = true;
        Minecraft mc = Minecraft.getInstance();
        if (host != null) {
            clearWidgets(host);
            Compat.dismissScreen(mc, host);
        }
        host = null;
        hostSurface = -1;
        settingsOpen = false;
        closing = false;
    }

    public static boolean isOpen() { return host != null; }
}
