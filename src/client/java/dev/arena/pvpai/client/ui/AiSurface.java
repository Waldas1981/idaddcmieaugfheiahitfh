package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.ai.Goal;
import dev.arena.pvpai.client.Compat;
import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.KeyBinds;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.ui.Control;
import dev.arena.pvpai.client.widgets.Draw;
import dev.arena.pvpai.client.widgets.Theme;
import dev.arena.pvpai.client.widgets.WidgetKit;
import dev.arena.pvpai.config.KitRegistry;
import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.log.ActivityLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;
import java.util.Map;

/**
 * The main dashboard, opened with {@code [} by default.
 *
 * <p>It is a panel attached to a vanilla screen rather than a {@code Screen} subclass, because
 * that is how 26.3 expects mods to draw UI. A useful side effect: the AI keeps thinking while the
 * panel is open, and the emergency stop is one click away at all times.
 */
public final class AiSurface {

    private static final String[] TABS = {
            "Dashboard", "Combat", "Movement", "Placement", "Healing", "Inventory",
            "Kits", "Log", "Learning", "Diagnostics", "About"
    };

    private static int tab;

    private AiSurface() {}

    /**
     * Populates the panel. Called by {@link PvpAiScreen} on every layout, so it must not keep any
     * state of its own beyond the selected tab.
     */
    static void build(WidgetKit kit, int screenWidth, int screenHeight) {
        PvpAiClient ai = PvpAiClient.get();
        int panelX = 24;
        int panelY = 46;
        int panelW = Math.max(360, screenWidth - 48);
        int panelH = Math.max(200, screenHeight - 96);

        kit.bounds(panelX, panelY, panelW, panelH)
                .title("ARENA PVP AI", "Minecraft 26.3  ·  Fabric  ·  your server's rules always win");

        // ---------------------------------------------------------------- header
        int bx = panelX;
        int btnY = panelY;
        boolean running = ai != null && ai.isArmed();

        kit.add(Control.button(bx, btnY, 56, 16, "Start", Control.Style.SUCCESS,
                        c -> { if (ai != null) ai.start(); })
                .disabled(running)
                .hint("Start AI control"));
        bx += 60;
        kit.add(Control.button(bx, btnY, 50, 16, "Stop", Control.Style.NEUTRAL,
                        c -> { if (ai != null) ai.stop("Stopped from the dashboard"); })
                .disabled(!running)
                .hint("Graceful stop"));
        bx += 54;
        kit.add(Control.button(bx, btnY, 108, 16, "EMERGENCY STOP", Control.Style.DANGER,
                        c -> { if (ai != null) ai.emergencyStop("Emergency stop button"); })
                .hint("Releases every input immediately"));
        bx += 112;
        kit.add(Control.button(bx, btnY, 62, 16, "Settings", Control.Style.NEUTRAL,
                c -> ScreenRegistry.openSettings()).hint("Open settings"));
        bx += 66;
        kit.add(Control.button(bx, btnY, 50, 16, "Reset", Control.Style.GHOST,
                c -> { if (ai != null) ai.resetSession(); }).hint("Clear session state"));
        bx += 54;
        if (ai != null && ai.safety().isPaused()) {
            kit.add(Control.button(bx, btnY, 56, 16, "Resume", Control.Style.PRIMARY,
                    c -> ai.safety().resume()).hint("Resume after a pause"));
        } else if (running) {
            kit.add(Control.button(bx, btnY, 56, 16, "Pause", Control.Style.GHOST,
                    c -> ai.safety().pause("Paused from the dashboard")).hint("Pause without stopping"));
        }

        // ---------------------------------------------------------------- tabs
        int tabY = panelY + 22;
        int tx = panelX;
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            int tw = Draw.width(TABS[i]) + 12;
            kit.add(Control.button(tx, tabY, tw, 14, TABS[i], Control.Style.GHOST,
                            c -> { tab = index; ScreenRegistry.refresh(); })
                    .active(i == tab));
            tx += tw + 3;
        }

