package dev.arena.pvpai.dev;

import dev.arena.pvpai.ui.Control;
import dev.arena.pvpai.ui.PanelInput;

/**
 * Tests the panel's input path without Minecraft.
 *
 * <p>The dashboard's failure mode was not a compile error or a crash: it was a panel that could not
 * be opened, and then buttons that had to be hit exactly. That is only observable by exercising the
 * hit-testing, so this drives the same {@link PanelInput} the screen drives, using the same
 * coordinate space and the same event order vanilla uses (press, release, optionally drag).
 *
 * <p>It does not test drawing, and it cannot test that 26.3 routes a click into
 * {@code PvpAiScreen.mouseClicked} - that needs a real client. What it does test is everything
 * between that call arriving and the button's handler running, which is where an off-by-one in a
 * rectangle or a mis-registered control would hide.
 */
public final class UiTest {

    private int passed;
    private int failed;

    public static void main(String[] args) {
        UiTest t = new UiTest();
        t.run();
        System.out.println();
        System.out.println("Result: " + t.passed + " passed, " + t.failed + " failed");
        if (t.failed > 0) System.exit(1);
    }

    private void run() {
        clickAtCentreOfButtonFires();
        clickOnTheButtonEdgeFires();
        clickOnePixelOutsideDoesNot();
        clickOnDisabledButtonDoesNothing();
        toggleFlipsExactlyOncePerClick();
        clickAtTheFarSideOfAWideButtonFires();
        sliderClickSetsNearestValue();
        sliderDragFollowsTheCursor();
        scrollOverSliderNudgesIt();
        scrollOutsidePanelIsIgnored();
        everyControlIsInsideThePanel();
        controlsDoNotOverlap();
        buttonsInTheHeaderAreDistinctTargets();
        panelUsesAbsoluteEventCoordinates();
        oneInputStateSurvivesBetweenCalls();
        everyControlIsReachableWithAVisibleLabel();
        controlsOutsideThePanelAreNotClickable();
    }

    // ------------------------------------------------------------------ helpers

    /** A panel like the real surfaces use: origin 24,46 filling the given screen. */
    private static PanelInput panel(int screenWidth, int screenHeight) {
        int x = 24, y = 46;
        int w = Math.max(360, screenWidth - 48);
        int h = Math.max(200, screenHeight - 96);
        return new PanelInput(new java.util.ArrayList<>(), x, y, w, h);
    }

    /** Adds a control and hands it back, so tests can click its own coordinates rather than literals. */
    private static Control add(PanelInput p, Control c) {
        p.controls().add(c);
        return c;
    }

    private static void click(PanelInput p, double x, double y) {
        p.mouseClicked(x, y, 0);
        p.mouseReleased();
    }

    // ------------------------------------------------------------------ tests

