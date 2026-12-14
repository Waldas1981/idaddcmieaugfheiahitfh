package dev.arena.pvpai.client;

import dev.arena.pvpai.ai.AiEngine;
import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.ai.Goal;
import dev.arena.pvpai.ai.InputSequencer;
import dev.arena.pvpai.ai.PlacementController;
import dev.arena.pvpai.ai.Intent;
import dev.arena.pvpai.client.ui.HudOverlay;
import dev.arena.pvpai.client.ui.ScreenRegistry;
import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.learning.DemonstrationRecorder;
import dev.arena.pvpai.learning.ImitationModel;
import dev.arena.pvpai.log.ActivityLog;
import dev.arena.pvpai.metrics.SessionStats;
import dev.arena.pvpai.safety.SafetyController;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import dev.arena.pvpai.client.ui.PvpAiScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;

/**
 * Client entry point and the single owner of the AI's runtime state.
 *
 * <p>Order of operations per client tick:
 * <ol>
 *   <li>Safety checks (screen open, death, disconnect, server warning).</li>
 *   <li>If running: observe, decide, then apply through the {@link InputSequencer}.</li>
 *   <li>If not running: do nothing at all - no inputs are touched.</li>
 * </ol>
 */
public final class PvpAiClient implements ClientModInitializer {

    public static final String MOD_ID = "pvpai";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static PvpAiClient instance;

    private final ActivityLog activity = new ActivityLog(200);
    private final SessionStats stats = new SessionStats();
    private final SafetyController safety = new SafetyController();
    private final InputSequencer sequencer = new InputSequencer();
    private final ActionExecutor executor = new ActionExecutor();
    private final WorldObserver observer = new WorldObserver();
    private final ActionVerifier verifier = new ActionVerifier();
    private final TickHistory history = new TickHistory(1200);

    private AiEngine engine;
    private DemonstrationRecorder recorder;
    private ImitationModel model;
    private String lastDimension = "";
    private long tick;
    private WorldSnapshot lastWorld;
    private Decision lastDecision;
    private float healthAtLastTick = 20f;
    private int screenOpenTicks;

