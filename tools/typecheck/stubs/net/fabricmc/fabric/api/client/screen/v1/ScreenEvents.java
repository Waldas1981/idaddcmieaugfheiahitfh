package net.fabricmc.fabric.api.client.screen.v1;
public final class ScreenEvents {
    public interface AfterExtract {
        void afterExtract(net.minecraft.client.gui.screens.Screen screen,
                          net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                          int mouseX, int mouseY, float tickProgress);
    }
    public static net.fabricmc.fabric.api.event.Event<AfterExtract> afterExtract(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<AfterExtract>() { public void register(AfterExtract l) {} };
    }
}
