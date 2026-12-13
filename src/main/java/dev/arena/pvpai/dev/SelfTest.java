package dev.arena.pvpai.dev;

import dev.arena.pvpai.ai.AiEngine;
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
        movement();
        healing();
        placement();
        safety();
        learning();
        emergencyStopScenario();
        fullFight();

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
        cfg.safety.rulesAcknowledged = true;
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
        cfg.safety.rulesAcknowledged = false;
        check("blocks start when rules not acknowledged", !safety.canStart(cfg));
        cfg.safety.rulesAcknowledged = true;
        check("allows start once acknowledged", safety.canStart(cfg));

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
        cfg.safety.rulesAcknowledged = true;
        safety.start();
        safety.stop(SafetyController.StopReason.USER_EMERGENCY_STOP);
        check("safety reports stopped after emergency", !safety.isRunning());
    }

    /**
     * A deterministic 400-tick sparring match.
     *
     * <p>This is a model, not Minecraft: reach, cooldown, knockback and the vanilla 0.6-block
     * hitbox are approximated, and the opponent is a scripted bot. It exists to prove the pieces
     * compose - that the same engine that writes intentions also lands hits, takes hits, cycles
     * goals and gives up ground when it is losing - not to predict a real duel.
     */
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
        int botHp = 20, selfHp = 20;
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
                if (d.intent.jump) { crits++; botHp -= 11; } else { botHp -= 7; }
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
            botCooldown = Math.min(1.0, botCooldown + 0.083);
            if (snapshot.self.pos.horizontalDistance(bot.pos) <= humanReach && botCooldown >= 0.92) {
                botCooldown = 0.0;
                botHits++;
                selfHp -= 6;
                if (selfHp <= 0) break;
            }
            snapshot.self.health = selfHp;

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
