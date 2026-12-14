package dev.arena.pvpai.dev;

import dev.arena.pvpai.ai.AiEngine;
import dev.arena.pvpai.ai.AutoPlan;
import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.ai.Goal;
import dev.arena.pvpai.ai.InputSequencer;
import dev.arena.pvpai.ai.Intent;
import dev.arena.pvpai.ai.MovementPlanner;
import dev.arena.pvpai.ai.OpponentModel;
import dev.arena.pvpai.config.Json;
import dev.arena.pvpai.config.KitRegistry;
import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.math.AngleMath;
import dev.arena.pvpai.math.Vec3;
import dev.arena.pvpai.learning.DemonstrationRecorder;
import dev.arena.pvpai.learning.ImitationModel;
import dev.arena.pvpai.log.ActivityLog;
import dev.arena.pvpai.metrics.SessionStats;
import dev.arena.pvpai.nav.PathFinder;
import dev.arena.pvpai.safety.SafetyController;

import java.util.ArrayList;
import java.util.List;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.ai.PlacementController;

/**
 * Dependency-free test harness for everything that does not need Minecraft.
 *
 * <pre>./gradlew runSelfTest</pre>
 *
 * <p>Every check prints PASS/FAIL and the process exits non-zero if anything fails, so this can be
 * wired into CI. It is deliberately not a JUnit setup: the mod itself ships no test dependency.
 */
public final class SelfTest {

    /**
     * Sparring partner tuning. These are constants, not system properties, so a green test run is
     * reproducible: a check whose outcome depends on how the JVM was launched is not a check.
     */
    private static final int SPARRING_HP = 60;
    private static final int SPARRING_DAMAGE = 4;
    private static final double SPARRING_METER_RATE = 0.045;
    /** Flip to true to dump the sparring match tick by tick. */
    private static final boolean TRACE_FIGHT = false;

    private static int passed;
    private static int failed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        System.out.println("Arena PvP AI - core self tests");
        System.out.println("=============================");

        maths();
        jsonConfig();
        kits();
        targeting();
        combat();
        duelRegressions();
        movement();
        healing();
        placement();
        safety();
        learning();
        emergencyStopScenario();
        fullFight();
        duelBenchmark();
        automaticMode();

