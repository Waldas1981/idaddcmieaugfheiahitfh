package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.ui.Control;
import dev.arena.pvpai.client.widgets.Draw;
import dev.arena.pvpai.client.widgets.Theme;
import dev.arena.pvpai.client.widgets.WidgetKit;
import dev.arena.pvpai.config.KitRegistry;
import dev.arena.pvpai.config.PvpConfig;

/**
 * Settings surface. Every control writes straight into the live config and saves immediately, so
 * the AI's behaviour and this panel can never disagree about what is enabled.
 */
public final class SettingsSurface {

    private static final String[] TABS = {"General", "Combat", "Movement", "Placement", "Healing",
            "Loot", "Kit", "Safety", "Learning", "Server"};
    private static int tab;

    /** A line of helper text queued during layout and painted with the panel. */
    private record Note(int x, int y, String text, int color) {}

    private SettingsSurface() {}

    /**
     * Populates the panel. Called by {@link PvpAiScreen} on every layout; every control writes into
     * the live config and saves on change, so the panel and the engine cannot disagree.
     */
    static void build(WidgetKit kit, int screenWidth, int screenHeight) {
        int panelX = 24;
        int panelY = 46;
        int panelW = Math.max(380, screenWidth - 48);
        int panelH = Math.max(210, screenHeight - 96);

        kit.bounds(panelX, panelY, panelW, panelH)
                .title("PVP AI SETTINGS", "every change saves immediately to config/pvpai.json");

        int tx = panelX;
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            int tw = Draw.width(TABS[i]) + 12;
            kit.add(Control.button(tx, panelY + 22, tw, 14, TABS[i], Control.Style.GHOST,
                            c -> { tab = index; ScreenRegistry.refresh(); })
                    .active(i == tab));
            tx += tw + 3;
        }

        PvpConfig cfg = ConfigManager.get();
        java.util.List<Note> notes = new java.util.ArrayList<>();
        // A single column pushed the last rows past the bottom of the panel on a small window or a
        // high GUI scale, where they were drawn clipped and could not be clicked. Two columns halve
        // the height, and the cursor wraps automatically when a column fills up.
        beginLayout(panelX, panelY + 46, panelW, panelY + panelH - 34);

