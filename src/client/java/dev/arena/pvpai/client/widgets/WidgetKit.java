package dev.arena.pvpai.client.widgets;

import dev.arena.pvpai.client.Compat;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * A small retained-mode panel hosted on a vanilla {@link Screen}.
 *
 * <p>26.3's screen API gives mods per-screen events ({@code afterExtract}, mouse and keyboard)
 * instead of a screen subclass, so the panel draws itself and hit-tests its own controls. Keeping
 * every control in one list means the whole surface has exactly one input path, which is also what
 * makes the "click outside the panel does nothing" and "Escape closes the panel, not the chat
 * screen" behaviours easy to guarantee.
 */
public final class WidgetKit {

    private final List<Control> controls = new ArrayList<>();
    private int x, y, w, h;
    private String title = "";
    private String subtitle = "";
    private Painter background;
    private Painter foreground;
    private Runnable onClose;
    private boolean attached;
    private boolean open = true;
    private Screen host;
    private Control dragging;

    public WidgetKit bounds(int x, int y, int w, int h) {
        this.x = x; this.y = y; this.w = w; this.h = h;
        return this;
    }

    public WidgetKit title(String title, String subtitle) {
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        return this;
    }

    public WidgetKit background(Painter painter) { this.background = painter; return this; }

    public WidgetKit foreground(Painter painter) { this.foreground = painter; return this; }

    public WidgetKit onClose(Runnable action) { this.onClose = action; return this; }

    public int x() { return x; }
    public int y() { return y; }
    public int w() { return w; }
    public int h() { return h; }
    public int right() { return x + w; }
    public int bottom() { return y + h; }
    public String title() { return title; }

    public <T extends Control> T add(T control) {
        controls.add(control);
        return control;
    }

    public List<Control> controls() { return controls; }

    public boolean isOpen() { return open; }

    /** Called by the surface when the user asks to close it; keeps the panel and registry in sync. */
    public void requestClose() {
        if (!open) return;
        open = false;
        close();
    }

    private void close() {
        restore();
        if (onClose != null) onClose.run();
    }

