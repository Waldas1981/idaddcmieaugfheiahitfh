package dev.arena.pvpai.client.ui;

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
        host.clearWidgets();
        hostSurface = -1;
        attach(host, id);
    }

    private static void open(Boolean settings) {
        Minecraft mc = Minecraft.getInstance();
        settingsOpen = settings != null;
        closing = false;
        if (host == null || mc.screen != host) {
            host = mc.screen != null ? mc.screen : new ChatScreen("");
            if (mc.screen != host) mc.setScreen(host);
        }
        hostSurface = -1;
        attach(host, nextId++);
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
            host.clearWidgets();
            if (mc.screen == host) mc.setScreen(null);
        }
        host = null;
        hostSurface = -1;
        settingsOpen = false;
        closing = false;
    }

    public static boolean isOpen() { return host != null; }
}
