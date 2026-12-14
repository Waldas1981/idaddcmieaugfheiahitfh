package net.fabricmc.fabric.api.client.screen.v1;
public final class ScreenKeyboardEvents {
    public interface BeforeKeyPress {
        void beforeKeyPress(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.input.KeyEvent event);
    }
    public interface BeforeKeyRelease {
        void beforeKeyRelease(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.input.KeyEvent event);
    }
    public static net.fabricmc.fabric.api.event.Event<BeforeKeyPress> beforeKeyPress(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<BeforeKeyPress>() { public void register(BeforeKeyPress l) {} };
    }
    public static net.fabricmc.fabric.api.event.Event<BeforeKeyRelease> beforeKeyRelease(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<BeforeKeyRelease>() { public void register(BeforeKeyRelease l) {} };
    }
}
