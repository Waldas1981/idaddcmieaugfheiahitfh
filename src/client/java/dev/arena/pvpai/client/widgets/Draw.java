package dev.arena.pvpai.client.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Drawing helpers.
 *
 * <p>Only methods that Fabric's own 26.3 test mods call are used here, and they are all on
 * {@link GuiGraphicsExtractor}: {@code fill}, {@code text(Font, String, int, int, int)},
 * {@code centeredText(Font, String, int, int, int)}, {@code guiWidth} and {@code guiHeight}.
 * That is deliberate: this is the one file a future version break has to touch.
 */
public final class Draw {
    private Draw() {}

    public static Font font() { return Minecraft.getInstance().font; }

    public static int width(String text) { return text == null ? 0 : font().width(text); }

    public static int screenWidth(GuiGraphicsExtractor g) { return g.guiWidth(); }

    public static int screenHeight(GuiGraphicsExtractor g) { return g.guiHeight(); }

    public static void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        if (text == null || text.isEmpty()) return;
        g.text(font(), text, x, y, color);
    }

    /**
     * Panel headers. 26.3's extractor text call takes no shadow flag, so this is the same call as
     * {@link #text} and exists only to keep the intent visible at the call site.
     */
    public static void textShadow(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        text(g, text, x, y, color);
    }

    public static void centered(GuiGraphicsExtractor g, String text, int centerX, int y, int color) {
        if (text == null || text.isEmpty()) return;
        g.centeredText(font(), text, centerX, y, color);
    }

    public static void right(GuiGraphicsExtractor g, String text, int rightX, int y, int color) {
        if (text == null || text.isEmpty()) return;
        g.text(font(), text, rightX - font().width(text), y, color);
    }

    /** Truncates with an ellipsis when the text does not fit. */
    public static String ellipsis(String text, int maxWidth) {
        if (text == null) return "";
        if (width(text) <= maxWidth) return text;
        String dots = "...";
        int budget = maxWidth - width(dots);
        if (budget <= 0) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (width(sb.toString() + c) > budget) break;
            sb.append(c);
        }
        return sb + dots;
    }

    /** Clips a string so it never runs past {@code rightX}; a hard cut, no ellipsis. */
    public static String clip(String text, int maxWidth) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            if (width(sb.toString() + c) > maxWidth) break;
            sb.append(c);
        }
        return sb.toString();
    }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + h, fill);
    }

    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, Theme.PANEL_ALT);
        outline(g, x, y, w, h, Theme.BORDER);
    }

    public static void inset(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, Theme.PANEL);
        outline(g, x, y, w, h, Theme.withAlpha(Theme.BORDER, 0x80));
    }

    public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double pct, int color) {
        double c = Math.max(0, Math.min(1, pct));
        panel(g, x, y, w, h, Theme.SURFACE_DISABLED);
        int filled = (int) Math.round(w * c);
        if (filled > 0) panel(g, x, y, filled, h, color);
        outline(g, x, y, w, h, Theme.withAlpha(Theme.BORDER, 0x90));
    }

    public static void pill(GuiGraphicsExtractor g, String label, int x, int y, int color) {
        int w = width(label) + 10;
        panel(g, x, y, w, 13, Theme.withAlpha(color, 0x40));
        outline(g, x, y, w, 13, Theme.withAlpha(color, 0xB0));
        text(g, label, x + 5, y + 3, color);
    }

    public static void divider(GuiGraphicsExtractor g, int x, int y, int w) {
        panel(g, x, y, w, 1, Theme.withAlpha(Theme.BORDER, 0xAA));
    }

    public static void toggle(GuiGraphicsExtractor g, int x, int y, boolean on) {
        int w = 26, h = 12;
        int fill = on ? Theme.SUCCESS : Theme.SURFACE;
        panel(g, x, y, w, h, Theme.withAlpha(fill, 0xCC));
        outline(g, x, y, w, h, Theme.withAlpha(on ? Theme.SUCCESS : Theme.BORDER_STRONG, 0xDD));
        int knobX = on ? x + w - 10 : x + 2;
        panel(g, knobX, y + 2, 8, h - 4, on ? Theme.TEXT : Theme.TEXT_DIM);
    }

    public static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean checked) {
        panel(g, x, y, 11, 11, Theme.SURFACE);
        outline(g, x, y, 11, 11, checked ? Theme.ACCENT : Theme.BORDER_STRONG);
        if (checked) panel(g, x + 3, y + 3, 5, 5, Theme.ACCENT);
    }

    public static void healthBar(GuiGraphicsExtractor g, int x, int y, int w, float health, float absorption) {
        bar(g, x, y, w, 6, health / 20.0, health > 12 ? Theme.SUCCESS : health > 6 ? Theme.WARN : Theme.DANGER);
        if (absorption > 0) bar(g, x, y + 7, w, 3, absorption / 20.0, Theme.ENERGY);
    }
}