        System.out.println();
        System.out.printf("Result: %d passed, %d failed%n", passed, failed);
        if (!failures.isEmpty()) {
            System.out.println("Failures:");
            failures.forEach(f -> System.out.println("  - " + f));
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void check(String name, boolean condition) {
        if (condition) { passed++; System.out.println("PASS  " + name); }
        else { failed++; failures.add(name); System.out.println("FAIL  " + name); }
    }

    private static void checkNear(String name, double actual, double expected, double tol) {
        check(name + " (" + fmt(actual) + " ~ " + fmt(expected) + ")", Math.abs(actual - expected) <= tol);
    }

    private static String fmt(double d) { return String.format("%.3f", d); }

    private static PvpConfig defaults() {
        PvpConfig cfg = new PvpConfig();
        cfg.kit.profiles = KitRegistry.all();
        cfg.kit.active = "vanilla_sword";
        return cfg;
    }

    // ------------------------------------------------------------------ tests

    private static void maths() {
        Vec3 a = new Vec3(0, 0, 0), b = new Vec3(3, 0, 4);
        checkNear("distance", a.distance(b), 5, 1e-9);
        checkNear("yaw towards +Z", new Vec3(0, 0, 1).yawDegrees(), 0, 1e-6);
        checkNear("yaw towards +X", new Vec3(1, 0, 0).yawDegrees(), -90, 1e-6);
        checkNear("pitch up", new Vec3(0, 1, 0).pitchDegrees(), -90, 1e-6);
        checkNear("wrap 190", AngleMath.wrapDegrees(190), -170, 1e-9);
        checkNear("shortest delta", AngleMath.delta(170, -170), 20, 1e-9);
        checkNear("step clamp", AngleMath.delta(0, AngleMath.step(0, 90, 10)), 10, 1e-9);
        Vec3 fromYaw = Vec3.fromYawPitch(-90, 0);
        checkNear("fromYawPitch X", fromYaw.x(), 1, 1e-9);
        checkNear("rotateY keeps length", new Vec3(2, 0, 0).rotateY(45).length(), 2, 1e-9);
    }

    private static void jsonConfig() {
        PvpConfig cfg = defaults();
        cfg.combat.attackReach = 2.95;
        cfg.targeting.ignoreNames = new ArrayList<>(List.of("staff_member"));
        String json = Json.write(cfg);
        Object parsed = Json.parse(json);
        check("config json round trip parses", parsed instanceof java.util.Map);
        PvpConfig loaded = PvpConfig.fromJson(json);
        checkNear("config round trip attackReach", loaded.combat.attackReach, 2.95, 1e-9);
        check("config round trip list", loaded.targeting.ignoreNames.contains("staff_member"));
        check("config defaults present", loaded.healing.healAtHealth > 0);
        check("unknown keys ignored", PvpConfig.fromJson("{\"nonsense\": 5}") != null);
        // Enum coercion from a hand-edited file.
        PvpConfig fromText = PvpConfig.fromJson("{\"kit\":{\"active\":\"axe_shield\"}}");
        check("enum-free string field", fromText.kit.active.equals("axe_shield"));
    }

    private static void kits() {
        List<PvpConfig.KitProfile> kits = KitRegistry.all();
        check("kit catalog is populated", kits.size() >= 15);
        long verified = kits.stream().filter(k -> k.support == PvpConfig.Support.VERIFIED).count();
        long experimental = kits.stream().filter(k -> k.support == PvpConfig.Support.EXPERIMENTAL).count();
        System.out.println("      kits: " + kits.size() + " (" + verified + " verified, "
                + experimental + " experimental, " + (kits.size() - verified - experimental) + " unsupported)");
        check("verified kits exist", verified >= 8);
        PvpConfig cfg = defaults();
        cfg.kit.active = "crystal";
        check("active kit resolves", cfg.activeKit().id.equals("crystal"));
        cfg.kit.active = "not_a_kit";
        check("unknown kit falls back safely", cfg.activeKit().id.equals("vanilla_sword"));
    }

    private static void targeting() {
        FakeWorld w = new FakeWorld();
        EntityState near = w.addPlayer(3, 4, 0, "near");
        EntityState far = w.addPlayer(20, 4, 0, "far");
        near.targetingPlayer = true;
        PvpConfig cfg = defaults();
        cfg.targeting.ignoreNames = new ArrayList<>(List.of("far"));
        w.step();
        var engine = new AiEngine(cfg, new ActivityLog(50), 1);
        Decision d = engine.tick(w.step());
        check("targets the closest hostile player", d.target != null && d.target.name.equals("near"));
        check("ignores blacklisted names", d.target == null || !d.target.name.equals("far"));

        cfg.targeting.attackPlayers = false;
        cfg.targeting.attackHostileMobs = false;
        FakeWorld w2 = new FakeWorld();
        w2.addPlayer(3, 4, 0, "p");
        var engine2 = new AiEngine(cfg, new ActivityLog(50), 2);
        Decision d2 = engine2.tick(w2.step());
        check("respects attack-players=false", d2.target == null);
    }

    private static void combat() {
        PvpConfig cfg = defaults();
        FakeWorld w = new FakeWorld();
        EntityState bot = w.addPlayer(2.2, 4, 0, "bot");
        var engine = new AiEngine(cfg, new ActivityLog(50), 3);
        // Push the cooldown to full so a swing is legal.
        w.self().attackCooldown = 1f;
        Decision d = engine.tick(w.step());
        boolean swingsOrSetsUp = d.goal == Goal.ATTACK || d.goal == Goal.APPROACH || d.goal == Goal.EXPLOIT;
        check("in-reach target produces a combat goal", swingsOrSetsUp);

        // Out of reach should never produce an attack.
        FakeWorld far = new FakeWorld();
        far.addPlayer(9, 4, 0, "bot");
        var engineFar = new AiEngine(cfg, new ActivityLog(50), 4);
        Decision farDecision = engineFar.tick(far.step());
        check("no attack out of reach", !farDecision.intent.attack);
        check("approaches an out of range target", farDecision.goal == Goal.APPROACH);

        // Shield up + axe available should pick the exploit/axe route.
        FakeWorld shieldWorld = new FakeWorld();
        shieldWorld.snapshot.inventory = FakeWorld.inventory("diamond_sword", "diamond_axe", "golden_apple", "cobblestone");
        EntityState blocker = shieldWorld.addPlayer(2.3, 4, 0, "blocker");
        blocker.blocking = true;
        var engineShield = new AiEngine(cfg, new ActivityLog(50), 5);
        Decision shieldDecision = engineShield.tick(shieldWorld.step());
        check("shield-breaking exploit selected", shieldDecision.goal == Goal.EXPLOIT
                || (shieldDecision.intent.switchToWeapon != null && shieldDecision.intent.switchToWeapon.contains("axe")));

        // Cooldown gating: a half-charged swing must not fire.
        FakeWorld cd = new FakeWorld();
        cd.addPlayer(2.2, 4, 0, "bot");
        cd.self().attackCooldown = 0.3f;
        var engineCd = new AiEngine(cfg, new ActivityLog(50), 6);
        Decision cdDecision = engineCd.tick(cd.step());
        check("respects attack cooldown", !cdDecision.intent.attack);
    }

    /**
     * Regression tests for the bugs the duel benchmark found. Each one pins a specific failure so
     * it cannot silently come back.
     */
    private static void duelRegressions() {
        PvpConfig cfg = defaults();

        // 1. Reach used to be centre-to-centre, so the AI refused every swing in the 0.7-block band
        //    where an opponent could already hit it.
        FakeWorld reachWorld = new FakeWorld();
        reachWorld.addPlayer(3.35, 4, 0, "edge");
        reachWorld.self().attackCooldown = 1f;
        var reachEngine = new AiEngine(cfg, new ActivityLog(50), 11);
        boolean swungAtEdge = false;
        for (int i = 0; i < 6 && !swungAtEdge; i++) {
            reachWorld.self().attackCooldown = 1f;
            swungAtEdge = reachEngine.tick(reachWorld.step()).intent.attack;
        }
        check("swings at a target 3.35 blocks away (hitbox reach, not centre reach)", swungAtEdge);

        // 2. There used to be a dead band just outside reach where no branch matched, so the AI fell
        //    through to REPOSITION and hovered at ~4 blocks instead of closing.
        int hovering = 0;
        for (double dist = 3.1; dist <= 4.6; dist += 0.05) {
            FakeWorld w = new FakeWorld();
            w.addPlayer(dist, 4, 0, "kiter");
            var engine = new AiEngine(cfg, new ActivityLog(50), 12);
            // The first tick is a weapon switch / setup tick; the question is what the engine
            // settles into, so ask again once it has had a tick to settle.
            engine.tick(w.step());
            Decision d = engine.tick(w.step());
            if (d.goal != Goal.APPROACH && d.goal != Goal.POKE && d.goal != Goal.ATTACK) hovering++;
        }
        check("every distance outside reach still means \"close the gap\"", hovering == 0);

        // 3. Raising a shield costs 65% of movement speed, so doing it a block early turned the
        //    chase into a crawl and let a healing opponent kite forever.
        FakeWorld chase = new FakeWorld();
        chase.addPlayer(3.9, 4, 0, "runner");
        var chaseEngine = new AiEngine(cfg, new ActivityLog(50), 13);
        Decision chasing = chaseEngine.tick(chase.step());
        check("does not shield up before it is inside its own reach", !chasing.intent.blocking);

        // 4. The guard has to be up while the meter refills, not only while healing.
        FakeWorld refill = new FakeWorld();
        refill.addPlayer(2.4, 4, 0, "pressure");
        refill.self().attackCooldown = 0.1f;
        var refillEngine = new AiEngine(cfg, new ActivityLog(50), 14);
        boolean guarded = false;
        for (int i = 0; i < 6 && !guarded; i++) {
            refill.addPlayer(2.4, 4, 0, "pressure");
            Decision d = refillEngine.tick(refill.step());
            guarded = d.intent.blocking;
        }
        check("guards while its own attack meter refills", guarded);

        // 5. A crit has to be jumped for before the meter fills: jumping on the full-meter tick
        //    leaves the body on the ground and the swing is a normal hit.
        // No shield in the inventory: with one, the engine deliberately refuses to drop its guard
        // for a jump while it is under pressure, which is the right call but would test nothing.
        FakeWorld critSetup = new FakeWorld();
        // FakeWorld always puts a shield in the offhand, and a shield alone satisfies hasShield(),
        // so the offhand has to be cleared as well - otherwise the engine keeps its guard up (which
        // is correct behaviour) and never jumps (also correct) and the test proves nothing.
        critSetup.snapshot.inventory = new dev.arena.pvpai.core.InventorySnapshot(
                FakeWorld.inventory("diamond_sword", "golden_apple", "cobblestone").slots, 0, "");
        critSetup.addPlayer(2.2, 4, 0, "target");
        var critEngine = new AiEngine(cfg, new ActivityLog(50), 15);
        boolean jumped = false;
        // Combo stage has to be non-zero first, which needs at least one committed swing.
        for (int i = 0; i < 40 && !jumped; i++) {
            critSetup.self().attackCooldown = (i % 12) * (1f / 12f);
            jumped = critEngine.tick(critSetup.step()).intent.jump;
        }
        check("jumps to set up a crit before the meter is full", jumped);
    }

    private static void movement() {
        MovementPlanner planner = new MovementPlanner(7);
        PvpConfig cfg = defaults();
        FakeWorld w = new FakeWorld();
        EntityState bot = w.addPlayer(6, 4, 0, "bot");

        var move = planner.plan(w.step(), cfg, bot, Goal.APPROACH);
        check("approach moves toward the target", move.direction().x() > 0.5);
        check("sprints while approaching", move.sprint());

        var retreat = planner.plan(w.step(), cfg, bot, Goal.RETREAT);
        check("retreat moves away from the target", retreat.direction().x() < 0);

        // Hazard avoidance: lava directly to the north, retreating should not walk into it.
        FakeWorld lavaWorld = new FakeWorld();
        lavaWorld.self().pos = new Vec3(0.5, 4, 0.5);
        lavaWorld.lava(0, 4, -1).lava(0, 4, -2);
        EntityState south = lavaWorld.addPlayer(0, 4, 6, "bot");
        MovementPlanner hazardPlanner = new MovementPlanner(8);
        var hazardMove = hazardPlanner.plan(lavaWorld.step(), cfg, south, Goal.RETREAT);
        Vec3 next = lavaWorld.self().pos.add(hazardMove.direction());
        check("does not retreat into lava", hazardMove.direction().z() > -0.5 || !lavaWorld.snapshot.terrain.at(next).liquid());

        // Immediate hazard escape.
        FakeWorld burning = new FakeWorld();
        burning.lava(0, 4, 0).lava(0, 4, 1);
        burning.self().pos = new Vec3(0.5, 4, 0.5);
        MovementPlanner escape = new MovementPlanner(9);
        var escapeMove = escape.plan(burning.step(), cfg, null, Goal.SURVIVE_IMMEDIATE);
        check("escapes lava", escapeMove.direction().length() > 0.1);

        // Path finder routes around a wall instead of through it.
        FakeWorld pathWorld = new FakeWorld();
        // A three-block wall: too tall to step over, so the only legal route goes around it.
        for (int z = -3; z <= 3; z++) {
            pathWorld.wall(3, 4, z);
            pathWorld.wall(3, 5, z);
            pathWorld.wall(3, 6, z);
        }
        PathFinder finder = new PathFinder(pathWorld.snapshot.terrain);
        PathFinder.Options opts = new PathFinder.Options();
        PathFinder.Path path = finder.find(new Vec3(0.5, 4, 0.5), new Vec3(6.5, 4, 0.5), opts);
        check("path finder returns a route", !path.points().isEmpty());
        // The wall spans z = -3..3 at x = 3, so any legal route must leave the wall's z band.
        boolean aroundWall = path.points().stream().anyMatch(p -> p.z() >= 3.5 || p.z() <= -3.5);
        check("path finder routes around a wall", aroundWall);

        // Freeze regression: an unloaded chunk must never be walked into (on the client that read
        // BLOCKS the render thread). The probe reports unloaded from chunk x=1 onward, so a path
        // may not contain a single node inside it, and the search must still terminate promptly.
        FakeWorld edge = new FakeWorld().unloadedFromChunkX(1);
        PathFinder edgeFinder = new PathFinder(edge.snapshot.terrain);
        long t0 = System.nanoTime();
        PathFinder.Path edgePath = edgeFinder.find(new Vec3(2.5, 4, 2.5), new Vec3(30.5, 4, 2.5),
                new PathFinder.Options());
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        boolean pathStaysLoaded = edgePath.points().stream()
                .allMatch(p -> (int) Math.floor(p.x()) >> 4 < 1);
        check("unloaded chunks are never used as path nodes", pathStaysLoaded);
        check("a search at the world edge terminates quickly (" + elapsedMs + " ms)", elapsedMs < 500);
        check("path ends where it was asked to", !path.points().isEmpty()
                && path.points().get(path.points().size() - 1).horizontalDistance(new Vec3(6.5, 4, 0.5)) < 1.6);
        check("path finder reports node budget", path.nodesExplored() > 0);
    }

    private static void healing() {
        PvpConfig cfg = defaults();
        FakeWorld w = new FakeWorld();
        EntityState bot = w.addPlayer(9, 4, 0, "bot");
        w.self().health = 8;
        var engine = new AiEngine(cfg, new ActivityLog(50), 10);
        Decision d = engine.tick(w.step());
        check("low health at range heals", d.goal == Goal.HEAL && d.intent.useItem);

        FakeWorld close = new FakeWorld();
        EntityState pressure = close.addPlayer(1.8, 4, 0, "bot");
        pressure.targetingPlayer = true;
        close.self().health = 6;
        var engineClose = new AiEngine(cfg, new ActivityLog(50), 11);
        Decision closeDecision = engineClose.tick(close.step());
        check("emergency heal still happens under pressure",
                closeDecision.goal == Goal.HEAL || closeDecision.goal == Goal.SURVIVE_IMMEDIATE);

        FakeWorld healthy = new FakeWorld();
        healthy.addPlayer(9, 4, 0, "bot");
        var engineHealthy = new AiEngine(cfg, new ActivityLog(50), 12);
        Decision healthyDecision = engineHealthy.tick(healthy.step());
        check("does not waste healing at full health", healthyDecision.goal != Goal.HEAL);
    }

    private static void placement() {
        PvpConfig cfg = defaults();
        cfg.placement.allowBlocks = true;
        FakeWorld w = new FakeWorld();
        EntityState bot = w.addPlayer(4, 4, 0, "bot");
        bot.targetingPlayer = true;
        var engine = new AiEngine(cfg, new ActivityLog(50), 13);
        w.self().health = 7;
        Decision d = engine.tick(w.step());
        // Wounded against an aggressive opponent the AI must choose a defensive goal (or heal) -
        // it must never answer a losing exchange by simply attacking on.
        check("wounded AI picks a defensive goal, not a trade",
                d.goal != Goal.ATTACK && d.goal != Goal.EXPLOIT && d.goal != Goal.POKE);

        // The placement vetoes are the safety property that matters: never inside our own hitbox,
        // never floating without support, never out of reach.
        PlacementController pc = new PlacementController();
        WorldSnapshot snap = w.step();
        PlacementController.PlacementRequest cover = pc.evaluate(snap, cfg, bot, Goal.DEFEND);
        check("cover placement is offered when defending", cover != null);
        if (cover != null) {
            Vec3 self = snap.self.pos;
            check("never places inside our own hitbox",
                    cover.pos().horizontalDistance(self) >= 0.9 || Math.abs(cover.pos().y() - self.y()) >= 1.9);
            check("never places an unsupported block",
                    snap.terrain.at(cover.pos().add(0, -1, 0)).blocksMovement());
            check("always within reach of the placement arm", cover.pos().distance(self.add(0, 1, 0)) <= 4.5);
        }

        // Block placement is refused outright when the budget is spent.
        PvpConfig broke = defaults();
        broke.placement.allowBlocks = true;
        broke.placement.blockBudget = 0;
        check("no placement once the block budget is spent",
                new PlacementController().evaluate(w.step(), broke, bot, Goal.DEFEND) == null);

        // Self-webbing is off by default and must stay off.
        cfg.placement.cobwebSelfHeal = false;
        check("self-web disabled by default", !new PvpConfig().placement.cobwebSelfHeal);
        check("lava placement disabled by default", !new PvpConfig().placement.allowLava);
        check("trapdoors disabled by default", !new PvpConfig().placement.allowTrapdoor);
    }

    private static void safety() {
        PvpConfig cfg = defaults();
        SafetyController safety = new SafetyController();
        // The rules acknowledgement was removed at the user's request: it was the single reason
        // Start refused to work, and a gate nobody expects is worse than no gate.
        check("no acknowledgement is required to start", safety.canStart(cfg));
        cfg.server.automationAllowed = false;
        check("still refuses to start when the server disallows automation", !safety.canStart(cfg));
        cfg.server.automationAllowed = true;

        safety.start();
        check("running after start", safety.isRunning());
        SafetyController.StopReason reason = safety.check(cfg, true, true, false, "minecraft:overworld", List.of());
        check("no stop reason in a healthy world", reason == null);

        reason = safety.check(cfg, true, false, false, "minecraft:overworld", List.of());
        check("stops on death", reason == SafetyController.StopReason.PLAYER_DEAD);
        reason = safety.check(cfg, true, true, true, "minecraft:overworld", List.of());
        check("stops when a screen opens", reason == SafetyController.StopReason.SCREEN_OPEN);
        reason = safety.check(cfg, true, true, false, "minecraft:overworld", List.of("you were kicked for cheating"));
        check("stops on server warning", reason == SafetyController.StopReason.SERVER_WARNING);

        safety.stop(SafetyController.StopReason.USER_EMERGENCY_STOP);
        check("emergency stop clears running", !safety.isRunning());
        check("emergency stop message recorded", safety.lastStopMessage().contains("Emergency"));

        InputSequencer seq = new InputSequencer();
        seq.configure(2, 0);
        Intent i = new Intent();
        i.attack = true;
        seq.push(i, 0);
        seq.push(i, 1);
        var applied = seq.push(i, 2);
        check("reaction delay is honoured", applied.intent().attack);
        Intent released = seq.releaseAll();
        check("releaseAll clears actions", !released.attack && !released.useItem);
        check("releaseAll halts movement", released.move.length() < 1e-9);
    }

    private static void learning() {
        // Recorded features must line up with the model's expected input width.
        check("feature vector width matches model input", ResizeCheck.ok());
        var model = new ImitationModel(42);
        check("model starts untrained", !model.loaded());
        double[] out = model.forward(new double[ImitationModel.INPUTS]);
        check("forward pass produces outputs", out.length == ImitationModel.OUTPUTS);
        boolean bounded = true;
        for (double v : out) if (Math.abs(v) > 1.0001) bounded = false;
        check("outputs are bounded by tanh", bounded);
    }

    /** Helper so the feature-width assertion reads clearly. */
    private static final class ResizeCheck {
        static boolean ok() {
            return DemonstrationRecorder.FEATURE_NAMES.size()
                    == ImitationModel.INPUTS;
        }
    }

    private static void emergencyStopScenario() {
        PvpConfig cfg = defaults();
        FakeWorld w = new FakeWorld();
        w.addPlayer(3, 4, 0, "bot");
        var engine = new AiEngine(cfg, new ActivityLog(100), 7);
        var sequencer = new InputSequencer();
        sequencer.configure(1, 0);
        Intent moving = new Intent();
        moving.move = new Vec3(1, 0, 0);
        moving.sprint = true;
        moving.attack = true;
        sequencer.force(moving);
        Decision d = engine.tick(w.step());
        check("planner issues actions while running", d.intent.goal != null);

        Intent released = sequencer.releaseAll();
        check("emergency release clears movement", released.move.length() < 1e-9);
        check("emergency release clears sprint", !released.sprint);
        check("emergency release clears attack", !released.attack);
        check("emergency release reports HALT", released.goal == Goal.HALT);

        SafetyController safety = new SafetyController();
        safety.start();
        safety.stop(SafetyController.StopReason.USER_EMERGENCY_STOP);
        check("safety reports stopped after emergency", !safety.isRunning());
    }

    /**
     * Runs the duel benchmark and asserts it did not regress.
     *
     * <p>The thresholds are floors with a little headroom below what the build actually scores, so a
     * small honest regression fails the build but a single unlucky seed does not make the suite
     * flaky. The seeds are fixed, so the numbers are reproducible.
     */
    private static void duelBenchmark() {
        final int n = 20;
        final int ticks = 600;
        System.out.println("      opponent  skill   wins    acc     taken   guarded");
        int totalWins = 0, totalRuns = 0, totalTaken = 0, totalGuarded = 0;
        double worstAccuracy = 1.0;
        for (Duel.Skill skill : Duel.Skill.values()) {
            for (Duel.Archetype t : Duel.Archetype.values()) {
                int wins = 0;
                double accuracy = 0;
                int taken = 0, guarded = 0;
                for (int i = 0; i < n; i++) {
                    Duel.Result r = Duel.run(t, skill, 1000 + i, ticks);
                    if (r.aiWon()) wins++;
                    accuracy += r.accuracy();
                    taken += r.botHits();
                    guarded += r.aiGuarded();
                }
                accuracy /= n;
                worstAccuracy = Math.min(worstAccuracy, accuracy);
                totalWins += wins;
                totalRuns += n;
                totalTaken += taken;
                totalGuarded += guarded;
                System.out.printf("      %-9s %-7s %2d/%-3d  %3.0f%%   %-7d %d%n",
                        t, skill, wins, n, accuracy * 100, taken, guarded);
            }
        }

        check("each scripted opponent is beaten at equal gear", normalTierLosses() <= 2);
        check("the AI lands virtually every swing it commits", worstAccuracy > 0.95);
        check("the AI wins most duels outright", totalWins >= totalRuns * 0.9);
        check("the AI takes damage, so the duel is a real fight", totalTaken > totalRuns);
        check("the guard window is used while the meter refills", totalGuarded > 0);

        // The model must also be honest about its limits: a build can be tuned until it only beats
        // its own scripts. These numbers are not evidence about human opponents.
        Duel.Result worse = Duel.run(Duel.Archetype.RUSHER, Duel.Skill.HARD, 1000, ticks);
        check("the hardest tier is a real fight, not a walkover", worse.ticks() > 10);
    }

    /** Counts losses at the NORMAL tier, where both fighters carry the same sword. */
    private static int normalTierLosses() {
        int losses = 0;
        for (Duel.Archetype t : Duel.Archetype.values()) {
            for (int i = 0; i < 10; i++) {
                if (!Duel.run(t, Duel.Skill.NORMAL, 1000 + i, 600).aiWon()) losses++;
            }
        }
        return losses;
    }

    /**
     * A deterministic 400-tick sparring match.
     *
     * <p>This is a model, not Minecraft: reach, cooldown, knockback and the vanilla 0.6-block
     * hitbox are approximated, and the opponent is a scripted bot. It exists to prove the pieces
     * compose - that the same engine that writes intentions also lands hits, takes hits, cycles
     * goals and gives up ground when it is losing - not to predict a real duel.
     */

    // ------------------------------------------------------------------ automatic mode

    private static InventorySnapshot invOf(String... ids) {
        List<InventorySnapshot.Slot> slots = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            String shortName = id.substring(id.indexOf(':') + 1);
            boolean sword = shortName.endsWith("_sword");
            boolean axe = shortName.endsWith("_axe");
            boolean block = shortName.contains("cobble") || shortName.contains("planks")
                    || shortName.contains("obsidian") || shortName.contains("dirt");
            boolean heal = shortName.contains("potion") || shortName.contains("golden_apple");
            slots.add(new InventorySnapshot.Slot(i, id, 1, 100, 100,
                    sword || axe || shortName.equals("bow") || shortName.equals("crossbow"),
                    block, heal, heal, shortName.equals("arrow"), shortName.equals("shield"), false));
        }
        return new InventorySnapshot(slots, 0, "");
    }

