package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.client.widgets.Control;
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
        int x = panelX;
        int y = panelY + 46;
        int w = Math.max(300, panelW - 260);
        int col = 0;

        switch (tab) {
            case 0 -> {
                slider(kit, x, y, w, "Reaction delay", 0, 400, 10, cfg.general.reactionDelayMs, " ms",
                        v -> cfg.general.reactionDelayMs = (int) v); y += 18;
                slider(kit, x, y, w, "Prediction horizon", 0, 15, 1, cfg.general.predictionHorizonTicks, " ticks",
                        v -> cfg.general.predictionHorizonTicks = (int) v); y += 18;
                slider(kit, x, y, w, "Log lines", 20, 500, 10, cfg.logging.maxLines, "",
                        v -> cfg.logging.maxLines = (int) v); y += 20;
                y = toggle(kit, x, y, w, "Master switch", () -> cfg.general.masterEnabled,
                        v -> cfg.general.masterEnabled = v);
                y = toggle(kit, x, y, w, "Show HUD overlay", () -> cfg.general.showHud,
                        v -> cfg.general.showHud = v);
                y = toggle(kit, x, y, w, "Mirror log to game log", () -> cfg.logging.verbose,
                        v -> cfg.logging.verbose = v);
            }
            case 1 -> {
                slider(kit, x, y, w, "Aggression", 0, 1, 0.05, cfg.combat.aggression, "",
                        v -> cfg.combat.aggression = v); y += 18;
                slider(kit, x, y, w, "Risk tolerance", 0, 1, 0.05, cfg.combat.riskTolerance, "",
                        v -> cfg.combat.riskTolerance = v); y += 18;
                slider(kit, x, y, w, "Retreat below", 2, 20, 1, cfg.combat.retreatHealth, " hp",
                        v -> cfg.combat.retreatHealth = v); y += 18;
                slider(kit, x, y, w, "Attack reach", 2.0, 3.2, 0.05, cfg.combat.attackReach, " blocks",
                        v -> cfg.combat.attackReach = v); y += 18;
                slider(kit, x, y, w, "Turn speed", 60, 720, 10, cfg.combat.maxTurnDegreesPerSecond, " deg/s",
                        v -> cfg.combat.maxTurnDegreesPerSecond = v); y += 18;
                slider(kit, x, y, w, "Aim error", 0, 10, 0.5, cfg.combat.aimErrorDegrees, " deg",
                        v -> cfg.combat.aimErrorDegrees = v); y += 20;
                y = toggle(kit, x, y, w, "Critical hits", () -> cfg.combat.criticalHits, v -> cfg.combat.criticalHits = v);
                y = toggle(kit, x, y, w, "Sprint reset", () -> cfg.combat.sprintReset, v -> cfg.combat.sprintReset = v);
                y = toggle(kit, x, y, w, "Shield use", () -> cfg.combat.shieldUse, v -> cfg.combat.shieldUse = v);
                y = toggle(kit, x, y, w, "Axe against shields", () -> cfg.combat.shieldBreakWithAxe,
                        v -> cfg.combat.shieldBreakWithAxe = v);
                y = toggle(kit, x, y, w, "Ranged attacks", () -> cfg.combat.rangedEnabled,
                        v -> cfg.combat.rangedEnabled = v);
            }
            case 2 -> {
                slider(kit, x, y, w, "Strafe switch", 4, 60, 1, cfg.movement.strafeSwitchTicks, " ticks",
                        v -> cfg.movement.strafeSwitchTicks = (int) v); y += 18;
                slider(kit, x, y, w, "Stuck timeout", 5, 80, 1, cfg.movement.stuckTicks, " ticks",
                        v -> cfg.movement.stuckTicks = (int) v); y += 18;
                slider(kit, x, y, w, "Path budget", 100, 3000, 50, cfg.movement.pathMaxNodes, " nodes",
                        v -> cfg.movement.pathMaxNodes = (int) v); y += 20;
                y = toggle(kit, x, y, w, "Sprint", () -> cfg.movement.sprint, v -> cfg.movement.sprint = v);
                y = toggle(kit, x, y, w, "Strafe", () -> cfg.movement.strafing, v -> cfg.movement.strafing = v);
                y = toggle(kit, x, y, w, "Jump obstacles", () -> cfg.movement.jumpForObstacles,
                        v -> cfg.movement.jumpForObstacles = v);
                y = toggle(kit, x, y, w, "Avoid hazards", () -> cfg.movement.avoidHazards,
                        v -> cfg.movement.avoidHazards = v);
                y = toggle(kit, x, y, w, "Avoid edges", () -> cfg.movement.avoidEdges, v -> cfg.movement.avoidEdges = v);
                y = toggle(kit, x, y, w, "Water fall save", () -> cfg.movement.fallSaveWater,
                        v -> cfg.movement.fallSaveWater = v);
            }
            case 3 -> {
                slider(kit, x, y, w, "Block budget", 0, 128, 1, cfg.placement.blockBudget, " blocks",
                        v -> cfg.placement.blockBudget = (int) v); y += 20;
                y = toggle(kit, x, y, w, "Allow blocks", () -> cfg.placement.allowBlocks, v -> cfg.placement.allowBlocks = v);
                y = toggle(kit, x, y, w, "Allow cobwebs", () -> cfg.placement.allowCobweb, v -> cfg.placement.allowCobweb = v);
                y = toggle(kit, x, y, w, "Allow water", () -> cfg.placement.allowWater, v -> cfg.placement.allowWater = v);
                y = toggle(kit, x, y, w, "Allow lava (experimental)", () -> cfg.placement.allowLava,
                        v -> cfg.placement.allowLava = v);
                y = toggle(kit, x, y, w, "Allow trapdoors (experimental)", () -> cfg.placement.allowTrapdoor,
                        v -> cfg.placement.allowTrapdoor = v);
                y = toggle(kit, x, y, w, "Self-web to heal (experimental)", () -> cfg.placement.cobwebSelfHeal,
                        v -> cfg.placement.cobwebSelfHeal = v);
                y = toggle(kit, x, y, w, "Avoid self-trapping", () -> cfg.placement.avoidSelfTrap,
                        v -> cfg.placement.avoidSelfTrap = v);
                notes.add(new Note(x, y + 6,
                        "Lava, trapdoors and self-webbing are off by default and marked experimental.",
                        Theme.WARN));
            }
            case 4 -> {
                slider(kit, x, y, w, "Heal at", 2, 20, 1, cfg.healing.healAtHealth, " hp",
                        v -> cfg.healing.healAtHealth = v); y += 18;
                slider(kit, x, y, w, "Emergency heal", 1, 12, 1, cfg.healing.emergencyHealth, " hp",
                        v -> cfg.healing.emergencyHealth = v); y += 18;
                slider(kit, x, y, w, "Safe heal distance", 2, 16, 0.5, cfg.healing.safeHealDistance, " blocks",
                        v -> cfg.healing.safeHealDistance = v); y += 18;
                slider(kit, x, y, w, "Food threshold", 0, 20, 1, cfg.healing.foodHungerThreshold, "",
                        v -> cfg.healing.foodHungerThreshold = (int) v); y += 20;
                y = toggle(kit, x, y, w, "Automatic healing", () -> cfg.healing.enabled, v -> cfg.healing.enabled = v);
                y = toggle(kit, x, y, w, "Cover before potions", () -> cfg.healing.requireCoverForLongHeal,
                        v -> cfg.healing.requireCoverForLongHeal = v);
                y = toggle(kit, x, y, w, "Auto-equip armour", () -> cfg.inventory.autoEquipArmour,
                        v -> cfg.inventory.autoEquipArmour = v);
            }
            case 5 -> {
                slider(kit, x, y, w, "Stop looting below", 2, 20, 1, cfg.looting.minHealthToLoot, " hp",
                        v -> cfg.looting.minHealthToLoot = v); y += 18;
                slider(kit, x, y, w, "Pickup radius", 1, 12, 0.5, cfg.looting.maxPickupDistance, " blocks",
                        v -> cfg.looting.maxPickupDistance = v); y += 20;
                y = toggle(kit, x, y, w, "Loot ground items", () -> cfg.looting.enabled, v -> cfg.looting.enabled = v);
                y = toggle(kit, x, y, w, "Stop when damaged", () -> cfg.looting.interruptOnDamage,
                        v -> cfg.looting.interruptOnDamage = v);
                y = toggle(kit, x, y, w, "Allow item drops", () -> cfg.inventory.allowDrops, v -> cfg.inventory.allowDrops = v);
                y = toggle(kit, x, y, w, "Inventory use during combat", () -> cfg.inventory.interactDuringCombat,
                        v -> cfg.inventory.interactDuringCombat = v);
            }
            case 6 -> {
                for (PvpConfig.KitProfile profile : KitRegistry.all()) {
                    Control c = Control.button(x, y, w, 15,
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
                    y += 17;
                }
                notes.add(new Note(x, y + 4, "Support: verified / experimental / unsupported. Only verified kits rely", Theme.TEXT_FAINT));
                notes.add(new Note(x, y + 15, "on mechanics this build was written against.", Theme.TEXT_FAINT));
            }
            case 7 -> {
                y = toggle(kit, x, y, w, "I acknowledge my server's rules", () -> cfg.safety.rulesAcknowledged,
                        v -> cfg.safety.rulesAcknowledged = v);
                y = toggle(kit, x, y, w, "Stop on death", () -> cfg.safety.stopOnDeath, v -> cfg.safety.stopOnDeath = v);
                y = toggle(kit, x, y, w, "Stop on disconnect", () -> cfg.safety.stopOnDisconnect,
                        v -> cfg.safety.stopOnDisconnect = v);
                y = toggle(kit, x, y, w, "Stop on dimension change", () -> cfg.safety.stopOnDimensionChange,
                        v -> cfg.safety.stopOnDimensionChange = v);
                y = toggle(kit, x, y, w, "Stop when a screen opens", () -> cfg.safety.stopOnScreenOpen,
                        v -> cfg.safety.stopOnScreenOpen = v);
                y = toggle(kit, x, y, w, "Visible active indicator", () -> cfg.safety.visibleIndicator,
                        v -> cfg.safety.visibleIndicator = v);
                notes.add(new Note(x, y + 6, "The AI will not start until the rules acknowledgement is ticked.", Theme.WARN));
            }
            case 8 -> {
                slider(kit, x, y, w, "Imitation blend", 0, 1, 0.05, cfg.learning.imitationBlend, "",
                        v -> cfg.learning.imitationBlend = v); y += 20;
                y = toggle(kit, x, y, w, "Enable learning features", () -> cfg.learning.enabled, v -> cfg.learning.enabled = v);
                y = toggle(kit, x, y, w, "I consent to recording", () -> cfg.learning.recordingConsent,
                        v -> cfg.learning.recordingConsent = v);
                y = toggle(kit, x, y, w, "Record while running", () -> cfg.learning.recordDemonstrations,
                        v -> cfg.learning.recordDemonstrations = v);
                y = toggle(kit, x, y, w, "Fall back to rules", () -> cfg.learning.fallbackToRules,
                        v -> cfg.learning.fallbackToRules = v);
                kit.add(Control.button(x, y + 4, w, 16, "Delete recordings", Control.Style.DANGER, c -> {
                    PvpAiClient ai = PvpAiClient.get();
                    if (ai != null) ai.recorder().deleteAll();
                }));
                y += 22;
                kit.add(Control.button(x, y + 4, w, 16, "Reload config from disk", Control.Style.NEUTRAL, c -> {
                    PvpAiClient ai = PvpAiClient.get();
                    if (ai != null) ai.reloadConfig();
                    ScreenRegistry.refresh();
                }));
            }
            default -> {
                y = toggle(kit, x, y, w, "Server allows automation", () -> cfg.server.automationAllowed,
                        v -> cfg.server.automationAllowed = v);
                y = toggle(kit, x, y, w, "Server allows block placement", () -> cfg.server.blockPlacementAllowed,
                        v -> cfg.server.blockPlacementAllowed = v);
                y = toggle(kit, x, y, w, "Server allows explosives", () -> cfg.server.explosivesAllowed,
                        v -> cfg.server.explosivesAllowed = v);
                y = toggle(kit, x, y, w, "Server allows inventory access", () -> cfg.server.inventoryAllowedInCombat,
                        v -> cfg.server.inventoryAllowedInCombat = v);
                notes.add(new Note(x, y + 6, "These are your declarations about the server, not automatic detection.", Theme.TEXT_FAINT));
                notes.add(new Note(x, y + 17, "If in doubt, leave automation disallowed: the AI will refuse to start.", Theme.WARN));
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

    private static void slider(WidgetKit kit, int x, int y, int w, String label, double min, double max,
                               double step, double value, String suffix, java.util.function.DoubleConsumer setter) {
        kit.add(Control.slider(x, y, w, label, min, max, step, value, suffix, v -> {
            setter.accept(v);
            ConfigManager.save();
        }));
    }

    private static int toggle(WidgetKit kit, int x, int y, int w, String label,
                              java.util.function.BooleanSupplier state, java.util.function.Consumer<Boolean> setter) {
        kit.add(Control.toggle(x, y, w, label, state, v -> {
            setter.accept(v);
            ConfigManager.save();
        }));
        return y + 18;
    }
}
