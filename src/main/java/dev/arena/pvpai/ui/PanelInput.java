package dev.arena.pvpai.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * The input state machine of the mod's panel: hit-testing, press/release, slider drag, wheel.
 *
 * <p>It is plain Java on purpose. The dashboard's original failure was invisible to the build and
 * invisible to the tests, because the code that decided "what does a click do" was entangled with
 * Minecraft types and could only ever run inside a game client. Everything in here can be exercised
 * with numbers, so a mis-registered control or an off-by-one in a hit rectangle is a failing test
 * rather than a button that does not respond in game.
 *
 * <p>Coordinates are absolute GUI pixels - the same space vanilla's mouse events use. Mixing that up
 * with panel-relative space shifts every control by the panel origin, which is exactly the kind of
 * bug that makes a whole UI look dead.
 */
public final class PanelInput {

    private final List<Control> controls;
    private final int x, y, w, h;
    private Control dragging;

    public PanelInput(List<Control> controls, int x, int y, int w, int h) {
        this.controls = controls == null ? new ArrayList<>() : controls;
        this.x = x; this.y = y; this.w = w; this.h = h;
    }

    public List<Control> controls() { return controls; }

    /** True when the control is within the panel's own rectangle. */
    private boolean inside(Control c) {
        return c.x >= x && c.y >= y && c.x + c.w <= x + w && c.y + c.h <= y + h;
    }

    public boolean dragging() { return dragging != null; }

    /**
     * True when the point is inside the panel's chrome, which is slightly larger than its content
     * because the panel draws a border and a title bar around it.
     */
    public boolean contains(double mx, double my) {
        return mx >= x - 8 && mx <= x + w + 8 && my >= y - 30 && my <= y + h + 8;
    }

    /**
     * A left-button press.
     *
     * @return true when the click was consumed - by a control, or by the panel background. False
     *     means the click was outside everything and the caller may close the panel.
     */
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return false;
        for (Control c : controls) {
            // Drawing is clipped to the panel, so a control outside it must not be clickable here
            // either - otherwise an invisible button takes the click meant for something else.
            if (!inside(c)) continue;
            if (c.hovered(mx, my)) {
                press(c, mx);
                return true;
            }
        }
        return contains(mx, my);
    }

    public void mouseReleased() {
        dragging = null;
    }

    /** A drag only moves a slider that was pressed; dragging the background does nothing. */
    public void mouseDragged(double mx) {
        if (dragging != null) setFromMouse(dragging, mx);
    }

    /** @return true when the wheel was consumed by the panel. */
    public boolean mouseScrolled(double mx, double my, double vertical) {
        if (vertical == 0) return false;
        if (!contains(mx, my)) return false;
        for (Control c : controls) {
            if (!inside(c)) continue;
            if (c.kind == Control.Kind.SLIDER && c.hovered(mx, my)) {
                adjust(c, vertical > 0 ? c.step : -c.step);
                return true;
            }
        }
        return true;
    }

    /** The wheel only nudges a slider the cursor is over, so a fine value needs no pixel hunting. */
    private void press(Control c, double mouseX) {
        switch (c.kind) {
            case BUTTON -> {
                if (c.onClick != null) c.onClick.accept(c);
            }
            case TOGGLE -> {
                boolean next = !c.on();
                if (c.onToggle != null) c.onToggle.accept(next);
            }
            case SLIDER -> {
                dragging = c;
                setFromMouse(c, mouseX);
            }
        }
    }

    private void setFromMouse(Control c, double mouseX) {
        double start = c.x + 2;
        double span = Math.max(1, c.w - 4);
        double ratio = Math.max(0, Math.min(1, (mouseX - start) / span));
        double raw = c.min + (c.max - c.min) * ratio;
        c.value = c.step > 0 ? Math.round(raw / c.step) * c.step : raw;
        c.value = Math.max(c.min, Math.min(c.max, c.value));
        if (c.onSlide != null) c.onSlide.accept(c.value);
    }

    private void adjust(Control c, double delta) {
        c.value = Math.max(c.min, Math.min(c.max, c.snapped() + delta));
        if (c.onSlide != null) c.onSlide.accept(c.value);
    }
}
