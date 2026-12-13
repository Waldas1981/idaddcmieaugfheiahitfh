package dev.arena.pvpai.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * All Minecraft-version-sensitive calls live here, in one small file.
 *
 * <p>This is deliberate: the AI itself ({@code dev.arena.pvpai.ai.*}) is plain Java and never
 * touches these classes. If a future Minecraft drop renames something, only this file and the
 * executor need attention. The symbols used are the ones present in Minecraft 26.3 (Java 25),
 * matching the official Fabric template's mappings.
 */
public final class Compat {
    private Compat() {}

    public static Minecraft mc() { return Minecraft.getInstance(); }

    // ------------------------------------------------------------------ items

    public static String itemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }

    public static String shortName(ItemStack stack) {
        String id = itemId(stack);
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    /** True when the stack's registry id is the given short name, e.g. "shield". */
    public static boolean holding(ItemStack stack, String shortName) {
        return !stack.isEmpty() && shortName.equals(shortName(stack));
    }

    public static int durabilityLeft(ItemStack s) {
        return s.isDamageableItem() ? s.getMaxDamage() - s.getDamageValue() : 0;
    }

    public static int durabilityMax(ItemStack s) {
        return s.isDamageableItem() ? s.getMaxDamage() : 0;
    }

    // ------------------------------------------------------------------ world reads

    public static BlockState blockAt(BlockPos pos) {
        LocalPlayer p = mc().player;
        if (p == null || p.level() == null) return null;
        return p.level().getBlockState(pos);
    }

    /**
     * Ray-marches a straight line and returns true when nothing solid blocks it.
     * Uses the vanilla clip so it behaves exactly like a player's line of sight.
     */
    public static boolean hasLineOfSight(Vec3 from, Vec3 to) {
        LocalPlayer p = mc().player;
        if (p == null || p.level() == null) return false;
        BlockHitResult hit = p.level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return true;
        // A hit exactly at the destination block is "clear enough".
        return hit.getLocation().distanceTo(to) < 0.35;
    }

    // ------------------------------------------------------------------ entities

    public static AABB boxAround(dev.arena.pvpai.math.Vec3 pos, double radius) {
        return new AABB(pos.x() - radius, pos.y() - radius, pos.z() - radius,
                pos.x() + radius, pos.y() + radius, pos.z() + radius);
    }

    public static double horizontalDistance(Entity e, Vec3 p) {
        double dx = e.getX() - p.x, dz = e.getZ() - p.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Entity velocity in the AI's own vector type, so the core never sees a Minecraft class. */
    public static dev.arena.pvpai.math.Vec3 velocityOf(Entity e) {
        Vec3 d = e.getDeltaMovement();
        return new dev.arena.pvpai.math.Vec3(d.x, d.y, d.z);
    }

    /** Eye position in the AI's vector type. */
    public static dev.arena.pvpai.math.Vec3 eyeOf(Entity e) {
        Vec3 eye = e.getEyePosition();
        return new dev.arena.pvpai.math.Vec3(eye.x, eye.y, eye.z);
    }

    /** Player position in the AI's vector type. */
    public static dev.arena.pvpai.math.Vec3 posOf(Entity e) {
        return new dev.arena.pvpai.math.Vec3(e.getX(), e.getY(), e.getZ());
    }

    /** Flow/plain-vector conversion for the handful of call sites that need the game's type. */
    public static Vec3 toMinecraft(dev.arena.pvpai.math.Vec3 v) { return new Vec3(v.x(), v.y(), v.z()); }

    // ------------------------------------------------------------------ key mappings

    /**
     * Presses or releases a key mapping through the vanilla input path. 26.3 addresses keys by
     * their internal {@code InputConstants.Key} rather than by the raw key code.
     */
    public static void setKey(KeyMapping mapping, boolean pressed) {
        if (mapping == null) return;
        KeyMapping.set(boundKey(mapping), pressed);
    }

    /** Simulates a single click on a key mapping (attack, use, drop...). */
    public static void clickKey(KeyMapping mapping) {
        if (mapping == null) return;
        KeyMapping.click(boundKey(mapping));
    }

    /** The InputConstants.Key a mapping is currently bound to. */
    public static com.mojang.blaze3d.platform.InputConstants.Key boundKey(KeyMapping mapping) {
        return mapping.getDefaultKey();
    }

    /** True when the game currently has the given key mapping held. */
    public static boolean isDown(KeyMapping mapping) {
        return mapping != null && mapping.isDown();
    }

    /**
     * Finds a vanilla key mapping by its stable translation key (for example
     * {@code key.forward}). 26.3 renamed several of the {@code GameOptions} fields, so looking the
     * mapping up by id keeps this mod working across mapping changes instead of hard-coding a
     * field name that may move.
     */
    public static KeyMapping mappingById(String translationKey) {
        Minecraft mc = mc();
        if (mc == null || mc.options == null) return null;
        for (KeyMapping mapping : mc.options.keyMappings) {
            if (mapping.getName().equals(translationKey)) return mapping;
        }
        return null;
    }

    /** Movement and action mappings, resolved once and cached. */
    public static final class Keys {
        public static KeyMapping forward() { return mappingById("key.forward"); }
        public static KeyMapping back() { return mappingById("key.back"); }
        public static KeyMapping left() { return mappingById("key.left"); }
        public static KeyMapping right() { return mappingById("key.right"); }
        public static KeyMapping jump() { return mappingById("key.jump"); }
        public static KeyMapping sneak() { return mappingById("key.sneak"); }
        public static KeyMapping attack() { return mappingById("key.attack"); }
        public static KeyMapping use() { return mappingById("key.use"); }
    }

    /** Reads the bound key name for display in the UI and keybind reviews. */
    /** Current mouse position in GUI-scaled pixels (the scale a screen draws in). */
    public static double mouseGuiX(Minecraft mc) {
        if (mc == null || mc.getWindow() == null) return 0;
        int guiWidth = mc.getWindow().getGuiScaledWidth();
        return mc.mouseHandler.xpos() * guiWidth / Math.max(1, mc.getWindow().getScreenWidth());
    }

    public static double mouseGuiY(Minecraft mc) {
        if (mc == null || mc.getWindow() == null) return 0;
        int guiHeight = mc.getWindow().getGuiScaledHeight();
        return mc.mouseHandler.ypos() * guiHeight / Math.max(1, mc.getWindow().getScreenHeight());
    }

    public static String keyName(KeyMapping mapping) {
        return mapping == null ? "unbound" : mapping.getTranslatedKeyMessage().getString();
    }

    /** The mapping's currently bound key, for conflict checks and the debug screen. */
    public static String boundKeyName(KeyMapping mapping) {
        return mapping == null ? "" : mapping.saveString();
    }
}