        int contentX = panelX;
        int contentY = tabY + 22;
        int contentW = panelW;
        int contentH = panelH - 72;

        // The single most confusing thing about this panel: with the rules acknowledgement unticked,
        // Start is refused, and the reason used to appear as one faint line at the very bottom.
        // A button that refuses to act and says nothing reads as a broken button, so the reason is
        // now impossible to miss and carries the fix next to it.
        String blocked = ai == null ? "" : ai.startBlockedReason();
        if (!blocked.isEmpty() && !running) {
            int bannerY = contentY - 2;
            kit.add(Control.button(contentX, bannerY, Math.min(240, contentW - 120), 16,
                    "Fix: " + blocked, Control.Style.DANGER,
                    c -> ScreenRegistry.openSettings()).hint("Opens the tab that unblocks Start"));
        }

        kit.background((g, mx, my) -> {
            drawHeaderStatus(g, ai, panelX, panelY + 40, panelW, running);
            if (!blocked.isEmpty() && !running) {
                Draw.panel(g, contentX, contentY - 4, Math.min(240, contentW - 120) + 8, 20, Theme.withAlpha(Theme.DANGER, 0x30));
                Draw.text(g, Draw.ellipsis(blocked, contentW - 140), contentX + 6, contentY + 14, Theme.DANGER);
            }
            drawContent(g, ai, contentX, contentY + 18, contentW, contentH - 18);
        });

