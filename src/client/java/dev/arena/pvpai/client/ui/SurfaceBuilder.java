package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.client.widgets.Draw;
import dev.arena.pvpai.client.widgets.Theme;
import dev.arena.pvpai.config.KitRegistry;
import dev.arena.pvpai.config.PvpConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Builds the panel out of vanilla {@link Button} widgets.
 *
 * <p>This replaced a hand-rolled hit-testing layer. That layer's rectangles had to agree, by hand,
 * with what was drawn, with the GUI scale, with the panel origin and with the scissor - four ways to
 * be wrong and no way to notice, which is why clicks kept landing nowhere. A vanilla button is
 * registered with the screen, so Minecraft itself decides what was clicked. The only thing left for
 * this mod to get right is where to put it.
 *
 * <p>Every control here is a button. Sliders and toggles are expressed as buttons that step a real
 * value and redraw their label with the new value, because a button is the one control whose click
 * handling is the game's, not ours.
 */
public final class SurfaceBuilder {

    /** One row of controls, already positioned. */
    public static final class Layout {
        public final int x;
        public final int y;
        public int cursorY;
        public final int width;
        public final int columnWidth;
        public final int bottom;
        public int column;

        public Layout(int x, int y, int width, int columnWidth, int bottom) {
            this.x = x;
            this.y = y;
            this.cursorY = y;
            this.width = width;
            this.columnWidth = columnWidth;
            this.bottom = bottom;
        }

        /** Moves to the next row, wrapping to a second column when this one is full. */
        public void next(int height) {
            cursorY += height;
            if (cursorY + height > bottom && column == 0) {
                column = 1;
                cursorY = y;
            }
        }

        public int columnX() {
            return column == 0 ? x : x + columnWidth + 16;
        }
    }

    private SurfaceBuilder() {}

    // ------------------------------------------------------------------ primitives

    private static Button button(int x, int y, int w, int h, String label, Button.OnPress onPress) {
        return Button.builder(Component.literal(label), onPress)
                .bounds(x, y, w, h)
                .build();
    }

    /**
     * A setting that cycles between two values. The label always shows the current value, so the
     * button cannot lie about the state the AI is actually using.
     */
    private static Button toggle(Layout layout, String name, int h, BooleanSupplier get, Consumer<Boolean> set) {
        Button b = button(layout.columnX(), layout.cursorY, layout.columnWidth, h,
                name + ": " + (get.getAsBoolean() ? "ON" : "OFF"), x -> {
                    // Read the real current value, not a captured one: flipping a captured boolean
                    // meant the second click toggled back from a stale state.
                    boolean next = !get.getAsBoolean();
                    set.accept(next);
                    ConfigManager.save();
                    x.setMessage(Component.literal(name + ": " + (next ? "ON" : "OFF")));
                });
        layout.next(h + 2);
        return b;
    }

    /**
     * A numeric setting. One click steps the value by one increment and the label shows the new
     * value immediately, so the number on screen is always the number in the config.
     */
    private static Button stepper(Layout layout, String name, int h, double min, double max, double step,
                                  java.util.function.DoubleSupplier get, String suffix,
                                  java.util.function.DoubleConsumer set) {
        String shown = format(get.getAsDouble(), step, suffix);
        Button b = button(layout.columnX(), layout.cursorY, layout.columnWidth, h, name + ": " + shown,
                x -> {
                    // getAsDouble(), not a snapshot taken at build time. The snapshot is what made
                    // "sliders" click once and then stop moving: every click recomputed from the
                    // same frozen value and wrote the same number back.
                    double next = get.getAsDouble() + step;
                    if (next > max + 1e-9) next = min;
                    set.accept(next);
                    ConfigManager.save();
                    x.setMessage(Component.literal(name + ": " + format(next, step, suffix)));
                });
        layout.next(h + 2);
        return b;
    }

    private static String format(double v, double step, String suffix) {
        return step >= 1 ? String.valueOf(Math.round(v)) + suffix : String.format("%.2f%s", v, suffix);
    }

    /** A vertical list of buttons that acts as a tab strip. */
    private static Button tab(Layout layout, String label, int index, int current, int h, Runnable onPick) {
        Button b = button(layout.columnX(), layout.cursorY, layout.columnWidth, h, label, x -> onPick.run());
        b.active = index != current; // the selected tab is not clickable, and looks it
        layout.next(h + 2);
        return b;
    }

