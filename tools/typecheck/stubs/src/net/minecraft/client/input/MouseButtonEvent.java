package net.minecraft.client.input;
/** 26.3 record: (x, y, MouseButtonInfo). The button lives on the info record, not here. */
public final class MouseButtonEvent implements InputWithModifiers {
    private final double x, y;
    private final MouseButtonInfo buttonInfo;
    public MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) {
        this.x = x; this.y = y; this.buttonInfo = buttonInfo;
    }
    public double x() { return x; }
    public double y() { return y; }
    public MouseButtonInfo buttonInfo() { return buttonInfo; }
    public int button() { return buttonInfo.button(); }
    public int input() { return buttonInfo.button(); }
    public int modifiers() { return buttonInfo.modifiers(); }
}
