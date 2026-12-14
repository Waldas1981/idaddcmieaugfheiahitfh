package net.fabricmc.fabric.api.client.screen.v1;
public final class ScreenMouseEvents {
    public interface BeforeMouseClick {
        void beforeMouseClick(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.input.MouseButtonEvent event);
    }
    public interface BeforeMouseRelease {
        void beforeMouseRelease(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.input.MouseButtonEvent event);
    }
    public interface BeforeMouseScroll {
        void beforeMouseScroll(net.minecraft.client.gui.screens.Screen screen, double mouseX, double mouseY,
                               double horizontalAmount, double verticalAmount);
    }
    public static net.fabricmc.fabric.api.event.Event<BeforeMouseClick> beforeMouseClick(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<BeforeMouseClick>() { public void register(BeforeMouseClick l) {} };
    }
    public static net.fabricmc.fabric.api.event.Event<BeforeMouseRelease> beforeMouseRelease(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<BeforeMouseRelease>() { public void register(BeforeMouseRelease l) {} };
    }
    public static net.fabricmc.fabric.api.event.Event<BeforeMouseScroll> beforeMouseScroll(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<BeforeMouseScroll>() { public void register(BeforeMouseScroll l) {} };
    }
}
