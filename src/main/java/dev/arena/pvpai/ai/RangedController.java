package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;
import dev.arena.pvpai.nav.MotionPredictor;

/** Bow / crossbow / trident logic: draw, lead, release, and know when not to bother. */
public final class RangedController {

    private final MotionPredictor predictor = new MotionPredictor();
    private int drawTicks;

    public record Shot(boolean draw, boolean release, Vec3 aimPoint, String why, double confidence) {}

    public Shot evaluate(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        if (target == null) return new Shot(false, false, null, "no target", 0);
        SelfState self = w.self;
        String weapon = w.inventory.has("crossbow") ? "crossbow" : w.inventory.has("bow") ? "bow" : null;
        if (weapon == null) return new Shot(false, false, null, "no ranged weapon", 0);
        if (!cfg.combat.rangedEnabled) return new Shot(false, false, null, "ranged disabled", 0);

        double dist = self.pos.horizontalDistance(target.pos);
        if (dist < cfg.combat.rangedMinDistance) return new Shot(false, false, null, "too close to draw", 0.1);
        if (dist > cfg.combat.rangedMaxDistance) return new Shot(false, false, null, "out of ranged range", 0.1);

        int ammo = w.inventory.count("arrow");
        if (ammo <= 0 && !weapon.equals("trident")) return new Shot(false, false, null, "no arrows", 0);

        // Travel time in ticks: arrows start near 3 blocks/tick and slow down.
        double travelTicks = Math.max(1.0, dist / 2.4);
        Vec3 aim = predictor.leadFor(target, w, travelTicks);

        // Only shoot with a clear line and while the target is not already on top of us.
        if (!w.terrain.clearLine(self.pos.add(0, 1.5, 0), aim)) {
            return new Shot(false, false, aim, "no clear shot", 0.2);
        }
        drawTicks += 1;
        boolean charged = drawTicks >= (int) (cfg.combat.rangedPullTimeSeconds * 20);
        if (charged && target.distance > cfg.combat.rangedMinDistance) {
            drawTicks = 0;
            return new Shot(true, true, aim, "releasing charged shot", 0.7);
        }
        return new Shot(true, false, aim, "drawing", 0.6);
    }

    public void reset() { drawTicks = 0; }
}
