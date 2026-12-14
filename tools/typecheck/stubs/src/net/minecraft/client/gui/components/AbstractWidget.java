package net.minecraft.client.gui.components;
import net.minecraft.network.chat.Component;
/** Mirrors 26.3: active/visible/message are public fields on the widget. */
public abstract class AbstractWidget {
    public boolean active = true;
    public boolean visible = true;
    protected int width, height;
    protected Component message;
    protected AbstractWidget(int x, int y, int w, int h, Component message) {
        this.width = w; this.height = h; this.message = message;
    }
    public void setMessage(Component message) { this.message = message; }
    public Component getMessage() { return message; }
}
