package net.fabricmc.fabric.api.client.screen.v1;
public final class ScreenEvents {
    public interface AfterInit {
        void afterInit(net.minecraft.client.Minecraft client,
                       net.minecraft.client.gui.screens.Screen screen, int width, int height);
    }
    public interface Remove {
        void onRemove(net.minecraft.client.gui.screens.Screen screen);
    }
    public static final net.fabricmc.fabric.api.event.Event<AfterInit> AFTER_INIT =
            new net.fabricmc.fabric.api.event.Event<AfterInit>() {
                public void register(AfterInit l) {}
            };
    /** Fired after Screen.removed(), i.e. the screen is really closed. Real Fabric 26.3 API. */
    public static net.fabricmc.fabric.api.event.Event<Remove> remove(net.minecraft.client.gui.screens.Screen screen) {
        return new net.fabricmc.fabric.api.event.Event<Remove>() { public void register(Remove l) {} };
    }
}