    private static WorldSnapshot worldWith(InventorySnapshot inv) {
        WorldSnapshot w = new WorldSnapshot();
        w.inWorld = true;
        w.inventory = inv;
        w.self.health = 20f;
        return w;
    }

    private static void automaticMode() {
        PvpConfig cfg = defaults();

        // Sword + shield + gapple + blocks: melee style, all behaviours available.
        WorldSnapshot swordWorld = worldWith(invOf("minecraft:diamond_sword", "minecraft:shield",
                "minecraft:golden_apple", "minecraft:cobblestone"));
        AutoPlan swordPlan = AutoPlan.build(swordWorld, cfg);
        check("auto: sword inventory detected as melee", swordPlan.style() == AutoPlan.Style.MELEE);
        check("auto: shield behaviour enabled with a shield", swordPlan.hasShield());
        check("auto: healing behaviour enabled with a gapple", swordPlan.hasHealing());
        check("auto: block placement enabled with cobblestone", swordPlan.hasBlocks());
        check("auto: behaviours list is populated", !swordPlan.behaviours().isEmpty());

        // Bow + arrows: ranged available, no melee weapon.
        WorldSnapshot bowWorld = worldWith(invOf("minecraft:bow", "minecraft:arrow", "minecraft:golden_apple"));
        AutoPlan bowPlan = AutoPlan.build(bowWorld, cfg);
        check("auto: bow with arrows detected as ranged", bowPlan.style() == AutoPlan.Style.RANGED);
        check("auto: ranged enabled when bow and arrows present", bowPlan.hasRanged());

        // Bow with no arrows: not ranged, and a warning instead of a fake behaviour.
        WorldSnapshot noAmmo = worldWith(invOf("minecraft:bow"));
        AutoPlan noAmmoPlan = AutoPlan.build(noAmmo, cfg);
        check("auto: bow without arrows is not ranged", !noAmmoPlan.hasRanged());
        check("auto: bow without arrows warns honestly",
                noAmmoPlan.warnings().stream().anyMatch(w -> w.toLowerCase().contains("arrow")));

        // Empty inventory: unarmed, cannot fight, and says so.
        AutoPlan emptyPlan = AutoPlan.build(worldWith(invOf()), cfg);
        check("auto: empty inventory is unarmed", emptyPlan.style() == AutoPlan.Style.UNARMED);
        check("auto: empty inventory cannot fight", !emptyPlan.canFight());
        check("auto: empty inventory warns", !emptyPlan.warnings().isEmpty());

        // Applying the plan must never mutate the user's saved config.
        PvpConfig saved = defaults();
        saved.combat.attackReach = 2.75;
        String before = Json.write(saved);
        swordPlan.applyTo(saved);
        check("auto: saved config untouched by applyTo", Json.write(saved).equals(before));

        // The session copy reflects the plan: no blade -> melee still allowed but ranged disabled.
        PvpConfig session = noAmmoPlan.applyTo(saved);
        check("auto: session copy disables ranged without ammo", !session.combat.rangedEnabled);
        check("auto: session copy keeps saved attack reach", Math.abs(session.combat.attackReach - 2.75) < 1e-9);
        check("auto: session copy has no shared list reference",
                session.combat.weaponPriority != saved.combat.weaponPriority);

        // Engine integration: the plan is rebuilt through the engine and its style shows up.
        PvpConfig engineCfg = defaults();
        engineCfg.auto.enabled = true;
        AiEngine engine = new AiEngine(engineCfg, new ActivityLog(50), 7L);
        engine.tick(swordWorld);
        check("auto: engine exposes a plan when auto is on", engine.plan() != null);
        check("auto: engine plan is melee for the sword snapshot",
                engine.plan() != null && engine.plan().style() == AutoPlan.Style.MELEE);

        // With auto off the engine leaves the saved config alone and exposes no plan.
        PvpConfig manual = defaults();
        manual.auto.enabled = false;
        AiEngine manualEngine = new AiEngine(manual, new ActivityLog(50), 7L);
        manualEngine.tick(swordWorld);
        check("auto: engine exposes no plan when auto is off", manualEngine.plan() == null);

        // Kit detection: a sword+shield inventory should land on a sword kit, a bow on a bow kit.
        PvpConfig kitCfg = defaults();
        kitCfg.auto.detectKit = true;
        PvpConfig swordSession = swordPlan.applyTo(kitCfg);
        check("auto: sword+shield kit detected", swordSession.kit.active.contains("sword"));
        PvpConfig bowSession = bowPlan.applyTo(kitCfg);
        check("auto: bow kit detected from bow+arrows", bowSession.kit.active.contains("bow"));

        // A repeated failure parks the behaviour instead of looping forever.
        AutoPlan failPlan = AutoPlan.build(swordWorld, cfg);
        boolean first = failPlan.noteFailure("place", 2);
        boolean second = failPlan.noteFailure("place", 2);
        check("auto: one failure does not park the action", !first);
        check("auto: repeated failure parks the action", second);
        check("auto: parked action reports parked", failPlan.isParked("place", cfg));
        check("auto: an unfailed action is not parked", !failPlan.isParked("heal", cfg));
    }

