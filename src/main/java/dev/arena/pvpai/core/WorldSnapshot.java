package dev.arena.pvpai.core;

import dev.arena.pvpai.math.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Everything the AI knows about the world at one decision tick. */
public final class WorldSnapshot {
    public long gameTime;
    public long tickIndex;

    public SelfState self = new SelfState();
    public List<EntityState> entities = new ArrayList<>();
    public InventorySnapshot inventory = InventorySnapshot.EMPTY;
    public BlockProbe terrain = new BlockProbe() {
        @Override public BlockInfo at(Vec3 pos) { return BlockProbe.EMPTY; }
        @Override public boolean loaded(Vec3 pos) { return false; }
        @Override public boolean clearLine(Vec3 from, Vec3 to) { return true; }
    };

    public boolean inWorld;
    public String dimension = "";
    public String serverName = "";
    public boolean hardcore;

    public EntityState nearest(EntityKind kind, double maxDistance) {
        EntityState best = null;
        for (EntityState e : entities) {
            if (e.kind != kind) continue;
            if (e.distance > maxDistance) continue;
            if (best == null || e.distance < best.distance) best = e;
        }
        return best;
    }

    public EntityState byId(int id) {
        for (EntityState e : entities) if (e.id == id) return e;
        return null;
    }

    public Vec3 eyePos() {
        return self.pos.add(0, 1.62, 0);
    }
}
