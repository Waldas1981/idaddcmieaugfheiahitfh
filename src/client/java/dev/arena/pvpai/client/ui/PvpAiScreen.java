package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.client.widgets.Draw;
import dev.arena.pvpai.client.widgets.Theme;
import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The mod's panel: a plain vanilla {@link Screen} full of plain vanilla {@link Button}s.
 *
 * <p>Everything clickable here is a button registered with the screen, so the game's own input
 * pipeline decides what was clicked. The previous version hit-tested clicks by hand against
 * rectangles it computed itself; that had to agree with drawing, GUI scale, panel origin and
 * scissor at once, and when it did not, every button silently did nothing. This design cannot have
 * that bug: there is no code of ours between a click and the button it lands on.
 *
 * <p>The screen stays open while the AI runs, which is why {@link #isPauseScreen()} is false.
 */
public final class PvpAiScreen extends Screen {

    static final String[] SETTING_TABS = {
            "General", "Combat", "Movement", "Placement", "Healing", "Loot", "Kit", "Safety", "Learning", "Server"
    };

    private boolean settings;
    private int tab;
    private List<Button> controls = List.of();
    private boolean openedLogged;
    private boolean renderedLogged;

    private PvpAiScreen(Component title, boolean settings) {
        super(title);
        this.settings = settings;
    }

    public static PvpAiScreen dashboard() {
        return new PvpAiScreen(Component.literal("Arena PvP AI"), false);
    }

    public static PvpAiScreen settings() {
        return new PvpAiScreen(Component.literal("Arena PvP AI - Settings"), true);
    }

    boolean isSettings() { return settings; }

    int settingsTab() { return tab; }

    /**
     * Registers every control with the screen.
     *
     * <p>{@code clearWidgets()} first, because vanilla calls {@code init()} again on resize and on
     * every rebuild; appending without clearing would stack duplicate controls on top of each other,
     * so the topmost one takes the click and the rest look dead.
     */
    @Override
    protected void init() {
        buildControls();
    }

    /**
     * Vanilla's resize / re-layout hook. {@code Screen.init(int,int)} calls {@code init()} the
     * first time and {@code repositionElements()} on every later call (verified in bytecode), so
     * the rebuild has to live in both - otherwise the first click after the panel opens would
     * rebuild nothing and the controls would freeze in their opening state.
     */
    @Override
    protected void repositionElements() {
        buildControls();
    }

    /**
     * Builds the controls. NOT named rebuildWidgets(): vanilla's Screen already has a
     * protected rebuildWidgets(), and a private method with that name was rejected by javac as a
     * weaker-access override. Renamed after the real compiler said so.
     */
    private void buildControls() {
        clearWidgets();
        PvpConfig cfg = ConfigManager.get();
        controls = settings
                ? SurfaceBuilder.settings(this, cfg)
                : SurfaceBuilder.dashboard(this, cfg);
        for (Button b : controls) {
            addRenderableWidget(b);
        }
        if (!openedLogged) {
            openedLogged = true;
            PvpAiClient.loggerInfo("panel opened: " + (settings ? "settings" : "dashboard")
                    + ", " + controls.size() + " buttons, " + width + "x" + height);
        }
    }

    /**
     * Rebuilds the controls in place.
     *
     * <p>Goes through {@code Screen.init(width, height)} rather than {@code init()} directly: the
     * two-argument version sets the width/height fields first and then calls init(), and calling the
     * one-argument form by hand would lay the panel out using whichever window size was set last.
     * That is a resize bug waiting to happen, so every rebuild takes the same path vanilla does.
     */
    void rebuildNow() {
        // Deferred, never immediate. A button's onPress runs inside vanilla's own mouseClicked
        // loop over children(); calling clearWidgets() there would mutate that list mid-iteration.
        // The flag is honoured at the start of the next render, before super draws the children.
        pendingRebuild = true;
    }

    private boolean pendingRebuild;
    private long renderedFrames;

    void showSettings() {
        settings = true;
        rebuildNow();
    }

    void showDashboard() {
        settings = false;
        rebuildNow();
    }

    void selectSettingsTab(int index) {
        tab = index;
        rebuildNow();
    }

    void closeScreen() {
        ScreenRegistry.close();
    }

    /**
     * The screen is closed by Escape, the Close button, or leaving the world.
     *
     * <p>Note {@code removed()} is not the same as {@code onClose()}: the former runs for every
     * route out, including a resize, which is exactly the signal the registry needs.
     */
    @Override
    public boolean keyPressed(KeyEvent event) {
        // Vanilla handles Escape (which calls onClose -> removed) and lets the menu key close the
        // panel too. Returning true stops the key reaching anything underneath.
        if (dev.arena.pvpai.client.KeyBinds.openMenu != null
                && dev.arena.pvpai.client.KeyBinds.openMenu.matches(event)) {
            closeScreen();
            return true;
        }
        return super.keyPressed(event);
    }

    /**
     * Vanilla calls this when the screen is really gone: Escape, the Close button, or leaving the
     * world. Without it, ScreenRegistry kept believing the panel was still open after Escape and
     * the menu key became a no-op for the rest of the session.
     */
    @Override
    public void removed() {
        super.removed();
        ScreenRegistry.onPanelRemoved(this);
    }

    private long lastRebuildFrame = -1;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // One rebuild per frame at most. A handler that kept requesting rebuilds (or a rebuild that
        // itself requested one) would otherwise rebuild on every call and could spin.
        if (pendingRebuild) {
            pendingRebuild = false;
            if (lastRebuildFrame != renderedFrames) {
                lastRebuildFrame = renderedFrames;
                buildControls();
            }
        }
        renderedFrames++;
        if (!renderedLogged) {
            renderedLogged = true;
            PvpAiClient.loggerInfo("panel rendering at " + g.guiWidth() + "x" + g.guiHeight());
        }
        // Opaque backdrop: the world behind must not compete with the panel for the eye, and a
        // translucent scrim over a bright world made the buttons hard to see.
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xF0101216);
        drawChrome(g);

        // MANDATORY. Screen.extractRenderState is what iterates the `renderables` list and draws
        // every widget registered with addRenderableWidget - verified from the class bytecode, which
        // walks renderables and calls Renderable.extractRenderState on each. Overriding this method
        // without calling super therefore draws nothing: the panel appeared with no buttons on it,
        // which is exactly "the UI does not work". The version before this one had that bug.
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void drawChrome(GuiGraphicsExtractor g) {
        String title = settings ? "SETTINGS" : "ARENA PVP AI";
        Draw.textShadow(g, title, 16, 14, Theme.TEXT);
        Draw.divider(g, 16, 30, width - 32);

        if (settings) {
            Draw.right(g, "changes save immediately", width - 16, 14, Theme.TEXT_FAINT);
            return;
        }

        PvpAiClient ai = PvpAiClient.get();
        int x = 16 + 120 + 16;
        // The action buttons occupy x=152..height 40+6*24. The status block used to start at y=40 in
        // that same column, so the buttons drew on top of it and the readout looked missing. It now
        // starts below the last button and uses the full remaining width.
        int y = 40 + 7 * 24 + 8;
        int row = 24;

        if (ai == null) {
            Draw.text(g, "Client runtime did not initialise - check the log.", x, y, Theme.DANGER);
            return;
        }
        boolean armed = ai.isArmed();
        String state = armed ? "ACTIVE" : ai.safety().isPaused() ? "PAUSED" : "IDLE";
        int colour = armed ? Theme.SUCCESS : ai.safety().isPaused() ? Theme.WARN : Theme.TEXT_DIM;
        Draw.pill(g, state, x, y, colour);

        String blocked = ai.startBlockedReason();
        if (!blocked.isEmpty() && !armed) {
            Draw.text(g, "Blocked: " + Draw.ellipsis(blocked, width - x - 20), x, y + 18, Theme.DANGER);
        }

        WorldSnapshot world = ai.lastWorld();
        Decision d = ai.lastDecision();
        int ly = y + 40;
        int col = x;

        if (world != null) {
            SelfState s = world.self;
            Draw.healthBar(g, col, ly, 160, s.health, s.absorption);
            Draw.text(g, String.format("%.0f hp   food %.0f   %s", s.health, s.food,
                    s.sprinting ? "sprinting" : "walking"), col, ly + 10, Theme.TEXT_DIM);
            Draw.text(g, "held: " + shortId(s.heldItem), col, ly + 22, Theme.TEXT_DIM);
            Draw.text(g, "offhand: " + shortId(s.offhandItem), col, ly + 34, Theme.TEXT_DIM);

            // Automatic Mode readout: the detected style and the behaviours that are actually on,
            // so an automatic decision is visible instead of silent.
            dev.arena.pvpai.ai.AutoPlan plan = ai.autoPlan();
            // Before Start there is no engine plan yet; build a preview from the latest snapshot so
            // the detected style and available behaviours are visible without running the AI.
            if (plan == null && ConfigManager.get().auto.enabled) {
                plan = dev.arena.pvpai.ai.AutoPlan.build(world, ConfigManager.get());
            }
            if (plan != null) {
                Draw.text(g, "auto: " + Draw.ellipsis(plan.summary(),
                        Math.max(80, width - col - 20)), col, ly + 46, Theme.ACCENT);
                String behaviours = String.join(" / ", plan.behaviours());
                Draw.text(g, "on: " + Draw.ellipsis(behaviours, Math.max(80, width - col - 20)),
                        col, ly + 58, Theme.TEXT_DIM);
                if (!plan.warnings().isEmpty()) {
                    Draw.text(g, Draw.ellipsis("! " + plan.warnings().get(0),
                            Math.max(80, width - col - 20)), col, ly + 70, Theme.WARN);
                }
            } else if (cfgAutoOff()) {
                Draw.text(g, "auto: off - pick behaviours in Settings", col, ly + 46, Theme.TEXT_FAINT);
            }
        } else {
            Draw.text(g, "No world snapshot yet - press Start in a world.", col, ly, Theme.TEXT_FAINT);
        }

        int ry = ly + 84;
        if (d != null) {
            Draw.text(g, "goal: " + d.goal.name().toLowerCase(), col, ry, Theme.ACCENT);
            Draw.text(g, Draw.ellipsis(d.headline(), 200), col, ry + 12, Theme.TEXT_DIM);
            if (d.target != null) {
                Draw.text(g, String.format("target: %s  %.1f blocks", d.target.name, d.target.distance),
                        col, ry + 24, Theme.TEXT_DIM);
            }
        }
        if (ai.overlayVisible()) {
            Draw.text(g, "HUD overlay: on", col, ry + 40, Theme.TEXT_FAINT);
        }
        Draw.text(g, Draw.ellipsis(ai.log().recent(1).isEmpty() ? "" : ai.log().recent(1).get(0).formatted(), 220),
                col, ry + 54, Theme.TEXT_FAINT);
    }

    private static boolean cfgAutoOff() {
        return !ConfigManager.get().auto.enabled;
    }

    private static String shortId(String id) {
        if (id == null || id.isEmpty()) return "empty";
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    @Override
    public boolean isPauseScreen() {
        // False, so the AI keeps running while you configure it in single player.
        return false;
    }
}
