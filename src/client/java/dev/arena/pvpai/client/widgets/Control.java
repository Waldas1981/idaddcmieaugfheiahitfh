package dev.arena.pvpai.client.widgets;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * A square taken by a clickable control in a {@link WidgetKit} panel.
 *
 * <p>This is a hit rectangle plus its handler, not a Minecraft widget: 26.3 exposes screen events
 * (extract and mouse/keyboard) rather than expecting mods to add widgets to vanilla screens, so the
 * panel owns its own input. Each control draws itself with the same {@link Draw} helpers the rest of
 * the UI uses, which keeps the whole surface visually identical.
 */
public final class Control {

    public enum Kind { BUTTON, SLIDER, TOGGLE }

    public enum Style { PRIMARY, DANGER, SUCCESS, NEUTRAL, GHOST }

    public final Kind kind;
    public int x, y, w, h;
    /** Button caption, or the slider/toggle label. */
    public String label;
    /** Extra text shown under the control (buttons) or the supported-value hint (sliders). */
    public String hint = "";
    public Style style = Style.NEUTRAL;
    public boolean active;
    public boolean disabled;

    // button
    public Consumer<Control> onClick;
    // slider
    public double min, max, step, value;
    public String suffix = "";
    public DoubleConsumer onSlide;
    // toggle
    public BooleanSupplier state;
    public Consumer<Boolean> onToggle;

    private Control(Kind kind, int x, int y, int w, int h, String label) {
        this.kind = kind;
        this.x = x; this.y = y; this.w = w; this.h = h;
        this.label = label == null ? "" : label;
    }

    public static Control button(int x, int y, int w, int h, String label, Style style, Consumer<Control> onClick) {
        Control c = new Control(Kind.BUTTON, x, y, w, h, label);
        c.style = style;
        c.onClick = onClick;
        return c;
    }

    public static Control slider(int x, int y, int w, String label, double min, double max, double step,
                                 double value, String suffix, DoubleConsumer onSlide) {
        Control c = new Control(Kind.SLIDER, x, y, w, 14, label);
        c.min = min; c.max = max;
        c.step = step <= 0 ? (max - min) / 100.0 : step;
        c.value = Math.max(min, Math.min(max, value));
        c.suffix = suffix == null ? "" : suffix;
        c.onSlide = onSlide;
        return c;
    }

    public static Control toggle(int x, int y, int w, String label, BooleanSupplier state, Consumer<Boolean> onChange) {
        Control c = new Control(Kind.TOGGLE, x, y, w, 14, label);
        c.state = state;
        c.onToggle = onChange;
        return c;
    }

    public Control style(Style s) { this.style = s; return this; }

    public Control hint(String h) { this.hint = h == null ? "" : h; return this; }

    public Control disabled(boolean d) { this.disabled = d; return this; }

    /** Marks a control as a current selection (highlighted, like an active tab). */
    public Control active(boolean a) { this.active = a; return this; }

    public boolean hovered(double mouseX, double mouseY) {
        return !disabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    public boolean on() { return state != null && state.getAsBoolean(); }

    /** Rounded slider value, snapped to the configured step. */
    public double snapped() {
        double raw = value;
        if (step > 0) raw = Math.round(raw / step) * step;
        return Math.max(min, Math.min(max, raw));
    }

    /** 0..1 position of the handle. */
    public double ratio() {
        return max <= min ? 0 : Math.max(0, Math.min(1, (value - min) / (max - min)));
    }
}
