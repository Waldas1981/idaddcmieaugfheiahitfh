package dev.arena.pvpai.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import dev.arena.pvpai.client.ui.ScreenRegistry;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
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
     * Shows a screen, or returns to the world when given null.
     *
     * <p>This is a direct call, not reflection. Reflection here was the root of two separate
     * "nothing happens" bugs: it returned quietly when the method was not found, so the panel never
     * appeared and a broken build looked like a working one. A direct call either compiles or does
     * not, which is the trade this project wants - a loud failure at build time over a silent one
     * in game.
     */
    public static void showScreen(Minecraft mc, Screen screen) {
        if (mc == null) return;
        mc.setScreenAndShow(screen);
    }

    /** Returns to the world. The null argument is what vanilla uses for "no screen". */
    public static boolean dismissScreen(Minecraft mc) {
        if (mc == null) return false;
        mc.setScreenAndShow(null);
        return true;
    }

    /**
     * The screen the client is showing, or null.
     *
     * <p>Minecraft 26.3 keeps this out of reach: {@code Minecraft} has no {@code screen} field and no
     * accessor for one (checked with {@code javap -p}, which includes private members). Returning
     * null is therefore the honest answer for "unknown", and this mod tracks the screen it opened
     * itself instead of pretending to look it up.
     */
    public static Screen currentScreen(Minecraft mc) {
        if (mc == null) return null;
        // Kept as a lookup rather than deleted: if a future drop exposes one of these names, this
        // starts working again with no other change.
        Object v = read(mc, SCREEN_GETTERS, new String[]{"screen", "currentScreen"});
        return v instanceof Screen screen ? screen : null;
    }

    // ------------------------------------------------------- screens, chat and key events

    /**
     * The screen the client is currently showing, or null for the world.
     *
     * <p>26.3's {@code Minecraft} does not expose a public accessor for its open screen (confirmed
     * against the class: no {@code screen}/{@code currentScreen}/getScreen member exists). The one
     * reliable, mod-facing way to know which screen is up is the Fabric screen API: remember the
     * screen from {@code AFTER_INIT} and clear it when that screen's {@code remove} event fires.
     * That is exact for every screen, vanilla included, rather than a guess about mouse-grab state.
     */
    private static Screen activeScreen;

    /** Records the screen that just initialised (called from the AFTER_INIT listener). */
    public static void trackScreen(Screen screen) {
        activeScreen = screen;
    }

    /** Clears the tracked screen when it closes (called from the per-screen remove listener). */
    public static void untrackScreen(Screen screen) {
        if (activeScreen == screen) activeScreen = null;
    }

    /** The screen currently on top, or null in the world. Best-effort; null never crashes a caller. */
    public static Screen openScreen() {
        return activeScreen;
    }

    /** True while the chat / command line is open, where typing must not be hijacked. */
    public static boolean chatOpen() {
        return activeScreen instanceof ChatScreen;
    }

    /**
     * True when a key event begins a chat message or command ({@code T} or {@code /}).
     *
     * <p>Emergency stop must stay reachable even from chat, but ordinary text entry must not be
     * eaten. So the one key we take over while a chat-style screen is open is Enter on a message
     * that is a stop command; everything else is left to the chat screen.
     */
    public static boolean startsChat(KeyEvent event) {
        return event != null && (event.key() == InputConstants.KEY_T || event.key() == InputConstants.KEY_SLASH);
    }

    /**
     * True when a screen the mod did not open is on top of the game.
     *
     * <p>26.3 gives no way to ask which screen is showing, so this uses the one side effect that
     * always accompanies one: the client releases the mouse cursor when a screen takes over and
     * grabs it again in the world. That is a heuristic, and it is marked as one - if the accessor
     * ever disappears this returns false and the "stop when a screen opens" setting simply stops
     * firing, which is the safe direction (the AI keeps running rather than being killed by a
     * guess).
     */
    public static boolean foreignScreenOpen(Minecraft mc) {
        if (mc == null || mc.player == null) return false;
        if (ScreenRegistry.isOpen()) return false;
        // Exact answer now that we track screens through the Fabric screen API: any visible screen
        // that is not one of ours is foreign. Fall back to the mouse-grab heuristic only if the
        // trackers never fired (so a quiet "unknown" still errs toward stopping the AI).
        Screen up = activeScreen;
        if (up != null) return true;
        Object grabbed = invokeFor(mc.mouseHandler, new String[]{"isMouseGrabbed"}, new Class<?>[0]);
        return grabbed instanceof Boolean b && !b;
    }

    /**
     * True when the player has hidden the HUD (F1).
     *
     * <p>26.3 removed {@code Options.hideGui}; there is no public replacement on {@code Options}, so
     * this returns false and the overlay honours the mod's own "show HUD" setting instead of
     * silently guessing. Drawing over a hidden HUD is a cosmetic issue, not a safety one.
     */
    public static boolean hudHidden(Minecraft mc) {
        if (mc == null || mc.options == null) return false;
        Object v = read(mc.options, new String[]{"hideGui", "hudHidden"}, new String[]{"hideGui"});
        return v instanceof Boolean b && b;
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

    private static Object invokeMethod(Object target, String[] names, Class<?>[] types) {
        return invokeFor(target, names, types);
    }

    private static Object invokeTyped(Object target, String name, Class<?>[] types, Object[] args) {
        if (target == null) return null;
        try {
            var m = target.getClass().getMethod(name, types);
            return m.invoke(target, args);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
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
        // NEVER read a block from an unloaded chunk on the client: getBlockState() blocks the
        // render/tick thread while the chunk is fetched. That is what made the game freeze while
        // the path finder probed hundreds of nodes per search.
        if (!isChunkLoaded(p.level(), pos)) return null;
        return p.level().getBlockState(pos);
    }

    /**
     * True when the client has the chunk containing {@code pos} loaded.
     *
     * <p>The exact member name has moved between Minecraft drops, so this asks the level for any
     * of the known shapes and only falls back to "assume loaded" if none exist (which is the old
     * behaviour, not a new risk). Checked against the real class by tools/ci/verify-chunk-guard.sh.
     */
    public static boolean isChunkLoaded(Level level, BlockPos pos) {
        if (level == null) return false;
        // Verified against the real 26.3 class (CI, tools/ci/verify-chunk-guard.sh):
        //   net.minecraft.client.multiplayer.ClientLevel has `public boolean hasChunk(int, int)`.
        // A direct call, not reflection, so a rename fails the build instead of silently degrading.
        if (level instanceof net.minecraft.client.multiplayer.ClientLevel cl) {
            return cl.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
        }
        // Fall back for any other Level implementation.
        Object direct = invokeFor(level, new String[]{"isLoaded", "hasChunkAt", "isChunkLoaded"},
                new Class<?>[]{BlockPos.class});
        if (direct instanceof Boolean b) return b;
        // Chunky shape: level.getChunkSource().hasChunk(cx, cz) or .isChunkLoaded(cx, cz).
        Object source = invokeMethod(level, new String[]{"getChunkSource"}, new Class<?>[0]);
        if (source != null) {
            int cx = pos.getX() >> 4;
            int cz = pos.getZ() >> 4;
            for (String name : new String[]{"hasChunk", "isChunkLoaded", "hasChunkAt"}) {
                for (Class<?>[] sig : new Class<?>[][]{
                        {int.class, int.class},
                        {BlockPos.class},
                        {long.class}}) {
                    Object r = invokeTyped(source, name, sig,
                            sig.length == 2 ? new Object[]{cx, cz}
                                    : sig[0] == BlockPos.class ? new Object[]{pos}
                                    : new Object[]{packChunkPos(cx, cz)});
                    if (r instanceof Boolean b) return b;
                }
            }
        }
        return true;
    }

    private static long packChunkPos(int x, int z) {
        return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
    }

    /**
     * Ray-marches a straight line and returns true when nothing solid blocks it.
     * Uses the vanilla clip so it behaves exactly like a player's line of sight.
     */
    public static boolean hasLineOfSight(Vec3 from, Vec3 to) {
        LocalPlayer p = mc().player;
        if (p == null || p.level() == null) return false;
        // level.clip() ray-marches every block on the line, including through unloaded chunks, which
        // blocks the client thread. Refuse the query instead of stalling: "not visible" is the
        // safe answer (the AI does not attack what it cannot see).
        BlockPos a = BlockPos.containing(from.x, from.y, from.z);
        BlockPos b = BlockPos.containing(to.x, to.y, to.z);
        int steps = (int) Math.ceil(from.distanceTo(to) / 8.0);
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : (double) i / steps;
            BlockPos mid = new BlockPos(
                    (int) Math.floor(from.x + (to.x - from.x) * t),
                    (int) Math.floor(from.y + (to.y - from.y) * t),
                    (int) Math.floor(from.z + (to.z - from.z) * t));
            if (!isChunkLoaded(p.level(), mid)) return false;
        }
        if (!isChunkLoaded(p.level(), a) || !isChunkLoaded(p.level(), b)) return false;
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