        switch (tab) {
            case 0 -> {
                slider(kit, "Reaction delay", 0, 400, 10, cfg.general.reactionDelayMs, " ms",
                        v -> cfg.general.reactionDelayMs = (int) v);
                slider(kit, "Prediction horizon", 0, 15, 1, cfg.general.predictionHorizonTicks, " ticks",
                        v -> cfg.general.predictionHorizonTicks = (int) v);
                slider(kit, "Log lines", 20, 500, 10, cfg.logging.maxLines, "",
                        v -> cfg.logging.maxLines = (int) v);
                toggle(kit, "Master switch", () -> cfg.general.masterEnabled,
                        v -> cfg.general.masterEnabled = v);
                toggle(kit, "Show HUD overlay", () -> cfg.general.showHud,
                        v -> cfg.general.showHud = v);
                toggle(kit, "Mirror log to game log", () -> cfg.logging.verbose,
                        v -> cfg.logging.verbose = v);
            }
            case 1 -> {
                slider(kit, "Aggression", 0, 1, 0.05, cfg.combat.aggression, "",
                        v -> cfg.combat.aggression = v);
                slider(kit, "Risk tolerance", 0, 1, 0.05, cfg.combat.riskTolerance, "",
                        v -> cfg.combat.riskTolerance = v);
                slider(kit, "Retreat below", 2, 20, 1, cfg.combat.retreatHealth, " hp",
                        v -> cfg.combat.retreatHealth = v);
                slider(kit, "Attack reach", 2.0, 3.2, 0.05, cfg.combat.attackReach, " blocks",
                        v -> cfg.combat.attackReach = v);
                slider(kit, "Turn speed", 60, 720, 10, cfg.combat.maxTurnDegreesPerSecond, " deg/s",
                        v -> cfg.combat.maxTurnDegreesPerSecond = v);
                slider(kit, "Aim error", 0, 10, 0.5, cfg.combat.aimErrorDegrees, " deg",
                        v -> cfg.combat.aimErrorDegrees = v);
                toggle(kit, "Critical hits", () -> cfg.combat.criticalHits, v -> cfg.combat.criticalHits = v);
                toggle(kit, "Sprint reset", () -> cfg.combat.sprintReset, v -> cfg.combat.sprintReset = v);
                toggle(kit, "Shield use", () -> cfg.combat.shieldUse, v -> cfg.combat.shieldUse = v);
                toggle(kit, "Axe against shields", () -> cfg.combat.shieldBreakWithAxe,
                        v -> cfg.combat.shieldBreakWithAxe = v);
                toggle(kit, "Ranged attacks", () -> cfg.combat.rangedEnabled,
                        v -> cfg.combat.rangedEnabled = v);
            }
            case 2 -> {
                slider(kit, "Strafe switch", 4, 60, 1, cfg.movement.strafeSwitchTicks, " ticks",
                        v -> cfg.movement.strafeSwitchTicks = (int) v);
                slider(kit, "Stuck timeout", 5, 80, 1, cfg.movement.stuckTicks, " ticks",
                        v -> cfg.movement.stuckTicks = (int) v);
                slider(kit, "Path budget", 100, 3000, 50, cfg.movement.pathMaxNodes, " nodes",
                        v -> cfg.movement.pathMaxNodes = (int) v);
                toggle(kit, "Sprint", () -> cfg.movement.sprint, v -> cfg.movement.sprint = v);
                toggle(kit, "Strafe", () -> cfg.movement.strafing, v -> cfg.movement.strafing = v);
                toggle(kit, "Jump obstacles", () -> cfg.movement.jumpForObstacles,
                        v -> cfg.movement.jumpForObstacles = v);
                toggle(kit, "Avoid hazards", () -> cfg.movement.avoidHazards,
                        v -> cfg.movement.avoidHazards = v);
                toggle(kit, "Avoid edges", () -> cfg.movement.avoidEdges, v -> cfg.movement.avoidEdges = v);
                toggle(kit, "Water fall save", () -> cfg.movement.fallSaveWater,
                        v -> cfg.movement.fallSaveWater = v);
            }
            case 3 -> {
                slider(kit, "Block budget", 0, 128, 1, cfg.placement.blockBudget, " blocks",
                        v -> cfg.placement.blockBudget = (int) v);
                toggle(kit, "Allow blocks", () -> cfg.placement.allowBlocks, v -> cfg.placement.allowBlocks = v);
                toggle(kit, "Allow cobwebs", () -> cfg.placement.allowCobweb, v -> cfg.placement.allowCobweb = v);
                toggle(kit, "Allow water", () -> cfg.placement.allowWater, v -> cfg.placement.allowWater = v);
                toggle(kit, "Allow lava (experimental)", () -> cfg.placement.allowLava,
                        v -> cfg.placement.allowLava = v);
                toggle(kit, "Allow trapdoors (experimental)", () -> cfg.placement.allowTrapdoor,
                        v -> cfg.placement.allowTrapdoor = v);
                toggle(kit, "Self-web to heal (experimental)", () -> cfg.placement.cobwebSelfHeal,
                        v -> cfg.placement.cobwebSelfHeal = v);
                toggle(kit, "Avoid self-trapping", () -> cfg.placement.avoidSelfTrap,
                        v -> cfg.placement.avoidSelfTrap = v);
                notes.add(new Note(cursorX, cursorY + 6,
                        "Lava, trapdoors and self-webbing are off by default and marked experimental.",
                        Theme.WARN));
            }
            case 4 -> {
                slider(kit, "Heal at", 2, 20, 1, cfg.healing.healAtHealth, " hp",
                        v -> cfg.healing.healAtHealth = v);
                slider(kit, "Emergency heal", 1, 12, 1, cfg.healing.emergencyHealth, " hp",
                        v -> cfg.healing.emergencyHealth = v);
                slider(kit, "Safe heal distance", 2, 16, 0.5, cfg.healing.safeHealDistance, " blocks",
                        v -> cfg.healing.safeHealDistance = v);
                slider(kit, "Food threshold", 0, 20, 1, cfg.healing.foodHungerThreshold, "",
                        v -> cfg.healing.foodHungerThreshold = (int) v);
                toggle(kit, "Automatic healing", () -> cfg.healing.enabled, v -> cfg.healing.enabled = v);
                toggle(kit, "Cover before potions", () -> cfg.healing.requireCoverForLongHeal,
                        v -> cfg.healing.requireCoverForLongHeal = v);
                toggle(kit, "Auto-equip armour", () -> cfg.inventory.autoEquipArmour,
                        v -> cfg.inventory.autoEquipArmour = v);
            }
            case 5 -> {
                slider(kit, "Stop looting below", 2, 20, 1, cfg.looting.minHealthToLoot, " hp",
                        v -> cfg.looting.minHealthToLoot = v);
                slider(kit, "Pickup radius", 1, 12, 0.5, cfg.looting.maxPickupDistance, " blocks",
                        v -> cfg.looting.maxPickupDistance = v);
                toggle(kit, "Loot ground items", () -> cfg.looting.enabled, v -> cfg.looting.enabled = v);
                toggle(kit, "Stop when damaged", () -> cfg.looting.interruptOnDamage,
                        v -> cfg.looting.interruptOnDamage = v);
                toggle(kit, "Allow item drops", () -> cfg.inventory.allowDrops, v -> cfg.inventory.allowDrops = v);
                toggle(kit, "Inventory use during combat", () -> cfg.inventory.interactDuringCombat,
                        v -> cfg.inventory.interactDuringCombat = v);
            }
            case 6 -> {
                for (PvpConfig.KitProfile profile : KitRegistry.all()) {
                    Control c = Control.button(cursorX, cursorY, cursorW, 15,
                            (cfg.kit.active.equals(profile.id) ? "* " : "") + profile.name,
                            profile.support == PvpConfig.Support.VERIFIED ? Control.Style.NEUTRAL
                                    : profile.support == PvpConfig.Support.EXPERIMENTAL ? Control.Style.GHOST
                                    : Control.Style.DANGER,
                            self -> {
                                cfg.kit.active = profile.id;
                                ConfigManager.save();
                                ScreenRegistry.refresh();
                            }).hint(profile.notes);
                    kit.add(c);
                    place(17);
                }
                notes.add(new Note(cursorX, cursorY + 4, "Support: verified / experimental / unsupported. Only verified kits rely", Theme.TEXT_FAINT));
                notes.add(new Note(cursorX, cursorY + 15, "on mechanics this build was written against.", Theme.TEXT_FAINT));
            }
            case 7 -> {
                toggle(kit, "Stop on death", () -> cfg.safety.stopOnDeath, v -> cfg.safety.stopOnDeath = v);
                toggle(kit, "Stop on disconnect", () -> cfg.safety.stopOnDisconnect,
                        v -> cfg.safety.stopOnDisconnect = v);
                toggle(kit, "Stop on dimension change", () -> cfg.safety.stopOnDimensionChange,
                        v -> cfg.safety.stopOnDimensionChange = v);
                toggle(kit, "Stop when a screen opens", () -> cfg.safety.stopOnScreenOpen,
                        v -> cfg.safety.stopOnScreenOpen = v);
                toggle(kit, "Visible active indicator", () -> cfg.safety.visibleIndicator,
                        v -> cfg.safety.visibleIndicator = v);
            }
            case 8 -> {
                slider(kit, "Imitation blend", 0, 1, 0.05, cfg.learning.imitationBlend, "",
                        v -> cfg.learning.imitationBlend = v);
                toggle(kit, "Enable learning features", () -> cfg.learning.enabled, v -> cfg.learning.enabled = v);
                toggle(kit, "I consent to recording", () -> cfg.learning.recordingConsent,
                        v -> cfg.learning.recordingConsent = v);
                toggle(kit, "Record while running", () -> cfg.learning.recordDemonstrations,
                        v -> cfg.learning.recordDemonstrations = v);
                toggle(kit, "Fall back to rules", () -> cfg.learning.fallbackToRules,
                        v -> cfg.learning.fallbackToRules = v);
                kit.add(Control.button(cursorX, cursorY, cursorW, 16, "Delete recordings", Control.Style.DANGER, c -> {
                    PvpAiClient ai = PvpAiClient.get();
                    if (ai != null) ai.recorder().deleteAll();
                }));
                place(20);
                kit.add(Control.button(cursorX, cursorY, cursorW, 16, "Reload config from disk", Control.Style.NEUTRAL, c -> {
                    PvpAiClient ai = PvpAiClient.get();
                    if (ai != null) ai.reloadConfig();
                    ScreenRegistry.refresh();
                }));
                place(20);
            }
            default -> {
                toggle(kit, "Server allows automation", () -> cfg.server.automationAllowed,
                        v -> cfg.server.automationAllowed = v);
                toggle(kit, "Server allows block placement", () -> cfg.server.blockPlacementAllowed,
                        v -> cfg.server.blockPlacementAllowed = v);
                toggle(kit, "Server allows explosives", () -> cfg.server.explosivesAllowed,
                        v -> cfg.server.explosivesAllowed = v);
                toggle(kit, "Server allows inventory access", () -> cfg.server.inventoryAllowedInCombat,
                        v -> cfg.server.inventoryAllowedInCombat = v);
                notes.add(new Note(cursorX, cursorY + 6, "These are your declarations about the server, not automatic detection.", Theme.TEXT_FAINT));
                notes.add(new Note(cursorX, cursorY + 17, "If in doubt, leave automation disallowed: the AI will refuse to start.", Theme.WARN));
            }
        }

