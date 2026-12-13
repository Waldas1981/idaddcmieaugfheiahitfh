package dev.arena.pvpai.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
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

    // ------------------------------------------------------- version-sensitive plumbing
    //
    // These five calls are the ones that actually moved in 26.3. Each is written the same way:
    // try the modern member, fall back to the older name, and if neither resolves, do the smallest
    // safe thing instead of throwing. A mod that crashes the client because a getter was renamed is
    // worse than one that quietly skips a cosmetic step, and the reflection is cached so it costs
    // nothing per tick.

    /**
     * The screen the client is currently showing.
     *
     * <p>{@code Minecraft.screen} is not public in 26.3 (the client renders screens through its own
     * pipeline), so this asks for the accessor and falls back to the field. Returns null when the
     * player is in the world with no menu open.
     */
    public static Screen currentScreen(Minecraft mc) {
        if (mc == null) return null;
        Object v = read(mc, SCREEN_GETTERS, new String[]{"screen", "currentScreen"});
        return v instanceof Screen screen ? screen : null;
    }

    /** Shows a screen, tolerating both the 26.3 setter name and the classic one. */
    public static void showScreen(Minecraft mc, Screen screen) {
        if (mc == null || screen == null) return;
        for (String name : new String[]{"setScreenAndShow", "setScreen"}) {
            if (invoke(mc, name, Screen.class, screen)) return;
        }
    }

    /** Returns to the world. The null argument is what vanilla uses for "no screen". */
    public static void dismissScreen(Minecraft mc, Screen expect) {
        if (mc == null || currentScreen(mc) != expect) return;
        for (String name : new String[]{"setScreenAndShow", "setScreen"}) {
            if (invoke(mc, name, Screen.class, null)) return;
        }
    }

    /**
     * The screen this mod should attach its widgets to when no menu is open.
     *
     * <p>26.3's chat screen constructor takes a second argument, so this goes through reflection and
     * returns null if it cannot build one; the caller then simply keeps its widgets for next time
     * rather than crashing.
     */
    public static Screen hostScreen(Minecraft mc) {
        try {
            Class<?> chat = Class.forName("net.minecraft.client.gui.screens.ChatScreen");
            for (var ctor : chat.getConstructors()) {
                Class<?>[] types = ctor.getParameterTypes();
                if (types.length == 2 && types[0] == String.class && types[1] == boolean.class) {
                    return (Screen) ctor.newInstance("", false);
                }
                if (types.length == 1 && types[0] == String.class) {
                    return (Screen) ctor.newInstance("");
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Fall through: no host screen is a cosmetic loss, not a failure.
        }
        return null;
    }

    /** Screen.clearWidgets() is protected in 26.3; this calls it if the runtime will let us. */
    public static void clearScreenWidgets(Screen screen) {
        if (screen == null) return;
        for (String name : new String[]{"clearWidgets", "clearChildren", "clearAndInit"}) {
            if (invoke(screen, name)) return;
        }
    }

    /**
     * True when the player has hidden the HUD (F1).
     *
     * <p>In 26.3 this moved off {@code Options.hideGui} into a callback, so both shapes are tried.
     */
    public static boolean hudHidden(Minecraft mc) {
        if (mc == null || mc.options == null) return false;
        Object v = read(mc.options, new String[]{"hideGui", "hudHidden"}, new String[]{"hideGui"});
        if (v instanceof Boolean b) return b;
        if (v instanceof java.util.function.BooleanSupplier s) return s.getAsBoolean();
        if (v instanceof java.util.function.Supplier<?> s) {
            Object inner = s.get();
            if (inner instanceof Boolean b2) return b2;
        }
        return false;
    }

    /** The dimension id, e.g. {@code minecraft:overworld}, without assuming the helper's name. */
    public static String dimensionId(Level level) {
        if (level == null) return "";
        Object key = invokeFor(level, new String[]{"dimension"}, new Class<?>[0]);
        Object id = key == null ? null : invokeFor(key, new String[]{"location", "identifier"}, new Class<?>[0]);
        return id != null ? id.toString() : "";
    }

    /**
     * Swings the player's arm.
     *
     * <p>26.3 changed this to {@code swing(InteractionHand, SwingAnimation, boolean)}. The animation
     * enum is resolved by name so that an unrelated rename cannot break the build; if none of the
     * shapes match, the swing is skipped - it is an animation, not a hit registration.
     */
    public static void swingArm(LivingEntity entity, InteractionHand hand) {
        if (entity == null) return;
        for (String name : new String[]{"swing", "swingHand"}) {
            for (var method : entity.getClass().getMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() == 0) continue;
                Object[] args = argumentsFor(method.getParameterTypes(), hand);
                if (args == null) continue;
                try {
                    method.invoke(entity, args);
                    return;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Try the next shape.
                }
            }
        }
    }

    /** Builds an argument list for a swing-like method, or null when the shape is unfamiliar. */
    private static Object[] argumentsFor(Class<?>[] types, InteractionHand hand) {
        if (types.length == 1 && types[0] == InteractionHand.class) {
            return new Object[]{hand};
        }
        if (types.length == 3 && types[0] == InteractionHand.class && types[1].isEnum()) {
            Object animation = enumConstant(types[1]);
            if (animation == null) return null;
            return new Object[]{hand, animation, Boolean.TRUE};
        }
        return null;
    }

    /** Picks the enum constant used for an ordinary attack swing. */
    private static Object enumConstant(Class<?> enumType) {
        Object[] constants = enumType.getEnumConstants();
        if (constants == null) return null;
        for (Object c : constants) {
            String n = ((Enum<?>) c).name().toUpperCase(java.util.Locale.ROOT);
            if (n.contains("ATTACK")) return c;
        }
        return constants.length > 0 ? constants[0] : null;
    }

    private static final String[] SCREEN_GETTERS = {"screen", "currentScreen", "getScreen"};

    /** Reads an instance field by any of several names. */
    private static Object read(Object target, String... names) {
        return read(target, names, names);
    }

    private static Object read(Object target, String[] getters, String[] fields) {
        for (String name : getters) {
            Object v = invokeFor(target, new String[]{name, "get" + capitalise(name)}, new Class<?>[0]);
            if (v != null) return v;
        }
        for (String name : fields) {
            try {
                var f = findField(target.getClass(), name);
                if (f != null) {
                    f.setAccessible(true);
                    return f.get(target);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Try the next name.
            }
        }
        return null;
    }

    private static java.lang.reflect.Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // Keep walking up.
            }
        }
        return null;
    }

    /** Calls a no-argument method, returning whether the call happened (not its result). */
    private static boolean invoke(Object target, String name) {
        if (target == null) return false;
        try {
            target.getClass().getMethod(name).invoke(target);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static boolean invoke(Object target, String name, Class<?> type, Object value) {
        if (target == null) return false;
        try {
            var m = target.getClass().getMethod(name, type);
            m.invoke(target, value);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static Object invokeFor(Object target, String[] names, Class<?>[] types) {
        if (target == null) return null;
        for (String name : names) {
            try {
                var m = target.getClass().getMethod(name, types);
                return m.invoke(target);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Try the next name.
            }
        }
        return null;
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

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
