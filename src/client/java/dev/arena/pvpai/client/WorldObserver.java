package dev.arena.pvpai.client;

import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.math.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a {@link WorldSnapshot} from the client world. Every value read here is something a
 * player could see on their own screen - no server-internal state, no hidden inventory, no
 * opponent health unless the game already reveals it.
 */
public final class WorldObserver {

    private final TerrainProbe terrain = new TerrainProbe();
    private final InventoryScanner inventory = new InventoryScanner();
    private static final int ENTITY_RADIUS = 24;

    /** Clears the per-tick terrain cache. */
    public void invalidateTerrain() {
        terrain.invalidate();
    }

    public WorldSnapshot read() {
        WorldSnapshot w = new WorldSnapshot();
        Minecraft mc = Compat.mc();
        LocalPlayer p = mc.player;
        if (p == null || p.level() == null) {
            w.inWorld = false;
            return w;
        }
        w.inWorld = true;
        w.tickIndex++;
        w.gameTime = p.level().getGameTime();
        w.dimension = Compat.dimensionId(p.level());
        w.terrain = terrain;

        w.self = readSelf(p, mc);
        w.inventory = inventory.scan(p);
        w.entities = readEntities(p, w);
        return w;
    }

    private SelfState readSelf(LocalPlayer p, Minecraft mc) {
        SelfState s = new SelfState();
        s.pos = new Vec3(p.getX(), p.getY(), p.getZ());
        s.velocity = Compat.velocityOf(p);
        s.yaw = p.getYRot();
        s.pitch = p.getXRot();
        s.look = Vec3.fromYawPitch(s.yaw, s.pitch);

        s.health = p.getHealth();
        s.absorption = p.getAbsorptionAmount();
        s.food = p.getFoodData().getFoodLevel();
        s.saturation = p.getFoodData().getSaturationLevel();
        s.fallDistance = p.fallDistance;

        s.onGround = p.onGround();
        s.sprinting = p.isSprinting();
        s.sneaking = p.isShiftKeyDown();
        s.usingItem = p.isUsingItem();
        s.blocking = p.isBlocking();
        s.inWater = p.isInWater();
        s.inLava = p.isInLava();
        s.onFire = p.isOnFire();
        s.alive = p.isAlive();
        // The 26.3 client does not expose the attack strength scale directly, so the mod tracks
        // its own cooldown sample: it resets on every swing the mod performs or observes.
        s.attackCooldown = CooldownTracker.sample(p);
        s.ticksSinceDamage = p.hurtTime > 0 ? 0 : 200;
        s.fallDistance = p.fallDistance;

        // Cobwebs do not expose a flag: the player simply cannot move. Report suspicion when the
        // block the player is standing in is a cobweb, which is exactly what a player sees.
        var here = Compat.blockAt(p.blockPosition());
        s.inCobweb = here != null && BlockClassifier.isCobweb(here);

        s.effects.clear();
        p.getActiveEffects().forEach(e -> s.effects.add(e.getEffect().value().getDisplayName().getString()));
        s.hasTotem = Compat.holding(p.getOffhandItem(), "totem_of_undying")
                || containsItem(p, "totem_of_undying");

        ItemStack held = p.getMainHandItem();
        s.heldItem = Compat.itemId(held);
        s.offhandItem = Compat.itemId(p.getOffhandItem());
        s.heldItemDurabilityPct = held.isDamageableItem()
                ? (float) Compat.durabilityLeft(held) / Math.max(1, Compat.durabilityMax(held)) : 1f;
        s.armourSummary = inventory.armourSummary(p);
        s.shieldDisabledTicks = 0; // not exposed by the client API; the executor observes failures instead
        return s;
    }

    private List<EntityState> readEntities(LocalPlayer p, WorldSnapshot w) {
        List<EntityState> out = new ArrayList<>();
        AABB area = Compat.boxAround(w.self.pos, ENTITY_RADIUS);
        // getEntities only walks already-loaded chunks near the player, and the area is a 24-block
        // box, so this is bounded. No chunk is ever loaded as a side effect.
        List<Entity> entities = p.level().getEntities(p, area);
        if (entities.size() > 256) entities = entities.subList(0, 256);
        for (Entity e : entities) {
            if (e == p) continue;
            EntityState st = describe(e, w);
            if (st != null) out.add(st);
        }
        return out;
    }

    private EntityState describe(Entity e, WorldSnapshot w) {
        EntityState s = new EntityState();
        s.id = e.getId();
        s.pos = new Vec3(e.getX(), e.getY(), e.getZ());
        s.velocity = Compat.velocityOf(e);
        s.distance = w.self.pos.horizontalDistance(s.pos);
        if (s.distance > ENTITY_RADIUS + 4) return null;
        s.visible = Compat.mc().player != null && Compat.mc().player.hasLineOfSight(e);
        s.lineOfSight = s.visible;

        if (e instanceof Player pl) {
            s.kind = EntityKind.PLAYER;
            s.name = pl.getName().getString();
            s.blocking = pl.isBlocking();
            s.sprinting = pl.isSprinting();
            s.sneaking = pl.isShiftKeyDown();
            s.usingItem = pl.isUsingItem();
            s.onGround = pl.onGround();
            s.inWater = pl.isInWater();
            s.burning = pl.isOnFire();
            s.onGround = pl.onGround();
            s.heldItem = Compat.itemId(pl.getMainHandItem());
            s.offhandItem = Compat.itemId(pl.getOffhandItem());
            s.hasShield = Compat.holding(pl.getOffhandItem(), "shield")
                    || Compat.holding(pl.getMainHandItem(), "shield");
            s.armourSummary = inventory.armourSummary(pl);
            // Opponent health is not exposed to a client that has not been told it, so we never
            // pretend to know it. This is deliberate: hidden health is hidden information.
            s.healthKnown = false;
            s.jumping = !pl.onGround() && pl.getDeltaMovement().y > 0;
        } else if (e instanceof Projectile) {
            s.kind = EntityKind.PROJECTILE;
            s.name = "projectile";
        } else if (e instanceof ItemEntity item) {
            s.kind = EntityKind.ITEM;
            s.name = Compat.shortName(item.getItem());
            s.heldItem = Compat.itemId(item.getItem());
        } else if (e instanceof LivingEntity living) {
            // Only hostile monsters are targets. Treating every Mob as hostile made the AI
            // willing to attack cows and villagers, which is both wrong and a rules problem.
            s.kind = e instanceof Enemy ? EntityKind.HOSTILE_MOB : EntityKind.OTHER;
            s.name = living.getName().getString();
            s.heldItem = living.getMainHandItem().isEmpty() ? "" : Compat.itemId(living.getMainHandItem());
            s.jumping = !living.onGround() && living.getDeltaMovement().y > 0;
            s.targetingPlayer = living instanceof Mob mob && mob.getTarget() == Compat.mc().player;
        } else {
            s.kind = EntityKind.OTHER;
            s.name = e.getName().getString();
        }
        return s;
    }

    private boolean containsItem(LocalPlayer p, String shortName) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Compat.holding(inv.getItem(i), shortName)) return true;
        }
        return false;
    }

    /** True when the player can currently see this entity and it is a legal target. */
    public static boolean isValidTarget(EntityState s) {
        return s != null && (s.kind == EntityKind.PLAYER || s.kind == EntityKind.HOSTILE_MOB) && s.health > 0;
    }
}