        kit.foreground((g, mx, my) -> {
            int footY = panelY + panelH - 22;
            Draw.divider(g, panelX, footY - 4, panelW);
            Draw.text(g, "[" + Compat.keyName(KeyBinds.openMenu) + "] menu   ·   "
                            + "[" + Compat.keyName(KeyBinds.emergencyStop) + "] emergency stop   ·   "
                            + "[" + Compat.keyName(KeyBinds.toggleAi) + "] toggle",
                    panelX, footY, Theme.TEXT_FAINT);
            Draw.right(g, "local only · nothing leaves your machine", panelX + panelW, footY, Theme.TEXT_FAINT);
            if (ai != null) {
                String stop = ai.safety().lastStopMessage();
                if (!stop.isEmpty()) Draw.text(g, Draw.ellipsis(stop, panelW / 2), panelX, footY - 14, Theme.WARN);
            }
        });
    }

    // -------------------------------------------------------------------- chrome

    private static void drawHeaderStatus(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, boolean running) {
        if (ai == null) {
            Draw.text(g, "Runtime not initialised", x, y, Theme.DANGER);
            return;
        }
        String state = running ? "ACTIVE" : ai.safety().isPaused() ? "PAUSED" : "IDLE";
        int colour = running ? Theme.SUCCESS : ai.safety().isPaused() ? Theme.WARN : Theme.TEXT_DIM;
        Draw.pill(g, state, x, y, colour);

        WorldSnapshot world = ai.lastWorld();
        Decision d = ai.lastDecision();
        int chipX = x + Draw.width(state) + 18;
        if (world != null) {
            Draw.pill(g, world.dimension.isEmpty() ? "single player" : world.dimension, chipX, y, Theme.ACCENT);
            chipX += Draw.width(world.dimension) + 20;
        }
        if (d != null) {
            Draw.pill(g, "goal: " + d.goal.name().toLowerCase(), chipX, y, Theme.goalColor(d.goal));
            chipX += Draw.width("goal: " + d.goal.name().toLowerCase()) + 20;
        }
        String kitName = KitRegistry.byId(ConfigManager.get().kit.active).name;
        Draw.right(g, "kit: " + kitName, x + w, y, Theme.TEXT_DIM);
    }

    // -------------------------------------------------------------------- content

    private static void drawContent(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, int h) {
        if (ai == null) {
            Draw.text(g, "The client runtime did not initialise; check the log.", x, y, Theme.DANGER);
            return;
        }
        WorldSnapshot world = ai.lastWorld();
        Decision d = ai.lastDecision();
        switch (TABS[Math.min(tab, TABS.length - 1)]) {
            case "Dashboard" -> dashboard(g, ai, world, d, x, y, w, h);
            case "Combat" -> combat(g, d, x, y, w, h);
            case "Movement" -> movement(g, ai, x, y, w, h);
            case "Placement" -> placement(g, ai, d, x, y, w, h);
            case "Healing" -> healing(g, world, x, y, w, h);
            case "Inventory" -> inventory(g, world, x, y, w, h);
            case "Kits" -> kits(g, x, y, w, h);
            case "Log" -> log(g, ai, x, y, w, h);
            case "Learning" -> learning(g, ai, x, y, w, h);
            case "Diagnostics" -> diagnostics(g, ai, x, y, w, h);
            default -> about(g, x, y, w, h);
        }
    }

    private static void dashboard(GuiGraphicsExtractor g, PvpAiClient ai, WorldSnapshot world, Decision d,
                                  int x, int y, int w, int h) {
        int colW = (w - 12) / 2;
        card(g, x, y, colW, 92, "STATE");
        if (world != null) {
            SelfState s = world.self;
            Draw.healthBar(g, x + 10, y + 20, colW - 20, s.health, s.absorption);
            Draw.text(g, String.format("%.1f / %.0f hp", s.health, s.maxHealth), x + 10, y + 30, Theme.TEXT_DIM);
            Draw.text(g, String.format("food %.0f   ·   %s", s.food, s.sprinting ? "sprinting" : "walking"),
                    x + 10, y + 42, Theme.TEXT_DIM);
            Draw.text(g, "held: " + shortId(s.heldItem) + "   ·   offhand: " + shortId(s.offhandItem),
                    x + 10, y + 54, Theme.TEXT_DIM);
            Draw.text(g, "armour: " + s.armourSummary, x + 10, y + 66, Theme.TEXT_DIM);
            if (s.inCobweb) Draw.pill(g, "in cobweb", x + 10, y + 76, Theme.WARN);
            if (s.onFire) Draw.pill(g, "on fire", x + 90, y + 76, Theme.DANGER);
        } else {
            Draw.text(g, "No world snapshot yet.", x + 10, y + 24, Theme.TEXT_FAINT);
        }

        card(g, x + colW + 12, y, colW, 92, "OPPONENT");
        if (d != null && d.target != null) {
            EntityState t = d.target;
            Draw.text(g, Draw.ellipsis(t.name, colW - 20), x + colW + 22, y + 20, Theme.TEXT);
            Draw.text(g, String.format("%.2f blocks   ·   %s", t.distance, t.blocking ? "shield up" : "open"),
                    x + colW + 22, y + 32, Theme.TEXT_DIM);
            Draw.text(g, "held: " + shortId(t.heldItem), x + colW + 22, y + 44, Theme.TEXT_DIM);
            Draw.text(g, "health: " + (t.healthKnown ? String.format("%.0f", t.health) : "unknown (not visible)"),
                    x + colW + 22, y + 56, Theme.TEXT_FAINT);
            Draw.text(g, "read: " + Draw.ellipsis(ai.engine() == null ? "-" : ai.engine().opponents().counterStrategy(t.id),
                            colW - 20), x + colW + 22, y + 70, Theme.ACCENT);
        } else {
            Draw.text(g, "No valid target.", x + colW + 22, y + 24, Theme.TEXT_FAINT);
        }

        int ry = y + 100;
        card(g, x, ry, w, 74, "DECISION");
        if (d != null) {
            Draw.text(g, Draw.ellipsis(d.headline(), w - 20), x + 10, ry + 20, Theme.TEXT);
            Draw.text(g, String.format("confidence %.0f%%", d.confidence * 100), x + 10, ry + 32, Theme.TEXT_DIM);
            int ly = ry + 46;
            for (int i = Math.max(0, d.reasoning.size() - 2); i < d.reasoning.size(); i++) {
                Draw.text(g, Draw.ellipsis("- " + d.reasoning.get(i), w - 20), x + 10, ly, Theme.TEXT_FAINT);
                ly += 11;
            }
            if (!d.warnings.isEmpty()) {
                Draw.right(g, Draw.ellipsis(d.warnings.get(0), w / 2), x + w - 10, ry + 34, Theme.WARN);
            }
        } else {
            Draw.text(g, "Waiting for the first decision.", x + 10, ry + 20, Theme.TEXT_FAINT);
        }

        int ry2 = ry + 82;
        card(g, x, ry2, w, Math.max(30, y + h - ry2), "RECENT ACTIVITY");
        List<ActivityLog.Entry> recent = ai.log().recent(5);
        int ly = ry2 + 20;
        for (ActivityLog.Entry e : recent) {
            Draw.text(g, Draw.ellipsis(e.formatted(), w - 20), x + 10, ly, levelColour(e.level()));
            ly += 11;
        }
        if (recent.isEmpty()) Draw.text(g, "Nothing logged yet.", x + 10, ly, Theme.TEXT_FAINT);
    }

    private static void combat(GuiGraphicsExtractor g, Decision d, int x, int y, int w, int h) {
        PvpConfig cfg = ConfigManager.get();
        card(g, x, y, w, h, "COMBAT");
        int ly = y + 20;
        Draw.text(g, String.format("reach %.2f   ·   aggression %.2f   ·   risk %.2f",
                cfg.combat.attackReach, cfg.combat.aggression, cfg.combat.riskTolerance), x + 10, ly, Theme.TEXT);
        ly += 14;
        Draw.text(g, "crits " + onOff(cfg.combat.criticalHits) + "   ·   sprint reset " + onOff(cfg.combat.sprintReset)
                + "   ·   shield " + onOff(cfg.combat.shieldUse)
                + "   ·   axe vs shield " + onOff(cfg.combat.shieldBreakWithAxe), x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        Draw.text(g, "ranged " + onOff(cfg.combat.rangedEnabled) + "   ·   retreat below "
                + String.format("%.0f hp", cfg.combat.retreatHealth), x + 10, ly, Theme.TEXT_DIM);
        ly += 18;
        Draw.divider(g, x + 10, ly, w - 20);
        ly += 8;
        Draw.text(g, "Last swing", x + 10, ly, Theme.TEXT);
        ly += 12;
        if (d != null) {
            Draw.text(g, Draw.ellipsis(d.headline(), w - 20), x + 10, ly, Theme.TEXT_FAINT);
            ly += 12;
        }
        Draw.text(g, "Change any value in Settings > Combat. Values apply on the next tick.", x + 10, ly, Theme.TEXT_FAINT);
    }

    private static void movement(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, int h) {
        PvpConfig cfg = ConfigManager.get();
        card(g, x, y, w, h, "MOVEMENT");
        int ly = y + 20;
        Draw.text(g, "sprint " + onOff(cfg.movement.sprint) + "   ·   strafe " + onOff(cfg.movement.strafing)
                + "   ·   jump obstacles " + onOff(cfg.movement.jumpForObstacles), x + 10, ly, Theme.TEXT);
        ly += 14;
        Draw.text(g, "avoid hazards " + onOff(cfg.movement.avoidHazards) + "   ·   avoid edges "
                + onOff(cfg.movement.avoidEdges) + "   ·   fall save " + onOff(cfg.movement.fallSaveWater),
                x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        Draw.text(g, "path budget " + cfg.movement.pathMaxNodes + " nodes   ·   stuck timeout "
                + cfg.movement.stuckTicks + " ticks", x + 10, ly, Theme.TEXT_DIM);
        ly += 18;
        Draw.divider(g, x + 10, ly, w - 20);
        ly += 8;
        Draw.text(g, "Current plan", x + 10, ly, Theme.TEXT);
        ly += 12;
        Draw.text(g, Draw.ellipsis(ai.engine() == null ? "-" : ai.engine().lastMoveWhy(), w - 20),
                x + 10, ly, Theme.TEXT_FAINT);
        ly += 14;
        Draw.text(g, "The planner re-routes when the terrain changes or it stops making progress.",
                x + 10, ly, Theme.TEXT_FAINT);
    }

    private static void placement(GuiGraphicsExtractor g, PvpAiClient ai, Decision d, int x, int y, int w, int h) {
        PvpConfig cfg = ConfigManager.get();
        card(g, x, y, w, h, "PLACEMENT");
        int ly = y + 20;
        Draw.text(g, "blocks " + onOff(cfg.placement.allowBlocks) + "   ·   cobweb " + onOff(cfg.placement.allowCobweb)
                + "   ·   water " + onOff(cfg.placement.allowWater), x + 10, ly, Theme.TEXT);
        ly += 14;
        Draw.text(g, "lava " + onOff(cfg.placement.allowLava) + "   ·   trapdoor " + onOff(cfg.placement.allowTrapdoor)
                + "   ·   self-web " + onOff(cfg.placement.cobwebSelfHeal), x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        Draw.text(g, "budget " + cfg.placement.blockBudget + "   ·   used " + (ai.placement() == null ? 0 : ai.placement().blocksUsed()),
                x + 10, ly, Theme.TEXT_DIM);
        ly += 18;
        Draw.divider(g, x + 10, ly, w - 20);
        ly += 8;
        Draw.text(g, "Last placement request", x + 10, ly, Theme.TEXT);
        ly += 12;
        if (d != null && d.intent.placeAt != null) {
            Draw.text(g, String.format("%s at %.1f, %.1f, %.1f", d.intent.placeItem,
                    d.intent.placeAt.x(), d.intent.placeAt.y(), d.intent.placeAt.z()),
                    x + 10, ly, Theme.SUCCESS);
        } else {
            Draw.text(g, "none", x + 10, ly, Theme.TEXT_FAINT);
        }
        ly += 16;
        Draw.text(g, "Lava, trapdoors and self-webbing are off by default: they are experimental", x + 10, ly, Theme.WARN);
        ly += 11;
        Draw.text(g, "and can trap you as easily as your opponent.", x + 10, ly, Theme.WARN);
    }

    private static void healing(GuiGraphicsExtractor g, WorldSnapshot world, int x, int y, int w, int h) {
        PvpConfig cfg = ConfigManager.get();
        card(g, x, y, w, h, "HEALING");
        int ly = y + 20;
        Draw.text(g, "auto heal " + onOff(cfg.healing.enabled) + "   ·   at "
                + String.format("%.0f hp", cfg.healing.healAtHealth) + "   ·   emergency at "
                + String.format("%.0f hp", cfg.healing.emergencyHealth), x + 10, ly, Theme.TEXT);
        ly += 14;
        Draw.text(g, "safe distance " + String.format("%.1f", cfg.healing.safeHealDistance)
                + "   ·   cover for potions " + onOff(cfg.healing.requireCoverForLongHeal),
                x + 10, ly, Theme.TEXT_DIM);
        ly += 18;
        Draw.divider(g, x + 10, ly, w - 20);
        ly += 8;
        if (world != null) {
            InventorySnapshot inv = world.inventory;
            Draw.text(g, "healing items in inventory: " + (inv.hasHealing() ? "yes" : "none"), x + 10, ly,
                    inv.hasHealing() ? Theme.SUCCESS : Theme.DANGER);
            ly += 12;
            Draw.text(g, "shield: " + (inv.hasShield() ? "yes" : "no") + "   ·   blocks: " + inv.totalBlocks(),
                    x + 10, ly, Theme.TEXT_DIM);
            ly += 14;
            List<InventorySnapshot.Slot> heals = inv.slots.stream()
                    .filter(s -> !s.empty() && s.isHeal())
                    .toList();
            for (int i = 0; i < Math.min(6, heals.size()); i++) {
                InventorySnapshot.Slot s = heals.get(i);
                Draw.text(g, String.format("slot %d  %s x%d", s.index(), s.shortName(), s.count()), x + 10, ly, Theme.TEXT_FAINT);
                ly += 11;
            }
        }
    }

    private static void inventory(GuiGraphicsExtractor g, WorldSnapshot world, int x, int y, int w, int h) {
        card(g, x, y, w, h, "INVENTORY");
        if (world == null) {
            Draw.text(g, "No snapshot yet.", x + 10, y + 20, Theme.TEXT_FAINT);
            return;
        }
        InventorySnapshot inv = world.inventory;
        int ly = y + 20;
        Draw.text(g, "selected hotbar slot " + inv.selectedHotbarSlot + "   ·   offhand "
                + shortId(inv.offhand), x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        int shown = 0;
        for (InventorySnapshot.Slot s : inv.slots) {
            if (s.empty()) continue;
            if (shown++ >= 22) break;
            String tags = (s.isWeapon() ? "weapon " : "") + (s.isBlock() ? "block " : "")
                    + (s.isHeal() ? "heal " : "") + (s.isShield() ? "shield " : "")
                    + (s.isArmour() ? "armour " : "");
            Draw.text(g, String.format("%2d  %-22s x%-3d %s", s.index(), s.shortName(), s.count(), tags.trim()),
                    x + 10, ly, s.index() == inv.selectedHotbarSlot ? Theme.ACCENT : Theme.TEXT_DIM);
            ly += 11;
        }
    }

    private static void kits(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        card(g, x, y, w, h, "KITS");
        int ly = y + 20;
        String active = ConfigManager.get().kit.active;
        for (PvpConfig.KitProfile p : KitRegistry.all()) {
            boolean isActive = p.id.equals(active);
            int colour = p.support == PvpConfig.Support.VERIFIED ? Theme.SUCCESS
                    : p.support == PvpConfig.Support.EXPERIMENTAL ? Theme.WARN : Theme.DANGER;
            Draw.text(g, (isActive ? "* " : "  ") + p.name, x + 10, ly, isActive ? Theme.ACCENT : Theme.TEXT);
            Draw.right(g, p.support.name().toLowerCase(), x + w - 10, ly, colour);
            ly += 11;
            Draw.text(g, Draw.ellipsis("    " + p.notes, w - 24), x + 10, ly, Theme.TEXT_FAINT);
            ly += 12;
            if (ly > y + h - 12) break;
        }
        Draw.text(g, "Change the active kit in Settings > Kit.", x + 10, y + h - 12, Theme.TEXT_FAINT);
    }

    private static void log(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, int h) {
        card(g, x, y, w, h, "ACTIVITY LOG");
        List<ActivityLog.Entry> all = ai.log().recent(20);
        int ly = y + 20;
        for (ActivityLog.Entry e : all) {
            if (ly > y + h - 10) break;
            Draw.text(g, Draw.ellipsis(e.formatted(), w - 20), x + 10, ly, levelColour(e.level()));
            ly += 11;
        }
        if (all.isEmpty()) Draw.text(g, "No entries yet.", x + 10, ly, Theme.TEXT_FAINT);
    }

    private static void learning(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, int h) {
        PvpConfig cfg = ConfigManager.get();
        card(g, x, y, w, h, "LEARNING");
        int ly = y + 20;
        Draw.text(g, "Recording (consent given): " + onOff(cfg.learning.recordingConsent), x + 10, ly, Theme.TEXT);
        ly += 12;
        Draw.text(g, "Recording while running: " + onOff(cfg.learning.recordDemonstrations), x + 10, ly, Theme.TEXT_DIM);
        ly += 12;
        Draw.text(g, "Model: " + ai.model().describe(), x + 10, ly, Theme.TEXT_DIM);
        ly += 12;
        Draw.text(g, "Samples this session: " + ai.recorder().samples(), x + 10, ly, Theme.TEXT_DIM);
        ly += 18;
        Draw.divider(g, x + 10, ly, w - 20);
        ly += 8;
        Draw.text(g, "No model is trained or shipped with this build.", x + 10, ly, Theme.WARN);
        ly += 11;
        Draw.text(g, "With a trained model and a checkpoint, the AI blends it with the rule", x + 10, ly, Theme.TEXT_FAINT);
        ly += 11;
        Draw.text(g, "engine; without one, the rule engine runs alone. Recording writes local CSVs.", x + 10, ly, Theme.TEXT_FAINT);
        ly += 16;
        if (!cfg.learning.recordingConsent) {
            Draw.text(g, "Tick consent in Settings > Learning to enable recording.", x + 10, ly, Theme.ACCENT);
        }
    }

    private static void diagnostics(GuiGraphicsExtractor g, PvpAiClient ai, int x, int y, int w, int h) {
        card(g, x, y, w, h, "DIAGNOSTICS");
        int ly = y + 20;
        Map<String, String> binds = KeyBinds.describe();
        for (Map.Entry<String, String> e : binds.entrySet()) {
            Draw.text(g, String.format("%-16s %s", e.getKey(), e.getValue()), x + 10, ly, Theme.TEXT_DIM);
            ly += 11;
        }
        Draw.text(g, "key conflict: " + (KeyBinds.hasConflict(Minecraft.getInstance()) ? "yes (see controls)" : "none"),
                x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        Draw.text(g, "config: " + ConfigManager.path(), x + 10, ly, Theme.TEXT_FAINT);
        ly += 11;
        String err = ConfigManager.lastError();
        Draw.text(g, "config error: " + (err.isEmpty() ? "none" : Draw.ellipsis(err, w - 60)),
                x + 10, ly, err.isEmpty() ? Theme.TEXT_FAINT : Theme.DANGER);
        ly += 14;
        Draw.text(g, "session: " + ai.stats().summary(), x + 10, ly, Theme.TEXT_DIM);
        ly += 14;
        Draw.text(g, "ticks since start: " + ai.ticks(), x + 10, ly, Theme.TEXT_FAINT);
    }

    private static void about(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        card(g, x, y, w, h, "ABOUT");
        String[] lines = {
                "Arena PvP AI - a client-side PvP assistant for Minecraft 26.3.",
                "",
                "It reads only what you can see, and it acts by pressing the same keys you press.",
                "It does not read opponent health, hidden inventory, or server-side state.",
                "It does not bypass anti-cheat, and it shows a visible indicator while running.",
                "",
                "Use it in single player, in your own test worlds, or where automation is allowed.",
                "Your server's rules override every setting in this panel.",
                "",
                "Emergency stop: " + Compat.keyName(KeyBinds.emergencyStop) + " - releases every input at once.",
        };
        int ly = y + 20;
        for (String line : lines) {
            if (ly > y + h - 10) break;
            Draw.text(g, Draw.ellipsis(line, w - 20), x + 10, ly, Theme.TEXT_DIM);
            ly += 12;
        }
    }

    // -------------------------------------------------------------------- helpers

    private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, String title) {
        Draw.card(g, x, y, w, h);
        Draw.text(g, title, x + 10, y + 7, Theme.ACCENT);
        Draw.divider(g, x + 1, y + 16, w - 2);
    }

    private static String onOff(boolean b) { return b ? "on" : "off"; }

    private static String shortId(String id) {
        if (id == null || id.isEmpty()) return "empty";
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    private static int levelColour(ActivityLog.Level level) {
        return switch (level) {
            case WARN -> Theme.WARN;
            case ERROR -> Theme.DANGER;
            case ACTION -> Theme.TEXT;
            default -> Theme.TEXT_DIM;
        };
    }
}