        kit.add(Control.button(panelX + panelW - 96, panelY + panelH - 22, 90, 16, "Save & close",
                Control.Style.PRIMARY, c -> { ConfigManager.save(); ScreenRegistry.close(); }));

        kit.foreground((g, mx, my) -> {
            for (Note note : notes) {
                Draw.text(g, Draw.ellipsis(note.text(), panelW), note.x(), note.y(), note.color());
            }
            Draw.text(g, Draw.ellipsis("config: " + ConfigManager.path(), panelW),
                    panelX, panelY + panelH - 18, Theme.TEXT_FAINT);
        });
    }

    // ---------------------------------------------------------------- layout cursor
    //
    // Every control is placed through these, so a tab that is taller than the panel wraps into a
    // second column instead of running off the bottom edge and becoming unreachable.

    private static int cursorX, cursorY, cursorW, columnTop, columnBottom, column;

    private static void beginLayout(int panelX, int top, int panelW, int bottom) {
        columnTop = top;
        columnBottom = bottom;
        column = 0;
        cursorX = panelX;
        cursorY = top;
        cursorW = Math.max(150, (panelW - 16) / 2 - 12);
    }

    /** Places the next control, wrapping to the second column when this one is full. */
    private static void place(int height) {
        cursorY += height;
        if (cursorY + 16 > columnBottom && column == 0) {
            column = 1;
            cursorY = columnTop;
            cursorX += cursorW + 28;
        }
    }

    private static void slider(WidgetKit kit, String label, double min, double max,
                               double step, double value, String suffix, java.util.function.DoubleConsumer setter) {
        kit.add(Control.slider(cursorX, cursorY, cursorW, label, min, max, step, value, suffix, v -> {
            setter.accept(v);
            ConfigManager.save();
        }));
        place(18);
    }

    private static void toggle(WidgetKit kit, String label,
                               java.util.function.BooleanSupplier state, java.util.function.Consumer<Boolean> setter) {
        kit.add(Control.toggle(cursorX, cursorY, cursorW, label, state, v -> {
            setter.accept(v);
            ConfigManager.save();
        }));
        place(18);
    }
}
