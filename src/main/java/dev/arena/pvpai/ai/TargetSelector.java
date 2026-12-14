package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.WorldSnapshot;


/** Picks who to fight, using only observations the player could make. */
public final class TargetSelector {

    private int currentId = -1;
    private int cooldown;

    public EntityState select(WorldSnapshot w, PvpConfig cfg) {
        if (cooldown > 0) cooldown--;

        EntityState current = currentId < 0 ? null : w.byId(currentId);
        boolean invalid = current == null
                || current.health <= 0
                || current.distance > cfg.targeting.maxTargetDistance
                || (cfg.targeting.requireLineOfSight && !current.lineOfSight && current.distance > 6);

        if (cfg.targeting.stickyTarget && !invalid && cooldown == 0) return current;

        double best = Double.MAX_VALUE;
        EntityState chosen = null;
        for (EntityState e : w.entities) {
            if (!eligible(w, cfg, e)) continue;
            double score = e.distance;
            if (e.targetingPlayer) score -= 4.0;     // the one attacking us matters more
            if (e.kind == EntityKind.HOSTILE_MOB) score += 2.0;
            if (e.blocking) score += 0.5;
            if (score < best) { best = score; chosen = e; }
        }
        if (chosen == null) {
            currentId = -1;
            return null;
        }
        if (chosen.id != currentId) cooldown = cfg.targeting.switchCooldownTicks;
        currentId = chosen.id;
        return chosen;
    }

    private boolean eligible(WorldSnapshot w, PvpConfig cfg, EntityState e) {
        if (e.distance > cfg.targeting.maxTargetDistance) return false;
        if (e.health <= 0) return false;
        if (e.kind == EntityKind.PLAYER) {
            if (!cfg.targeting.attackPlayers) return false;
            for (String ignored : cfg.targeting.ignoreNames) {
                if (ignored.equalsIgnoreCase(e.name)) return false;
            }
        } else if (e.kind == EntityKind.HOSTILE_MOB) {
            if (!cfg.targeting.attackHostileMobs) return false;
        } else {
            return false;
        }
        if (cfg.targeting.requireLineOfSight && !e.lineOfSight && e.distance > 4) return false;
        return true;
    }

    public void reset() { currentId = -1; cooldown = 0; }
    public int currentId() { return currentId; }
}