    private static void fullFight() {
        PvpConfig cfg = defaults();
        FakeWorld w = new FakeWorld();
        EntityState bot = w.addPlayer(8, 4, 0, "sparring_partner");
        var log = new ActivityLog(500);
        var engine = new AiEngine(cfg, log, 99);
        var stats = new SessionStats();
        var opponents = new OpponentModel();

        double humanReach = 3.0;
        double botCooldown = 1.0;
        // The sparring partner is deliberately tanky and slow-handed. Against a 20 HP opponent the
        // match ended in 35 ticks, before the AI ever dropped low enough to heal, so the healing,
        // kiting and disengage paths were never exercised at all. This is a sparring partner, not a
        // benchmark: its job is to keep the exchange alive long enough to cover the whole engine.
        int botHp = SPARRING_HP, selfHp = 20;
        float cooldown = 1f;

        int attacks = 0, hits = 0, botHits = 0, approaches = 0, crits = 0, heals = 0, blocks = 0;
        int healTicks = 0;
        Goal last = null;

        for (int i = 0; i < 400; i++) {
            w.botStep(bot, i < 200 ? 1 : 2);
            var snapshot = w.step();

            // Attack meter: 1.0 = ready. A swing spends it; recovery takes ~12 ticks.
            cooldown = Math.min(1f, cooldown + 0.083f);
            snapshot.self.attackCooldown = cooldown;
            snapshot.self.heldItem = "minecraft:diamond_sword";

            Decision d = engine.tick(snapshot);
            // Both fighters move on the same simulated terrain rules.
            w.moveSelf(d.intent, 0.22);
            stats.ticks++;

            if (d.goal == Goal.APPROACH) approaches++;
            bot.distance = snapshot.self.pos.horizontalDistance(bot.pos);

            // Player-side hit resolution, with the 0.6-block hitbox allowance vanilla uses.
            boolean inReach = snapshot.self.pos.horizontalDistance(bot.pos) <= humanReach + 0.6;
            if (d.intent.attack && inReach && cooldown >= 0.92f) {
                attacks++;
                hits++;
                cooldown = 0.0f;
                if (d.intent.jump && snapshot.self.onGround == false) { crits++; botHp -= 11; } else { botHp -= 7; }
                if (botHp <= 0) break;
            } else if (d.intent.attack && !inReach) {
                attacks++; // a wasted swing is still counted, which is the point of tracking it
            }

            // Healing is modelled as a golden apple: 32 ticks of use, then 8 health back.
            if (d.goal == Goal.HEAL && d.intent.useItem) {
                if (healTicks == 0) heals++;
                healTicks++;
                if (healTicks >= 32) {
                    selfHp = Math.min(20, selfHp + 8);
                    healTicks = 0;
                }
            } else {
                healTicks = 0;
            }
            if (d.intent.blocking) blocks++;

            // Bot-side hit resolution: it swings whenever it is in reach and ready.
            botCooldown = Math.min(1.0, botCooldown + SPARRING_METER_RATE);
            if (snapshot.self.pos.horizontalDistance(bot.pos) <= humanReach + 0.6 && botCooldown >= 0.92) {
                botCooldown = 0.0;
                botHits++;
                selfHp -= SPARRING_DAMAGE;
                if (selfHp <= 0) break;
            }
            snapshot.self.health = selfHp;

            if (TRACE_FIGHT) {
                System.out.printf("      t=%3d d=%.2f goal=%-11s selfHp=%2d botHp=%2d atk=%s blk=%s use=%s why=%s%n",
                        i, snapshot.self.pos.horizontalDistance(bot.pos), d.goal, selfHp, botHp,
                        d.intent.attack, d.intent.blocking, d.intent.useItem, d.headline());
            }
            if (d.goal != last) { stats.noteGoal(d.goal.name()); last = d.goal; }
            opponents.observe(bot, false);
        }

        stats.swings = attacks;
        stats.hitsLanded = hits;
        check("400 tick fight produced attacks", attacks > 0);
        check("400 tick fight produced approaches", approaches > 0);
        check("the engine lands hits when it commits in reach", hits > 0);
        check("a landed hit is not counted as a miss", hits <= attacks);
        check("the bot gets to hit back (the fight is a real exchange)", botHits > 0);
        check("healing is used when wounded", heals > 0);
        check("the shield comes up while healing under pressure", blocks > 0);
        check("the sparring partner takes damage", botHp < 20);
        check("goal churn is bounded", stats.goalSwitches < 400);
        check("activity log recorded goals", log.size() > 0);
        check("HUD headline stays short", log.all().stream()
                .allMatch(e -> e.message().length() < 120));
        check("opponent model saw the bot", opponents.statsFor(bot.id).observations > 0);

        System.out.println("      fight summary: ticks=" + stats.ticks + " swings=" + attacks
                + " hits=" + hits + " botHits=" + botHits + " crits=" + crits
                + " heals=" + heals + " blocks=" + blocks
                + " finalBotHp=" + Math.max(0, botHp) + " finalHp=" + Math.max(0, selfHp));
        System.out.println("      opponent read: " + opponents.statsFor(bot.id).summary());
        System.out.println("      counter plan: " + opponents.counterStrategy(bot.id));
        System.out.println("      final goal: " + last + ", distance " + fmt(bot.distance));
        for (var entry : log.recent(5)) System.out.println("      log: " + entry.formatted());
    }
}