    /** Attaches this panel to a screen exactly once. Safe to call again after {@link #restore()}. */
    public void attach(Screen screen) {
        if (attached) return;
        attached = true;
        host = screen;

        ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
            if (!open) return;
            // Dim the world so the panel reads as a modal surface.
            Draw.panel(g, 0, 0, Draw.screenWidth(g), Draw.screenHeight(g), Theme.SCRIM);
            drawChrome(g);
            if (background != null) background.paint(g, mouseX, mouseY);
            for (Control c : controls) drawControl(g, c, mouseX, mouseY);
            if (foreground != null) foreground.paint(g, mouseX, mouseY);
        });

        ScreenMouseEvents.beforeMouseClick(screen).register((s, event) -> {
            if (!open) return;
            Minecraft mc = Minecraft.getInstance();
            double mouseX = Compat.mouseGuiX(mc);
            double mouseY = Compat.mouseGuiY(mc);
            // Fabric's event exposes the raw button; only the left button drives the panel.
            if (event.button() != 0) return;
            for (Control c : controls) {
                if (c.hovered(mouseX, mouseY)) {
                    press(c, mouseX);
                    return;
                }
            }
        });

        ScreenMouseEvents.beforeMouseRelease(screen).register((s, event) -> dragging = null);

        ScreenMouseEvents.beforeMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
            if (!open) return;
            if (mouseX < x || mouseX > right() || mouseY < y || mouseY > bottom()) return;
            if (vertical == 0) return;
            // Wheel nudges any slider the cursor is over, so a fine value can be reached without
            // pixel-hunting the handle.
            for (Control c : controls) {
                if (c.kind == Control.Kind.SLIDER && c.hovered(mouseX, mouseY)) {
                    adjust(c, vertical > 0 ? c.step : -c.step);
                    return;
                }
            }
        });

        ScreenKeyboardEvents.beforeKeyPress(screen).register((s, event) -> {
            if (!open) return;
            if (event.key() == 256) { // Escape
                requestClose();
            }
        });
    }

    /** Removes this panel from the host screen. The vanilla screen is left exactly as it was. */
    public void restore() {
        open = false;
        dragging = null;
        attached = false;
        host = null;
    }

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

    private void drawChrome(GuiGraphicsExtractor g) {
        int px = x - 8, py = y - 30, pw = w + 16, ph = h + 38;
        Draw.panel(g, px, py, pw, ph, Theme.PANEL);
        Draw.outline(g, px, py, pw, ph, Theme.BORDER_STRONG);
        Draw.panel(g, px, py, pw, 1, Theme.ACCENT);
        Draw.textShadow(g, title, x, y - 24, Theme.TEXT);
        if (!subtitle.isEmpty()) Draw.right(g, Draw.ellipsis(subtitle, w - Draw.width(title) - 24), x + w, y - 24, Theme.TEXT_FAINT);
        Draw.divider(g, x, y - 12, w);
    }

    private static void drawControl(GuiGraphicsExtractor g, Control c, int mouseX, int mouseY) {
        boolean hovered = c.hovered(mouseX, mouseY);
        switch (c.kind) {
            case BUTTON -> {
                int fill, border, textColor;
                if (c.disabled) {
                    fill = Theme.SURFACE_DISABLED;
                    border = Theme.withAlpha(Theme.BORDER, 0x50);
                    textColor = Theme.TEXT_FAINT;
                } else {
                    switch (c.style) {
                        case PRIMARY -> {
                            fill = hovered ? Theme.ACCENT : Theme.ACCENT_DIM;
                            border = Theme.ACCENT;
                            textColor = Theme.TEXT_ON_ACCENT;
                        }
                        case DANGER -> {
                            fill = hovered ? Theme.DANGER : Theme.withAlpha(Theme.DANGER, 0xCC);
                            border = Theme.DANGER;
                            textColor = Theme.TEXT;
                        }
                        case SUCCESS -> {
                            fill = hovered ? Theme.SUCCESS : Theme.withAlpha(Theme.SUCCESS, 0xCC);
                            border = Theme.SUCCESS;
                            textColor = Theme.TEXT_ON_ACCENT;
                        }
                        case GHOST -> {
                            fill = hovered ? Theme.withAlpha(Theme.SURFACE_HOVER, 0x80) : 0x00000000;
                            border = hovered ? Theme.BORDER_STRONG : Theme.withAlpha(Theme.BORDER, 0x00);
                            textColor = Theme.TEXT_DIM;
                        }
                        default -> {
                            fill = hovered ? Theme.SURFACE_HOVER : Theme.SURFACE;
                            border = Theme.BORDER_STRONG;
                            textColor = Theme.TEXT;
                        }
                    }
                }
                if (c.active) {
                    fill = Theme.withAlpha(Theme.ACCENT, 0x55);
                    border = Theme.ACCENT;
                    textColor = Theme.TEXT;
                }
                Draw.panel(g, c.x, c.y, c.w, c.h, fill);
                Draw.outline(g, c.x, c.y, c.w, c.h, border);
                Draw.centered(g, Draw.ellipsis(c.label, c.w - 12), c.x + c.w / 2, c.y + (c.h - 8) / 2, textColor);
            }
            case TOGGLE -> {
                boolean on = c.on();
                Draw.panel(g, c.x, c.y, c.w, c.h, hovered ? Theme.SURFACE_HOVER : Theme.SURFACE);
                Draw.outline(g, c.x, c.y, c.w, c.h, hovered ? Theme.BORDER_STRONG : Theme.BORDER);
                Draw.text(g, Draw.ellipsis(c.label, c.w - 44), c.x + 6, c.y + 3, Theme.TEXT);
                Draw.toggle(g, c.x + c.w - 32, c.y + 1, on);
            }
            case SLIDER -> {
                Draw.panel(g, c.x, c.y, c.w, c.h, hovered ? Theme.SURFACE_HOVER : Theme.SURFACE);
                Draw.outline(g, c.x, c.y, c.w, c.h, hovered ? Theme.BORDER_STRONG : Theme.BORDER);
                double v = c.snapped();
                String shown = c.step >= 1 ? String.valueOf((long) Math.round(v)) : String.format("%.2f", v);
                String labelText = c.label + ": " + shown + c.suffix;
                Draw.text(g, Draw.ellipsis(labelText, c.w - 12), c.x + 6, c.y + 3, Theme.TEXT);
                int trackY = c.y + c.h - 3;
                Draw.panel(g, c.x + 4, trackY, c.w - 8, 2, Theme.SURFACE_DISABLED);
                int knob = c.x + 4 + (int) ((c.w - 8) * c.ratio());
                Draw.panel(g, knob - 1, trackY - 3, 3, 8, Theme.ACCENT);
            }
        }
    }

    public interface Painter {
        void paint(GuiGraphicsExtractor g, int mouseX, int mouseY);
    }
}
