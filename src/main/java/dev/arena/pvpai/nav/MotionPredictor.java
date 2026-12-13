package dev.arena.pvpai.nav;

import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;

/**
 * Extrapolates where an entity will be so the AI can aim and time hits.
 *
 * <p>Uses damped linear extrapolation of the observed velocity plus a small amount of the
 * entity's historical direction. It deliberately does <b>not</b> try to predict jumps mid-air;
 * a jumping opponent is treated as unpredictable to avoid over-committing to a bad aim point.
 */
public final class MotionPredictor {

    public Vec3 predict(EntityState e, int ticks) {
        if (ticks <= 0) return e.pos;
        Vec3 v = e.velocity;
        // Airborne players can change direction at will; trust the velocity much less.
        double trust = e.onGround ? 1.0 : 0.45;
        // Damping: velocity decays towards zero, then the prediction flattens out.
        double horizon = Math.min(ticks, 12);
        double factor = trust * Math.min(1.0, horizon / 4.0);
        Vec3 p = e.pos.add(v.scale(horizon * factor));
        // Never predict through the floor that the entity is standing on.
        if (e.onGround && p.y() < e.pos.y()) p = p.withY(e.pos.y());
        return p;
    }

    /** Where to put the crosshair to hit the body, not the feet. */
    public Vec3 aimPoint(EntityState e, int ticks) {
        Vec3 p = predict(e, ticks);
        return p.add(0, 1.25, 0);
    }

    /**
     * Best small lead to aim at for a projectile with the given travel time, clamped so the AI
     * does not aim outside the target's reachable region.
     */
    public Vec3 leadFor(EntityState e, WorldSnapshot w, double travelTicks) {
        Vec3 base = e.pos.add(0, 1.2, 0);
        Vec3 predicted = base.add(e.velocity.scale(Math.max(0.0, travelTicks)));
        double d = predicted.distance(base);
        double maxLead = Math.max(0.6, e.velocity.length() * 8.0);
        if (d > maxLead) predicted = base.lerp(predicted, maxLead / d);
        return predicted;
    }

    /** Predicts whether an entity will still be reachable when a chained attack is ready. */
    public boolean willStayInRange(EntityState e, int ticks, double reach) {
        return predict(e, ticks).horizontalDistance(e.pos) + e.distance <= reach + 0.6;
    }
}