    // ------------------------------------------------------------------ dashboard

    public static List<Button> dashboard(PvpAiScreen screen, PvpConfig cfg) {
        PvpAiClient ai = PvpAiClient.get();
        List<Button> out = new ArrayList<>();

        int left = 16;
        int top = 40;
        int w = 120;
        int h = 20;
        int gap = 4;

        // Status is text, not a control. It is drawn by the screen, from live state.
        int y = top;

        Button start = button(left, y, w, h, "Start", b -> {
            if (ai != null) ai.start();
            screen.rebuildNow();
        });
        start.active = ai == null || !ai.isArmed();
        out.add(start);
        y += h + gap;

        Button stop = button(left, y, w, h, "Stop", b -> {
            if (ai != null) ai.stop("Stopped from the dashboard");
            screen.rebuildNow();
        });
        stop.active = ai != null && ai.isArmed();
        out.add(stop);
        y += h + gap;

        // Always available: it must never be disabled, including when the AI is idle.
        out.add(button(left, y, w, h, "EMERGENCY STOP", b -> {
            if (ai != null) ai.emergencyStop("Emergency stop button");
            screen.rebuildNow();
        }));
        y += h + gap;

        out.add(button(left, y, w, h, "Settings", b -> screen.showSettings()));
        y += h + gap;

        out.add(button(left, y, w, h, "Close", b -> screen.closeScreen()));
        y += h + gap;

        // Automatic Mode: the default. One Start press and the AI decides which behaviours it can
        // use from the inventory, adapting while the fight goes on. This button flips the saved
        // preference; the per-session choices stay separate (see AutoPlan) and never overwrite it.
        out.add(button(left, y, w, h, "Auto mode: " + (cfg.auto.enabled ? "ON" : "OFF"), b -> {
            cfg.auto.enabled = !cfg.auto.enabled;
            ConfigManager.save();
            screen.rebuildNow();
        }));
        y += h + gap + 8;

        // The rest of the panel: live state, in a scrolling-free fixed block.
        int rightX = left + w + 16;
        int rightW = Math.max(180, screen.width - rightX - 16);

        out.add(button(rightX, top, rightW, h, "Travel to: nearest target", b -> {
            if (ai != null) ai.requestApproach();
            screen.rebuildNow();
        }));
        out.add(button(rightX, top + h + gap, rightW, h, "Scan inventory", b -> {
            if (ai != null) ai.requestScan();
            screen.rebuildNow();
        }));
        out.add(button(rightX, top + (h + gap) * 2, rightW, h, "Heal now", b -> {
            if (ai != null) ai.requestHeal();
            screen.rebuildNow();
        }));
        out.add(button(rightX, top + (h + gap) * 3, rightW, h, "Place block under target", b -> {
            if (ai != null) ai.requestPlacement();
            screen.rebuildNow();
        }));
        out.add(button(rightX, top + (h + gap) * 4, rightW, h, "Toggle HUD overlay", b -> {
            if (ai != null) ai.toggleOverlay();
            screen.rebuildNow();
        }));
        out.add(button(rightX, top + (h + gap) * 5, rightW, h, "Reset session", b -> {
            if (ai != null) ai.resetSession();
            screen.rebuildNow();
        }));
        return out;
    }

    // ------------------------------------------------------------------ settings

