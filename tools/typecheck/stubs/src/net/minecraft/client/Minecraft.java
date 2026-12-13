package net.minecraft.client;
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
    public static final class MouseHandler {
        public double xpos() { return 0; }
        public double ypos() { return 0; }
    }
    // 26.3 does not expose a settable `screen`; Compat reaches these reflectively.
    public static final class Options {
        public KeyMapping[] keyMappings = new KeyMapping[0];
        // hideGui moved off Options in 26.3; deliberately absent here so the stub cannot hide it.
    }
}
