package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.Compat;
import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.client.ConfigManager;
import dev.arena.pvpai.client.PvpAiClient;
import dev.arena.pvpai.client.widgets.Draw;
import dev.arena.pvpai.client.widgets.Theme;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Compact on-screen status shown while the AI is running. This doubles as the visible indicator
 * the design requires: if the AI is acting, this is always on screen unless the user turns the
 * overlay off, and the overlay itself says whether it is off.
 */
public final class HudOverlay {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("pvpai", "status_overlay");

    private HudOverlay() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, ID, HudOverlay::render);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        PvpAiClient ai = PvpAiClient.get();
        if (ai == null || !ai.isRunning()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || Compat.hudHidden(mc)) return;
        // Honour the setting the user actually controls. The old condition required BOTH switches
        // to be off before hiding, so unticking "Show HUD overlay" still showed it.
        if (!ConfigManager.get().general.showHud) return;
        if (ScreenRegistry.isOpen()) return;

        WorldSnapshot world = ai.lastWorld();
        Decision d = ai.lastDecision();
        if (world == null) return;

        int x = 6;
        int y = 6;
        int w = 166;
        Draw.panel(g, x, y, w, 56, Theme.withAlpha(Theme.PANEL, 0xE4));
        Draw.outline(g, x, y, w, 56, Theme.withAlpha(Theme.ACCENT, 0x90));
        Draw.panel(g, x, y, 3, 56, Theme.SUCCESS);
        Draw.text(g, "PVP AI ACTIVE", x + 8, y + 5, Theme.SUCCESS);
        Draw.right(g, d == null ? "-" : d.goal.name().toLowerCase(), x + w - 8, y + 5,
                Theme.goalColor(d == null ? null : d.goal.name()));

        SelfState s = world.self;
        Draw.healthBar(g, x + 8, y + 17, w - 16, s.health, s.absorption);
        Draw.text(g, String.format("%.0f hp", s.health), x + 8, y + 27, Theme.TEXT_DIM);
        if (d != null) {
            Draw.text(g, Draw.ellipsis(d.headline(), w - 16), x + 8, y + 37, Theme.TEXT_FAINT);
            if (d.target != null) {
                Draw.text(g, Draw.ellipsis("vs " + d.target.name
                        + String.format("  %.1f blocks", d.target.distance), w - 16),
                        x + 8, y + 46, Theme.TEXT_DIM);
            }
        }
    }
}