    public static List<Button> settings(PvpAiScreen screen, PvpConfig cfg) {
        List<Button> out = new ArrayList<>();
        int left = 16;
        int top = 40;
        int tabW = 96;

        // The tab strip has to end above the Back / Save & close row, which sits at
        // screen.height - 30. A fixed 20px step put the tenth tab underneath those buttons, so the
        // bottom tabs could not be clicked and the row below looked like it did nothing. The step
        // is now derived from the space actually available.
        int backY = Math.max(top + 40, screen.height - 30);
        int tabStep = Math.max(12, Math.min(20, (backY - top - 6) / PvpAiScreen.SETTING_TABS.length));
        int tabH = tabStep - 2;

        for (int i = 0; i < PvpAiScreen.SETTING_TABS.length; i++) {
            final int index = i;
            Button b = button(left, top + i * tabStep, tabW, tabH,
                    PvpAiScreen.SETTING_TABS[i], x -> screen.selectSettingsTab(index));
            b.active = index != screen.settingsTab();
            out.add(b);
        }

        int x = left + tabW + 16;
        int columnW = Math.max(120, (screen.width - x - 32) / 2);
        Layout layout = new Layout(x, top, columnW * 2 + 16, columnW, screen.height - 56);
        layout.cursorY = top;

        switch (screen.settingsTab()) {
            case 0 -> {
                out.add(toggle(layout, "Automatic mode", 18, () -> cfg.auto.enabled,
                        v -> cfg.auto.enabled = v));
                out.add(stepper(layout, "Reaction delay", 18, 0, 400, 10, () -> cfg.general.reactionDelayMs, " ms",
                        v -> cfg.general.reactionDelayMs = (int) v));
                out.add(stepper(layout, "Prediction horizon", 18, 0, 15, 1, () -> cfg.general.predictionHorizonTicks,
                        " ticks", v -> cfg.general.predictionHorizonTicks = (int) v));
                out.add(toggle(layout, "Master switch", 18, () -> cfg.general.masterEnabled,
                        v -> cfg.general.masterEnabled = v));
                out.add(toggle(layout, "Show HUD overlay", 18, () -> cfg.general.showHud,
                        v -> cfg.general.showHud = v));
            }
            case 1 -> {
                out.add(stepper(layout, "Aggression", 18, 0, 1, 0.05, () -> cfg.combat.aggression, "",
                        v -> cfg.combat.aggression = v));
                out.add(stepper(layout, "Risk tolerance", 18, 0, 1, 0.05, () -> cfg.combat.riskTolerance, "",
                        v -> cfg.combat.riskTolerance = v));
                out.add(stepper(layout, "Retreat below", 18, 2, 20, 1, () -> cfg.combat.retreatHealth, " hp",
                        v -> cfg.combat.retreatHealth = v));
                out.add(stepper(layout, "Attack reach", 18, 2, 3.2, 0.05, () -> cfg.combat.attackReach, " blocks",
                        v -> cfg.combat.attackReach = v));
                out.add(toggle(layout, "Critical hits", 18, () -> cfg.combat.criticalHits,
                        v -> cfg.combat.criticalHits = v));
                out.add(toggle(layout, "Sprint reset", 18, () -> cfg.combat.sprintReset,
                        v -> cfg.combat.sprintReset = v));
                out.add(toggle(layout, "Shield use", 18, () -> cfg.combat.shieldUse,
                        v -> cfg.combat.shieldUse = v));
            }
            case 2 -> {
                out.add(stepper(layout, "Strafe switch", 18, 4, 60, 1, () -> cfg.movement.strafeSwitchTicks, " ticks",
                        v -> cfg.movement.strafeSwitchTicks = (int) v));
                out.add(toggle(layout, "Sprint", 18, () -> cfg.movement.sprint, v -> cfg.movement.sprint = v));
                out.add(toggle(layout, "Strafe", 18, () -> cfg.movement.strafing, v -> cfg.movement.strafing = v));
                out.add(toggle(layout, "Jump obstacles", 18, () -> cfg.movement.jumpForObstacles,
                        v -> cfg.movement.jumpForObstacles = v));
                out.add(toggle(layout, "Avoid hazards", 18, () -> cfg.movement.avoidHazards,
                        v -> cfg.movement.avoidHazards = v));
            }
            case 3 -> {
                out.add(stepper(layout, "Block budget", 18, 0, 128, 1, () -> cfg.placement.blockBudget, " blocks",
                        v -> cfg.placement.blockBudget = (int) v));
                out.add(toggle(layout, "Allow blocks", 18, () -> cfg.placement.allowBlocks,
                        v -> cfg.placement.allowBlocks = v));
                out.add(toggle(layout, "Allow cobwebs", 18, () -> cfg.placement.allowCobweb,
                        v -> cfg.placement.allowCobweb = v));
                out.add(toggle(layout, "Allow water", 18, () -> cfg.placement.allowWater,
                        v -> cfg.placement.allowWater = v));
            }
            case 4 -> {
                out.add(stepper(layout, "Heal at", 18, 2, 20, 1, () -> cfg.healing.healAtHealth, " hp",
                        v -> cfg.healing.healAtHealth = v));
                out.add(stepper(layout, "Emergency heal", 18, 1, 12, 1, () -> cfg.healing.emergencyHealth, " hp",
                        v -> cfg.healing.emergencyHealth = v));
                out.add(toggle(layout, "Automatic healing", 18, () -> cfg.healing.enabled,
                        v -> cfg.healing.enabled = v));
                out.add(toggle(layout, "Auto-equip armour", 18, () -> cfg.inventory.autoEquipArmour,
                        v -> cfg.inventory.autoEquipArmour = v));
            }
            case 5 -> {
                out.add(toggle(layout, "Loot ground items", 18, () -> cfg.looting.enabled,
                        v -> cfg.looting.enabled = v));
                out.add(stepper(layout, "Pickup radius", 18, 1, 12, 0.5, () -> cfg.looting.maxPickupDistance, " blocks",
                        v -> cfg.looting.maxPickupDistance = v));
                out.add(toggle(layout, "Allow item drops", 18, () -> cfg.inventory.allowDrops,
                        v -> cfg.inventory.allowDrops = v));
            }
            case 6 -> {
                boolean anyKit = false;
                for (PvpConfig.KitProfile profile : KitRegistry.all()) {
                    anyKit = true;
                    String label = (cfg.kit.active.equals(profile.id) ? "* " : "") + profile.name;
                    Button b = button(layout.columnX(), layout.cursorY, layout.columnWidth, 18, label, x2 -> {
                        cfg.kit.active = profile.id;
                        ConfigManager.save();
                        screen.rebuildNow();
                    });
                    b.active = !cfg.kit.active.equals(profile.id);
                    out.add(b);
                    layout.next(20);
                }
                if (!anyKit) {
                    // Disabled and labelled: a button that does nothing is a lie about the panel.
                    Button none = button(layout.columnX(), layout.cursorY, layout.columnWidth, 18,
                            "No kits defined - add one to config/pvpai.json", x2 -> { });
                    none.active = false;
                    out.add(none);
                }
            }
            case 7 -> {
                out.add(toggle(layout, "Stop on death", 18, () -> cfg.safety.stopOnDeath,
                        v -> cfg.safety.stopOnDeath = v));
                out.add(toggle(layout, "Stop on disconnect", 18, () -> cfg.safety.stopOnDisconnect,
                        v -> cfg.safety.stopOnDisconnect = v));
                out.add(toggle(layout, "Stop when a screen opens", 18, () -> cfg.safety.stopOnScreenOpen,
                        v -> cfg.safety.stopOnScreenOpen = v));
                out.add(toggle(layout, "Visible active indicator", 18, () -> cfg.safety.visibleIndicator,
                        v -> cfg.safety.visibleIndicator = v));
            }
            case 8 -> {
                out.add(toggle(layout, "Enable learning", 18, () -> cfg.learning.enabled,
                        v -> cfg.learning.enabled = v));
                out.add(toggle(layout, "I consent to recording", 18, () -> cfg.learning.recordingConsent,
                        v -> cfg.learning.recordingConsent = v));
                out.add(toggle(layout, "Record while running", 18, () -> cfg.learning.recordDemonstrations,
                        v -> cfg.learning.recordDemonstrations = v));
            }
            default -> {
                out.add(toggle(layout, "Server allows automation", 18, () -> cfg.server.automationAllowed,
                        v -> cfg.server.automationAllowed = v));
                out.add(toggle(layout, "Server allows block placement", 18, () -> cfg.server.blockPlacementAllowed,
                        v -> cfg.server.blockPlacementAllowed = v));
                out.add(toggle(layout, "Server allows inventory access", 18,
                        () -> cfg.server.inventoryAllowedInCombat, v -> cfg.server.inventoryAllowedInCombat = v));
            }
        }

        // Always reachable, on every tab, in the same row the tab strip was sized to clear.
        out.add(button(left, backY, tabW, 20, "Back", b -> screen.showDashboard()));
        out.add(button(left + tabW + 8, backY, tabW, 20, "Save & close",
                b -> { ConfigManager.save(); screen.closeScreen(); }));
        return out;
    }
}
