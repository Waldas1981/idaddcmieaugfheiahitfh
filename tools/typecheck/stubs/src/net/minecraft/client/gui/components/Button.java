package net.minecraft.client.gui.components;
import net.minecraft.network.chat.Component;
/** Mirrors 26.3: buttons are built with a Builder and registered on a Screen. */
public abstract class Button extends AbstractWidget implements Renderable {
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float d) {}
    protected Button(int x, int y, int w, int h, Component message) { super(x, y, w, h, message); }
    public static Builder builder(Component message, OnPress onPress) { return new Builder(message, onPress); }
    public interface OnPress { void onPress(Button button); }
    public static class Builder {
        private final Component message;
        private final OnPress onPress;
        private int x, y, w = 150, h = 20;
        public Builder(Component message, OnPress onPress) { this.message = message; this.onPress = onPress; }
        public Builder bounds(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; return this; }
        public Button build() { return new Button(x, y, w, h, message) { }; }
    }
}
