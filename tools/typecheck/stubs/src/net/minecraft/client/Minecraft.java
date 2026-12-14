package net.minecraft.client;
import net.minecraft.client.gui.screens.Screen;
/**
 * Mirrors the 26.3 client entry point.
 *
 * <p>Deliberately has NO `screen` field and no accessor for one: 26.3 does not expose the open
 * screen at all (verified with javap -p), and the previous stub invented a field, which let a
 * dashboard ship that could never open.
 */
public class Minecraft {
    public static Minecraft getInstance() { return new Minecraft(); }
    public net.minecraft.client.gui.Font font = new net.minecraft.client.gui.Font();
    public net.minecraft.client.player.LocalPlayer player;
    public net.minecraft.client.multiplayer.ClientLevel level;
    public net.minecraft.client.multiplayer.MultiPlayerGameMode gameMode;
    public net.minecraft.world.entity.Entity crosshairPickEntity;
    public Options options = new Options();
    public com.mojang.blaze3d.platform.Window getWindow() { return new com.mojang.blaze3d.platform.Window(); }
    public MouseHandler mouseHandler = new MouseHandler();
    /** The only way a mod changes screen in 26.3. */
    public void setScreenAndShow(Screen screen) {}
    public static final class MouseHandler {
        public double xpos() { return 0; }
        public double ypos() { return 0; }
        public boolean isMouseGrabbed() { return true; }
    }
    public static final class Options {
        public KeyMapping[] keyMappings = new KeyMapping[0];
        // hideGui moved off Options in 26.3; deliberately absent here so the stub cannot hide it.
    }
}