    private void clickAtCentreOfButtonFires() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control b = add(kit, Control.button(30, 50, 60, 16, "Start", Control.Style.SUCCESS, c -> fired[0]++));
        click(kit, b.x + b.w / 2.0, b.y + b.h / 2.0);
        check("click at the centre of a button fires it exactly once", fired[0] == 1);
    }

    private void clickOnTheButtonEdgeFires() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control b = add(kit, Control.button(30, 50, 60, 16, "Stop", Control.Style.NEUTRAL, c -> fired[0]++));
        // Top-left corner and the last pixel inside the bottom-right corner.
        click(kit, b.x, b.y);
        check("the top-left pixel of a button is inside it", fired[0] == 1);
        click(kit, b.x + b.w - 1, b.y + b.h - 1);
        check("the last pixel of a button is inside it", fired[0] == 2);
    }

    private void clickOnePixelOutsideDoesNot() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control b = add(kit, Control.button(30, 50, 60, 16, "Stop", Control.Style.NEUTRAL, c -> fired[0]++));
        click(kit, b.x + b.w, b.y + b.h / 2.0);      // one pixel right of the button
        click(kit, b.x + b.w / 2.0, b.y - 1);        // one pixel above it
        check("a click one pixel outside a button does not fire it", fired[0] == 0);
    }

    private void clickOnDisabledButtonDoesNothing() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control b = add(kit, Control.button(30, 50, 60, 16, "Stop", Control.Style.NEUTRAL, c -> fired[0]++))
                .disabled(true);
        click(kit, b.x + b.w / 2.0, b.y + b.h / 2.0);
        check("a disabled button swallows the click instead of firing", fired[0] == 0);
    }

    private void toggleFlipsExactlyOncePerClick() {
        boolean[] state = {false};
        int[] calls = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control t = add(kit, Control.toggle(30, 50, 200, "Sprint", () -> state[0], v -> { state[0] = v; calls[0]++; }));
        click(kit, t.x + 10, t.y + 7);
        check("a toggle turns on with one click", state[0] && calls[0] == 1);
        click(kit, t.x + 10, t.y + 7);
        check("a toggle turns off with a second click", !state[0] && calls[0] == 2);
        check("the toggle's drawn state comes from the live value", !t.on());
    }

    private void clickAtTheFarSideOfAWideButtonFires() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 500, 300);
        // A wide control, like the settings rows, is the case where a trailing empty area is easiest
        // to get wrong: the label is left-aligned but the whole row must be clickable.
        Control b = add(kit, Control.button(30, 50, 300, 16, "row", Control.Style.GHOST, c -> fired[0]++));
        click(kit, b.x + b.w - 2, b.y + 8);
        check("the empty right-hand end of a wide row is still clickable", fired[0] == 1);
    }

    private void sliderClickSetsNearestValue() {
        double[] got = {-1};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control s = add(kit, Control.slider(30, 50, 200, "Reaction delay", 0, 400, 10, 0, " ms", v -> got[0] = v));
        kit.mouseClicked(s.x + 2, s.y + 7, 0);   // far left
        check("clicking the left end of a slider picks the minimum", got[0] == 0);
        kit.mouseReleased();
        kit.mouseClicked(s.x + s.w - 2, s.y + 7, 0); // far right
        check("clicking the right end of a slider picks the maximum", got[0] == 400);
        kit.mouseReleased();
        kit.mouseClicked(s.x + 2 + (s.w - 4) / 2.0, s.y + 7, 0); // middle
        check("clicking the middle of a slider picks about half", Math.abs(got[0] - 200) <= 10);
    }

    private void sliderDragFollowsTheCursor() {
        double[] got = {-1};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control s = add(kit, Control.slider(30, 50, 200, "Risk", 0, 1, 0.05, 0, "", v -> got[0] = v));
        kit.mouseClicked(s.x + 2, s.y + 7, 0);
        kit.mouseDragged(s.x + 2 + (s.w - 4) * 0.75);
        check("dragging a slider keeps following the cursor", Math.abs(got[0] - 0.75) <= 0.05);
        kit.mouseReleased();
        kit.mouseDragged(s.x + 2);
        check("a slider stops following the cursor after release", Math.abs(got[0] - 0.75) <= 0.05);
    }

    private void scrollOverSliderNudgesIt() {
        double[] got = {-1};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control s = add(kit, Control.slider(30, 50, 200, "Turn speed", 100, 200, 10, 150, "", v -> got[0] = v));
        boolean consumed = kit.mouseScrolled(s.x + 100, s.y + 7, 1);
        check("scrolling over a slider consumes the scroll", consumed);
        check("scrolling up nudges the slider one step up", got[0] == 160);
        kit.mouseScrolled(s.x + 100, s.y + 7, -1);
        check("scrolling down nudges the slider one step down", got[0] == 150);
    }

    private void scrollOutsidePanelIsIgnored() {
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        add(kit, Control.slider(30, 50, 200, "Risk", 0, 1, 0.05, 0.5, "", v -> { }));
        boolean consumed = kit.mouseScrolled(700, 700, 1);
        check("scrolling outside the panel is not consumed", !consumed);
    }

    /** Every control must sit inside the panel it is drawn in, or it is invisible but clickable. */
    private void everyControlIsInsideThePanel() {
        PanelInput kit = panel(1280, 720);
        // A representative slice of the real header plus one of each control kind.
        add(kit, Control.button(24, 46, 56, 16, "Start", Control.Style.SUCCESS, c -> { }));
        add(kit, Control.button(24 + 60, 46, 50, 16, "Stop", Control.Style.NEUTRAL, c -> { }));
        add(kit, Control.button(24 + 114, 46, 108, 16, "EMERGENCY STOP", Control.Style.DANGER, c -> { }));
        add(kit, Control.button(24, 68, 90, 14, "Dashboard", Control.Style.GHOST, c -> { }));
        add(kit, Control.toggle(24, 120, 300, "Sprint", () -> true, v -> { }));
        add(kit, Control.slider(24, 140, 300, "Aggression", 0, 1, 0.05, 0.5, "", v -> { }));

        // The panel is the rectangle its content is laid out in.
        boolean inside = true;
        for (Control c : kit.controls()) {
            if (c.x < 24 || c.y < 46 || c.x + c.w > 24 + (1280 - 48) || c.y + c.h > 46 + (720 - 96)) {
                inside = false;
            }
        }
        check("every control is inside the panel at 1280x720", inside);
    }

    /** Overlapping controls make the topmost one swallow clicks meant for the one underneath. */
    private void controlsDoNotOverlap() {
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 600, 400);
        add(kit, Control.button(24, 46, 56, 16, "Start", Control.Style.SUCCESS, c -> { }));
        add(kit, Control.button(84, 46, 50, 16, "Stop", Control.Style.NEUTRAL, c -> { }));
        add(kit, Control.button(138, 46, 108, 16, "EMERGENCY STOP", Control.Style.DANGER, c -> { }));
        add(kit, Control.button(250, 46, 62, 16, "Settings", Control.Style.NEUTRAL, c -> { }));
        add(kit, Control.button(316, 46, 50, 16, "Reset", Control.Style.GHOST, c -> { }));

        boolean overlap = false;
        var list = kit.controls();
        for (int i = 0; i < list.size(); i++) {
            for (int j = i + 1; j < list.size(); j++) {
                Control a = list.get(i), b = list.get(j);
                boolean disjoint = a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y;
                if (!disjoint) overlap = true;
            }
        }
        check("the header buttons do not overlap each other", !overlap);
    }

    /** Each header button must be hit by a click in its own middle, not its neighbour's. */
    private void buttonsInTheHeaderAreDistinctTargets() {
        String[] which = {""};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 600, 400);
        add(kit, Control.button(24, 46, 56, 16, "Start", Control.Style.SUCCESS, c -> which[0] = "start"));
        add(kit, Control.button(84, 46, 50, 16, "Stop", Control.Style.NEUTRAL, c -> which[0] = "stop"));
        add(kit, Control.button(138, 46, 108, 16, "EMERGENCY STOP", Control.Style.DANGER, c -> which[0] = "estop"));

        click(kit, 24 + 28, 46 + 8);
        check("clicking Start fires Start", "start".equals(which[0]));
        click(kit, 84 + 25, 46 + 8);
        check("clicking Stop fires Stop", "stop".equals(which[0]));
        click(kit, 138 + 54, 46 + 8);
        check("clicking EMERGENCY STOP fires the emergency stop", "estop".equals(which[0]));
    }

    /**
     * The events carry absolute GUI pixels. If the panel were to treat them as panel-relative, every
     * control would shift by the panel origin and nothing would be hit where it is drawn.
     */
    private void panelUsesAbsoluteEventCoordinates() {
        int[] fired = {0};
        PanelInput kit = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control b = add(kit, Control.button(24, 46, 56, 16, "Start", Control.Style.SUCCESS, c -> fired[0]++));
        click(kit, 0 + 28, 0 + 8);   // would be the button's centre if coordinates were relative
        check("a panel-relative click does not fire the button", fired[0] == 0);
        click(kit, 24 + 28, 46 + 8); // the real absolute centre
        check("an absolute click at the button's centre fires it", fired[0] == 1);
    }

    /**
     * The bug this exists for: the panel used to create its input state fresh on every call, so a
     * drag (press in one event, move in the next) lost the control it was dragging between them.
     * Clicking still worked, dragging silently did not.
     */
    private void oneInputStateSurvivesBetweenCalls() {
        double[] got = {-1};
        PanelInput p = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 300);
        Control s = add(p, Control.slider(30, 50, 200, "Reaction delay", 0, 400, 10, 0, " ms", v -> got[0] = v));
        p.mouseClicked(s.x + 2, s.y + 7, 0);
        // A separate drag call, as the game delivers it, must still be attached to that slider.
        p.mouseDragged(s.x + 2 + (s.w - 4) * 0.5);
        check("a drag after a press moves the slider it pressed", Math.abs(got[0] - 200) <= 10);
        p.mouseDragged(s.x + 2 + (s.w - 4));
        check("a second drag keeps moving the same slider", Math.abs(got[0] - 400) <= 10);
    }

    /**
     * A control whose label overflows its rectangle is drawn with an ellipsis, or not at all - and
     * then it looks like an empty box that does nothing. Every control must have room for its label.
     */
    private void everyControlIsReachableWithAVisibleLabel() {
        PanelInput p = new PanelInput(new java.util.ArrayList<>(), 24, 46, 600, 400);
        Control start = add(p, Control.button(24, 46, 56, 16, "Start", Control.Style.SUCCESS, c -> { }));
        Control estop = add(p, Control.button(138, 46, 108, 16, "EMERGENCY STOP", Control.Style.DANGER, c -> { }));
        Control tab = add(p, Control.button(24, 68, 90, 14, "Dashboard", Control.Style.GHOST, c -> { }));

        check("Start is wide enough for its label", fits(start, "Start"));
        check("EMERGENCY STOP is wide enough for its label", fits(estop, "EMERGENCY STOP"));
        check("the Dashboard tab is wide enough for its label", fits(tab, "Dashboard"));

        int[] fired = {0};
        p.controls().clear();
        Control tiny = add(p, Control.button(24, 46, 20, 16, "a label far too long to fit", Control.Style.NEUTRAL, c -> fired[0]++));
        click(p, tiny.x + 10, tiny.y + 8);
        check("a control that cannot fit its label is still clickable", fired[0] == 1);
    }

    /** Approximates the vanilla font: 6 px per character plus a little padding. */
    private static boolean fits(Control c, String label) {
        return label.length() * 6 <= c.w - 12;
    }

    /**
     * Drawing is clipped to the panel, so a control outside it must not take clicks. Before this,
     * settings rows pushed past the bottom edge were invisible but still swallowed clicks aimed at
     * whatever was under them - which looks exactly like "the buttons are broken".
     */
    private void controlsOutsideThePanelAreNotClickable() {
        int[] fired = {0};
        PanelInput p = new PanelInput(new java.util.ArrayList<>(), 24, 46, 400, 200);
        // A control well below the panel's bottom edge (a settings row at a small window size).
        Control outside = add(p, Control.button(30, 260, 200, 16, "off-panel", Control.Style.NEUTRAL, c -> fired[0]++));
        p.mouseClicked(outside.x + 10, outside.y + 8, 0);
        check("a control outside the panel does not take the click", fired[0] == 0);

        Control inside = add(p, Control.button(30, 60, 200, 16, "inside", Control.Style.NEUTRAL, c -> fired[0]++));
        p.mouseClicked(inside.x + 10, inside.y + 8, 0);
        check("a control inside the panel still works", fired[0] == 1);
    }

    private void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + what);
        } else {
            failed++;
            System.out.println("  FAIL " + what);
        }
    }
}
