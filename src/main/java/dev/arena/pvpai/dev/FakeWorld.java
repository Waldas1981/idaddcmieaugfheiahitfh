package dev.arena.pvpai.dev;

import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.core.BlockProbe.BlockInfo;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A scriptable world used by the self tests. It models a flat floor with optional walls, lava and
 * cobwebs, plus a mover that follows a simple combat pattern so the AI can be exercised end to end.
 */
public final class FakeWorld {
    private final Set<Vec3> walls = new HashSet<>();
    private final Set<Vec3> lava = new HashSet<>();
    private final Set<Vec3> webs = new HashSet<>();
    private final Set<Vec3> holes = new HashSet<>();
    /** Chunks the fake world reports as unloaded; -1 means "everything loaded". */
    private int unloadedFromChunkX = Integer.MIN_VALUE;
    public final WorldSnapshot snapshot = new WorldSnapshot();
    private long tick;

    public FakeWorld() {
        snapshot.inWorld = true;
        snapshot.terrain = probe();
        snapshot.self.pos = new Vec3(0.5, 4, 0.5);
        snapshot.self.health = 20;
        snapshot.self.onGround = true;
        snapshot.inventory = inventory("diamond_sword", "shield", "golden_apple", "cobblestone");
        snapshot.inventory = new InventorySnapshot(snapshot.inventory.slots, 0, "minecraft:shield");
    }

    public static InventorySnapshot inventory(String... items) {
        List<InventorySnapshot.Slot> slots = new ArrayList<>();
        int idx = 0;
        for (String item : items) {
            if (item == null) { idx++; continue; }
            boolean weapon = item.endsWith("_sword") || item.endsWith("_axe") || item.equals("mace");
            boolean block = item.contains("cobble") || item.contains("dirt") || item.contains("cobweb") || item.contains("obsidian");
            boolean heal = item.contains("apple") || item.contains("potion");
            int count = item.equals("cobblestone") ? 32 : 1;
            slots.add(new InventorySnapshot.Slot(idx, "minecraft:" + item, count,
                    1561, 1561, weapon, block, heal, heal, false,
                    item.equals("shield"), item.endsWith("_helmet") || item.endsWith("_chestplate")));
            idx++;
        }
        return new InventorySnapshot(slots, 0, "minecraft:shield");
    }

    public FakeWorld wall(int x, int y, int z) { walls.add(key(new Vec3(x, y, z))); return this; }
    public FakeWorld lava(int x, int y, int z) { lava.add(key(new Vec3(x, y, z))); return this; }
    public FakeWorld web(int x, int y, int z) { webs.add(key(new Vec3(x, y, z))); return this; }
    public FakeWorld hole(int x, int y, int z) { holes.add(key(new Vec3(x, y, z))); return this; }

    public EntityState addPlayer(double x, double y, double z, String name) {
        EntityState e = new EntityState();
        e.id = snapshot.entities.size() + 1;
        e.kind = EntityKind.PLAYER;
        e.name = name;
        e.pos = new Vec3(x, y, z);
        e.heldItem = "minecraft:diamond_sword";
        e.hasShield = true;
        snapshot.entities.add(e);
        return e;
    }

    public EntityState addItem(double x, double y, double z, String name) {
        EntityState e = new EntityState();
        e.id = 1000 + snapshot.entities.size();
        e.kind = EntityKind.ITEM;
        e.name = name;
        e.pos = new Vec3(x, y, z);
        snapshot.entities.add(e);
        return e;
    }

    public EntityState addArrow(double x, double y, double z, Vec3 velocity) {
        EntityState e = new EntityState();
        e.id = 2000 + snapshot.entities.size();
        e.kind = EntityKind.PROJECTILE;
        e.name = "arrow";
        e.pos = new Vec3(x, y, z);
        e.velocity = velocity;
        snapshot.entities.add(e);
        return e;
    }

    public SelfState self() { return snapshot.self; }

