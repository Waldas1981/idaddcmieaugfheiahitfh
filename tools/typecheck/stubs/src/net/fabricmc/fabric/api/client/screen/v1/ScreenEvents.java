package net.fabricmc.fabric.api.client.screen.v1;
public final class ScreenEvents {
    public interface AfterInit {
        void afterInit(net.minecraft.client.Minecraft client,
                       net.minecraft.client.gui.screens.Screen screen, int width, int height);
    }
    public static net.fabricmc.fabric.api.event.Event<AfterInit> AFTER_INIT =
            new net.fabricmc.fabric.api.event.Event<AfterInit>() {
                public void register(AfterInit l) {}
            };
}