    @Override
    public void onInitializeClient() {
        instance = this;
        ConfigManager.load();
        KeyBinds.register();
        HudOverlay.register();

        PvpConfig cfg = ConfigManager.get();
        activity.setMaxLines(cfg.logging.maxLines);
        engine = new AiEngine(cfg, activity, System.nanoTime());
        activity.setSink(entry -> {
            if (ConfigManager.get().logging.verbose) LOGGER.info(entry.formatted());
        });
        Path dataDir = FabricLoader.getInstance().getGameDir().resolve("pvpai");
        recorder = new DemonstrationRecorder(dataDir.resolve("demos"));
        model = new ImitationModel(1234);
        Path modelPath = FabricLoader.getInstance().getGameDir().resolve(cfg.learning.modelFile);
        if (model.load(modelPath)) activity.info("Loaded imitation model from " + modelPath);

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        // If the client closes the panel by any route other than this mod's close button (Escape
        // handled by vanilla, a resize, leaving the world), the registry must stop believing its
        // screen is still open or the next open would be a no-op.
        // Every screen the client shows, vanilla ones included, is tracked here through the real
        // Fabric screen lifecycle: AFTER_INIT tells us what is up, and per-screen remove() tells us
        // when it is gone. That is how "open screen" is known exactly instead of guessed from the
        // mouse-grab heuristic, and how chat can be distinguished from the world.
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            Compat.trackScreen(screen);
            ScreenEvents.remove(screen).register(Compat::untrackScreen);

            // Emergency stop and the menu key must keep working while chat is open, and a key
            // mapping's consumeClick() does NOT fire while any screen is up. Intercept those two
            // keys before the chat screen filters them, so typing is otherwise untouched.
            ScreenKeyboardEvents.beforeKeyPress(screen).register((s, event) -> {
                // Only the emergency stop is taken over while another screen is up. The menu key
                // (`[`) is a normal character in chat and must stay typeable there; when the
                // panel itself is open it handles `[` in its own keyPressed.
                if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
                    if (KeyBinds.emergencyStop != null && KeyBinds.emergencyStop.matches(event)) {
                        emergencyStop("Emergency stop key pressed (chat was open)");
                    }
                }
            });
        });
        ScreenRegistry.register();
        activity.info("PvP AI ready. Press " + Compat.keyName(KeyBinds.openMenu) + " to open the menu.");
    }

    public static PvpAiClient get() { return instance; }

    // ------------------------------------------------------------------ tick

    private void onTick(Minecraft mc) {
        tick++;
        activity.setTick(tick);
        // Drop the block cache once per tick. Bounded and fresh: a stale block from last tick is
        // fine for a decision, a map that grows without limit is not.
        observer.invalidateTerrain();
        PvpConfig cfg = ConfigManager.get();

        // ---- keybinds are polled whether or not the AI runs ----------------------------
        handleKeybinds(mc);

        if (mc.player == null || mc.level == null) {
            if (isRunning()) stop("Left the world");
            lastWorld = null;
            return;
        }

        // ---- safety --------------------------------------------------------------------
        // The dashboard is a screen this mod owns, and the AI is meant to keep running while it is
        // open. Any *other* screen means the player is in a menu, which stops the AI by default.
        boolean screenOpen = Compat.foreignScreenOpen(mc);
        if (screenOpen) screenOpenTicks++; else screenOpenTicks = 0;
        String dimension = Compat.dimensionId(mc.level);
        if (isRunning() && cfg.safety.stopOnDimensionChange && !lastDimension.isEmpty()
                && !lastDimension.equals(dimension)) {
            stop("Dimension changed");
        }
        lastDimension = dimension;

        var reason = safety.check(cfg, true, mc.player.isAlive(), screenOpenTicks > 2, dimension, List.of());
        if (reason != null) {
            stop(reason.message);
            return;
        }

        // --- manual dashboard actions ---------------------------------------------------
        // These are the dashboard's Travel / Heal / Place buttons. They MUST run before the
        // "is the AI running?" gate above: that gate returns early when the AI is idle, so
        // putting this after it made every action button a no-op unless Start had been pressed -
        // "clicked, nothing happened" exactly.
        tickOneShot(mc);

        // While the AI is not acting, still refresh the snapshot a few times a second so the
        // dashboard shows the player's real health, target and inventory instead of nothing at all
        // before Start has been pressed.
        if (!isRunning() && tick % 5 == 0) {
            try {
                lastWorld = observer.read();
            } catch (Throwable t) {
                LOGGER.debug("Idle snapshot refresh failed", t);
            }
        }

        // Paused is armed-but-idle: no observation, no decision, and crucially no input.
        if (safety.isPaused()) {
            executor.releaseAll(mc);
            if (lastWorld != null) lastWorld.tickIndex++;
            return;
        }

        if (!isRunning()) {
            if (lastWorld != null) lastWorld.tickIndex++;
            return;
        }

        // ---- observe -------------------------------------------------------------------
        CooldownTracker.tick((int) (tick % Integer.MAX_VALUE),
                Compat.itemId(mc.player.getMainHandItem()));
        WorldSnapshot world;
        try {
            world = observer.read();
        } catch (Throwable t) {
            // A broken observer means the AI is blind. Acting while blind is worse than stopping.
            LOGGER.error("Observation failed", t);
            emergencyStop("Internal error while reading the world");
            return;
        }
        lastWorld = world;
        String verifyMsg = verifier.check(world, engine == null ? null : engine.plan());
        if (verifyMsg != null) {
            activity.warn("Action check: " + verifyMsg);
        }
        stats.ticks++;
        float dmgTaken = Math.max(0, healthAtLastTick - world.self.health);
        stats.damageTaken += dmgTaken;
        healthAtLastTick = world.self.health;

        // ---- decide --------------------------------------------------------------------
        Decision d;
        try {
            d = engine.tick(world);
        } catch (Throwable t) {
            LOGGER.error("Decision cycle failed", t);
            emergencyStop("Internal error: " + t.getClass().getSimpleName());
            return;
        }
        lastDecision = d;
        history.push(tick, d, world.self.health, engine.placement().blocksUsed());

        if (d.target != null) executor.setTargetEntity(d.target.id);
        if (d.warnings.size() > 0) activity.warn(d.warnings.get(0));

        // ---- act -----------------------------------------------------------------------
        Intent wanted = d.intent;
        // `var` cannot be used for a deferred assignment, and a raw `final var` here silently
        // degraded to Object, which then broke every applied.intent() call below.
        final InputSequencer.Applied applied;
        try {
            applied = sequencer.push(wanted, tick);
        } catch (Throwable t) {
            LOGGER.error("Input sequencing failed", t);
            emergencyStop("Internal error while applying input");
            return;
        }
        if (applied.intent().attack) {
            // Our own sample of the vanilla cooldown says how long the next swing must wait.
            float cd = world.self.attackCooldown;
            executor.setCooldownWait(cd >= 0.92f ? 0 : (int) Math.ceil((0.92f - cd) / 0.2f));
        }
        if (applied.intent().attack) CooldownTracker.onSwing(tick);
        executor.apply(applied.intent(), mc);
        verifier.expect(applied.intent(), world);

        // ---- learning ------------------------------------------------------------------
        if (cfg.learning.recordDemonstrations && recorder.recording() && world.tickIndex % 2 == 0) {
            recorder.record(world, d.target, new double[]{
                    applied.intent().move.x(), applied.intent().move.z(),
                    applied.intent().sprint ? 1 : 0, applied.intent().jump ? 1 : 0,
                    applied.intent().attack ? 1 : 0, applied.intent().useItem ? 1 : 0,
                    applied.intent().blocking ? 1 : 0, applied.intent().switchToKeyword != null ? 1 : 0
            });
        }

        if (world.self.health <= 0) stats.deaths++;
        if (d.goal == Goal.ATTACK && applied.intent().attack) stats.swings++;
    }

    /**
     * Key handling is split out because it is the one place where a mapping press must be
     * consumed exactly once per tick. If the mapping API changes, only this method changes.
     */
    private void handleKeybinds(Minecraft mc) {
        if (KeyBinds.openMenu != null && KeyBinds.openMenu.consumeClick()) {
            // The same key closes the panel: pressing the menu key twice used to leave the second
            // press with nothing to do, which feels like the key is broken.
            if (ScreenRegistry.isOpen()) ScreenRegistry.close();
            else ScreenRegistry.openDashboard();
        }
        if (KeyBinds.emergencyStop != null && KeyBinds.emergencyStop.consumeClick()) {
            emergencyStop("Emergency stop key pressed");
        }
        if (KeyBinds.toggleAi != null && KeyBinds.toggleAi.consumeClick()) {
            if (isRunning()) stop("Stopped by the toggle key"); else start();
        }
        if (KeyBinds.showOverlay != null && KeyBinds.showOverlay.consumeClick()) {
            toggleOverlay();
        }
    }

    // ------------------------------------------------------------------ lifecycle

    public boolean start() {
        PvpConfig cfg = ConfigManager.get();
        if (!safety.canStart(cfg)) {
            activity.warn("Cannot start: " + safety.lastStopMessage());
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            activity.warn("Cannot start: not in a world");
            return false;
        }
        cfg.general.running = true;
        safety.start();
        engine = new AiEngine(cfg, activity, System.nanoTime());
        sequencer.configure(cfg.general.reactionDelayMs / 50, cfg.general.humanisationJitterTicks);
        stats.reset();
        healthAtLastTick = mc.player.getHealth();
        activity.action("AI started");
        if (cfg.learning.recordDemonstrations && cfg.learning.recordingConsent) {
            recorder.giveConsent(true);
            recorder.start(String.valueOf(System.currentTimeMillis()));
        }
        return true;
    }

    public void stop(String why) {
        PvpConfig cfg = ConfigManager.get();
        cfg.general.running = false;
        safety.stop(SafetyController.StopReason.USER_STOP);
        executor.releaseAll(Minecraft.getInstance());
        sequencer.releaseAll();
        if (recorder.recording()) recorder.stop();
        activity.action("AI stopped: " + why);
    }

    /** Emergency stop: releases everything first, then reports. Order matters. */
    public void emergencyStop(String why) {
        PvpConfig cfg = ConfigManager.get();
        cfg.general.running = false;
        safety.stop(SafetyController.StopReason.USER_EMERGENCY_STOP);
        Intent released = sequencer.releaseAll();
        Minecraft mc = Minecraft.getInstance();
        executor.apply(released, mc);
        executor.releaseAll(mc);
        if (recorder.recording()) recorder.stop();
        stats.emergencyStops++;
        activity.error("EMERGENCY STOP: " + why);
        LOGGER.warn("Emergency stop: {}", why);
    }

    public boolean isRunning() { return safety.isRunning() && ConfigManager.get().general.running; }

    /**
     * Opens the dashboard. The host is always a vanilla screen (26.3 asks mods not to subclass
     * Screen); the mod's surface is attached to it and the AI keeps running underneath.
     */
    public void openMenu() {
        ScreenRegistry.openDashboard();
    }

    public void openSettings() {
        ScreenRegistry.openSettings();
    }

    // ------------------------------------------------------------------ accessors for the UI

    /** Logs a warning through the mod's logger; used by the UI when a platform call fails. */
    public static void loggerWarn(String message) {
        LOGGER.warn(message);
    }

    /** Logs UI lifecycle events, so a panel that never appears leaves a trace to read. */
    public static void loggerInfo(String message) {
        LOGGER.info(message);
    }

    // ------------------------------------------------------------ one-shot actions
    //
    // These are what the dashboard's action buttons call. Each one performs a real step through the
    // same input path the AI uses; none of them simply sets a flag and redraws, which would be a
    // button that lies.

    /**
     * Walks toward the nearest hostile for a short burst.
     *
     * <p>Bounded on purpose: a "go to the enemy" button that kept walking after you closed the panel
     * would be a trap. It moves for {@link #ONE_SHOT_TICKS} ticks and then stops on its own.
     */
    public boolean requestApproach() {
        WorldSnapshot world = lastWorld;
        if (world == null || mc().player == null) {
            activity.warn("Travel: no world snapshot yet - start the AI first");
            return false;
        }
        EntityState target = nearestHostile(world);
        if (target == null) {
            activity.warn("Travel: no target visible");
            return false;
        }
        oneShot = OneShot.APPROACH;
        oneShotTicks = ONE_SHOT_TICKS;
        oneShotTarget = target.id;
        activity.action("Travel: moving toward " + target.name);
        return true;
    }

    /** Reads the inventory and reports what it found. Real work: it refreshes the snapshot. */
    public boolean requestScan() {
        try {
            WorldSnapshot world = observer.read();
            lastWorld = world;
            activity.action("Inventory: " + world.inventory.totalBlocks() + " blocks, healing "
                    + (world.inventory.hasHealing() ? "yes" : "no") + ", shield "
                    + (world.inventory.hasShield() ? "yes" : "no"));
            return true;
        } catch (Throwable t) {
            LOGGER.error("Inventory scan failed", t);
            activity.error("Inventory scan failed: " + t.getClass().getSimpleName());
            return false;
        }
    }

    /** Uses a healing item now, through the same hotbar + use path the AI uses. */
    public boolean requestHeal() {
        if (mc().player == null) {
            activity.warn("Heal: not in a world");
            return false;
        }
        if (lastWorld == null || !lastWorld.inventory.hasHealing()) {
            activity.warn("Heal: no healing item in the inventory");
            return false;
        }
        oneShot = OneShot.HEAL;
        oneShotTicks = 8;
        activity.action("Heal: using a healing item");
        return true;
    }

    /** Places one block, using the placement controller's own choice of spot. */
    public boolean requestPlacement() {
        if (lastWorld == null || engine == null) {
            activity.warn("Placement: start the AI first so it can see the world");
            return false;
        }
        if (!ConfigManager.get().server.blockPlacementAllowed) {
            activity.warn("Placement: this server profile disallows block placement");
            return false;
        }
        Decision d = lastDecision;
        if (d == null || d.intent.placeAt == null) {
            activity.warn("Placement: the AI has no spot it wants to place at right now");
            return false;
        }
        oneShot = OneShot.PLACE;
        oneShotTicks = 6;
        activity.action("Placement: placing " + d.intent.placeItem);
        return true;
    }

    /** Runs the manual actions while they are armed. Called from the tick before the engine runs. */
    private void tickOneShot(Minecraft mc) {
        if (oneShot == OneShot.NONE) return;
        if (oneShotTicks-- <= 0) {
            oneShot = OneShot.NONE;
            executor.releaseAll(mc);
            return;
        }
        try {
            switch (oneShot) {
                case APPROACH -> {
                    Intent i = new Intent();
                    i.goal = Goal.ATTACK;
                    i.sprint = true;
                    WorldSnapshot w = lastWorld;
                    if (w != null) {
                        EntityState t = nearestHostile(w);
                        if (t == null) { oneShot = OneShot.NONE; executor.releaseAll(mc); return; }
                        double dx = t.pos.x() - w.self.pos.x();
                        double dz = t.pos.z() - w.self.pos.z();
                        double len = Math.sqrt(dx * dx + dz * dz);
                        if (len > 1e-6) i.move = new dev.arena.pvpai.math.Vec3(dx / len, 0, dz / len);
                        i.lookAt = t.pos;
                    }
                    executor.apply(i, mc);
                }
                case HEAL -> {
                    Intent i = new Intent();
                    i.goal = Goal.HEAL;
                    i.useItem = true;
                    executor.apply(i, mc);
                }
                case PLACE -> {
                    Intent i = new Intent();
                    i.goal = Goal.REPOSITION;
                    Intent fromDecision = lastDecision == null ? null : lastDecision.intent;
                    if (fromDecision != null) {
                        i.placeAt = fromDecision.placeAt;
                        i.placeItem = fromDecision.placeItem;
                        i.lookAt = fromDecision.placeAt;
                    }
                    executor.apply(i, mc);
                }
                default -> { }
            }
        } catch (Throwable t) {
            LOGGER.error("Manual action failed", t);
            activity.error("Manual action failed: " + t.getClass().getSimpleName());
            oneShot = OneShot.NONE;
            executor.releaseAll(mc);
        }
    }

    private static EntityState nearestHostile(WorldSnapshot world) {
        EntityState best = null;
        for (EntityState e : world.entities) {
            if (e.kind != EntityKind.PLAYER && e.kind != EntityKind.HOSTILE_MOB) continue;
            if (e.distance <= 0) continue;
            if (best == null || e.distance < best.distance) best = e;
        }
        return best;
    }

    private enum OneShot { NONE, APPROACH, HEAL, PLACE }

    private static final int ONE_SHOT_TICKS = 20;

    private OneShot oneShot = OneShot.NONE;
    private int oneShotTicks;
    private int oneShotTarget;

    private static Minecraft mc() { return Minecraft.getInstance(); }

    /**
     * True when the AI is armed. Distinct from {@link #isRunning()}, which also requires the
     * config's master switch - the dashboard uses this to decide what Start and Stop should do.
     */
    public boolean isArmed() { return safety.isRunning(); }

    /**
     * Why Start would be refused right now, or empty if it would be accepted.
     *
     * <p>Distinct from {@link #lastStopMessage()}: that reports the last stop, which may have been
     * a normal one, and showing it as if it were a blocker would be a lie. This asks the same
     * predicate Start uses.
     */
    public String startBlockedReason() {
        PvpConfig cfg = ConfigManager.get();
        if (safety.canStart(cfg)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) return "Not in a world";
            return "";
        }
        return safety.lastStopMessage();
    }

    /** The reason the AI last stopped, or empty when it has not. Never null. */
    public String lastStopMessage() { return safety.lastStopMessage(); }

    public ActivityLog log() { return activity; }
    public SessionStats stats() { return stats; }
    public SafetyController safety() { return safety; }
    public AiEngine engine() { return engine; }

    /** The current automatic plan, or null when Automatic Mode is off or the AI has not run. */
    public dev.arena.pvpai.ai.AutoPlan autoPlan() {
        return engine == null ? null : engine.plan();
    }
    public TickHistory history() { return history; }
    public WorldSnapshot lastWorld() { return lastWorld; }
    public Decision lastDecision() { return lastDecision; }
    public ActionExecutor executor() { return executor; }
    public DemonstrationRecorder recorder() { return recorder; }
    public ImitationModel model() { return model; }
    public PlacementController placement() { return engine == null ? null : engine.placement(); }
    public long ticks() { return tick; }
    /** The HUD overlay's visibility is the config setting itself, so the key, the button and the
     *  Settings page can never disagree about it. */
    public boolean overlayVisible() { return ConfigManager.get().general.showHud; }

    public void toggleOverlay() {
        PvpConfig cfg = ConfigManager.get();
        cfg.general.showHud = !cfg.general.showHud;
        ConfigManager.save();
    }

    public void reloadConfig() {
        ConfigManager.load();
        activity.setMaxLines(ConfigManager.get().logging.maxLines);
    }

    public void resetSession() {
        if (engine != null) engine.reset();
        stats.reset();
        history.clear();
        activity.action("Session reset");
    }
}