    /** Advance one tick, refreshing derived fields (distance, line of sight, terrain flags). */
    /**
     * Applies the AI's own movement intent to its simulated body. Without this the fake player
     * stands still while the engine "moves", which hides every spacing bug.
     */
    public void moveSelf(dev.arena.pvpai.ai.Intent intent, double speed) {
        if (intent == null || !intent.moving()) return;
        Vec3 dir = intent.move.horizontalNormalized();
        double boost = intent.sprint ? 1.4 : 1.0;
        Vec3 next = snapshot.self.pos.add(dir.scale(speed * boost));
        if (!snapshot.terrain.at(next).blocksMovement() && !snapshot.terrain.at(next.add(0, 1, 0)).blocksMovement()) {
            snapshot.self.pos = next;
            snapshot.self.sprinting = intent.sprint;
            snapshot.self.velocity = dir.scale(speed * boost);
        }
    }

    public WorldSnapshot step() {
        tick++;
        snapshot.tickIndex = tick;
        snapshot.gameTime = tick;
        SelfState s = snapshot.self;

        s.inCobweb = webs.contains(key(s.pos));
        s.inLava = lava.contains(key(s.pos));
        s.onFire = s.inLava;
        s.hasTotem = false;
        s.attackCooldown = Math.min(1f, s.attackCooldown + 0.2f);
        s.ticksSinceDamage++;
        if (!s.onGround) s.fallDistance += Math.max(0, -s.velocity.y());

        for (EntityState e : snapshot.entities) {
            e.distance = s.pos.horizontalDistance(e.pos);
            e.lineOfSight = snapshot.terrain.clearLine(s.pos.add(0, 1.6, 0), e.pos.add(0, 1.2, 0));
            e.visible = e.distance < 32;
        }
        return snapshot;
    }

    /** Simple opponent bot: approaches, blocks sometimes, jumps sometimes, strafes. */
    public void botStep(EntityState bot, int pattern) {
        Vec3 toward = snapshot.self.pos.sub(bot.pos).horizontalNormalized();
        Vec3 side = toward.perpendicularXZ();
        double speed = 0.22;
        Vec3 delta;
        switch (pattern) {
            case 1 -> delta = toward.scale(speed);                                    // aggressive
            case 2 -> delta = toward.scale(speed).add(side.scale(0.15));              // strafing
            case 3 -> delta = toward.scale(speed * 0.6);                              // cautious
            default -> delta = bot.distance > 3 ? toward.scale(speed) : side.scale(speed * 0.5);
        }
        bot.pos = bot.pos.add(delta);
        bot.velocity = delta;
        bot.blocking = pattern == 3 && (tick % 20) < 10;
        bot.jumping = pattern == 2 && (tick % 25) == 0;
        bot.sprinting = pattern == 1;
        bot.targetingPlayer = true;
    }

    /** Marks every chunk at or beyond this chunk-x as unloaded, to model walking to a world edge. */
    public FakeWorld unloadedFromChunkX(int chunkX) {
        this.unloadedFromChunkX = chunkX;
        return this;
    }

    private BlockProbe probe() {
        return new BlockProbe() {
            @Override public BlockInfo at(Vec3 pos) {
                Vec3 k = key(pos);
                if (walls.contains(k)) return new BlockInfo(true, false, false, 1.5f, false);
                if (lava.contains(k)) return new BlockInfo(false, true, true, 0f, true);
                if (webs.contains(k)) return new BlockInfo(false, false, true, 4f, false);
                if (holes.contains(k)) return new BlockInfo(false, false, true, 0f, false);
                if (pos.y() < 4) return new BlockInfo(true, false, false, 2f, false);
                return new BlockInfo(false, false, true, 0f, false);
            }

            @Override public boolean loaded(Vec3 pos) {
                if (unloadedFromChunkX == Integer.MIN_VALUE) return true;
                return (int) Math.floor(pos.x()) >> 4 < unloadedFromChunkX;
            }

            @Override public boolean clearLine(Vec3 from, Vec3 to) {
                Vec3 d = to.sub(from);
                double len = d.length();
                int steps = (int) Math.ceil(len / 0.25);
                Vec3 dir = d.scale(1.0 / Math.max(1e-6, len));
                for (int i = 1; i < steps; i++) {
                    Vec3 p = from.add(dir.scale(i * 0.25));
                    if (walls.contains(key(p))) return false;
                }
                return true;
            }
        };
    }

    private static Vec3 key(Vec3 p) {
        return new Vec3(Math.floor(p.x()), Math.floor(p.y()), Math.floor(p.z()));
    }
}
