package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;
import dev.arena.pvpai.log.ActivityLog;
import dev.arena.pvpai.nav.MotionPredictor;

/**
 * The brain. One call to {@link #tick(WorldSnapshot)} produces one {@link Decision}.
 *
 * <p>The engine owns no Minecraft types, which means the whole decision pipeline can be driven by
 * the deterministic scenarios in {@code dev.arena.pvpai.dev.SelfTest} without a game client.
 * The executor in the client source set is the only place that turns
 * these intents into real inputs.
 */
public final class AiEngine {

    private final PvpConfig config;
    private final ActivityLog log;

    private final ThreatAssessor threatAssessor = new ThreatAssessor();
    private final TargetSelector targetSelector = new TargetSelector();
    private final GoalSelector goalSelector = new GoalSelector();
    private final CombatController combat = new CombatController();
    private MovementPlanner movement;
    private AimController aim;
    private final PlacementController placement = new PlacementController();
    private final HealController heal = new HealController();
    private final RangedController ranged = new RangedController();
    private final LootController loot = new LootController();
    private final OpponentModel opponents = new OpponentModel();
    private final MotionPredictor predictor = new MotionPredictor();

    private long tick;
    private long seed;
    private Goal lastGoal;
    private EntityState lastTarget;
    private CombatController.Swing lastSwing;
    private String lastMoveWhy;
    private ThreatAssessor.Assessment lastAssessment = new ThreatAssessor.Assessment(0, 0, 0, null, false, 0);

    public AiEngine(PvpConfig config, ActivityLog log, long seed) {
        this.config = config;
        this.log = log;
        this.seed = seed;
        this.aim = new AimController(seed);
        // One planner per engine: it owns the path, the strafe timer and the stuck detector, so
        // it must survive across ticks. A fresh planner each tick would forget it was mid-path.
        this.movement = new MovementPlanner(seed);
    }

    public Decision tick(WorldSnapshot world) {
        if (movement == null) movement = new MovementPlanner(seed);
        if (aim == null) aim = new AimController(seed);
        return decide(world, movement, aim);
    }

    /** Deterministic variant used by tests: pass explicit planners so state is reproducible. */
    public Decision decide(WorldSnapshot world, MovementPlanner movementPlanner, AimController aimController) {
        tick++;
        Decision d = new Decision();
        if (!world.inWorld) {
            d.goal = Goal.IDLE;
            d.intent.goal = Goal.IDLE;
            d.intent.clearActions();
            d.idea("Not in a world");
            return d;
        }

        SelfState self = world.self;
        ThreatAssessor.Assessment threat = threatAssessor.assess(world);
        lastAssessment = threat;
        EntityState candidate = targetSelector.select(world, config);
        d.target = candidate;

        for (EntityState e : world.entities) {
            if (e.kind == EntityKind.PLAYER || e.kind == EntityKind.HOSTILE_MOB) {
                opponents.observe(e, self.ticksSinceDamage == 0);
            }
        }

        GoalSelector.Selection sel = goalSelector.select(world, config, threat, candidate, heal, combat);
        d.goal = sel.goal();
        d.confidence = sel.confidence();
        d.intent.goal = sel.goal();
        d.idea(sel.reason());

        if (candidate != null && (lastTarget == null || lastTarget.id != candidate.id)) {
            d.idea("Engaging " + candidate.name + " (" + candidate.kind.name().toLowerCase() + ")");
            log.action("Engaging " + candidate.name);
            lastTarget = candidate;
        }
        if (sel.goal() != lastGoal) {
            log.info("Goal -> " + sel.goal().name().toLowerCase() + ": " + sel.reason());
            lastGoal = sel.goal();
        }

        // ---- aim -----------------------------------------------------------------------
        double turnPerTick = config.combat.maxTurnDegreesPerSecond / 20.0;
        if (candidate != null) {
            AimController.AimResult aimRes = aimController.aimAt(self, candidate, turnPerTick,
                    config.combat.aimErrorDegrees, config.general.predictionHorizonTicks);
            d.intent.yaw = aimRes.yaw();
            d.intent.pitch = aimRes.pitch();
            if (aimRes.errorDegrees() > 25) d.warn("Aim still settling on target");
        }

        // ---- movement ------------------------------------------------------------------
        MovementPlanner.Move move = movementPlanner.plan(world, config, candidate, sel.goal());
        d.intent.move = move.direction();
        d.intent.sprint = move.sprint();
        d.intent.jump = move.jump();
        d.idea(move.why());
        lastMoveWhy = move.why();

        // ---- action by goal ------------------------------------------------------------
        switch (sel.goal()) {
            case ATTACK, EXPLOIT -> {
                CombatController.Swing swing = combat.evaluate(world, config, candidate, threat);
                lastSwing = swing;
                d.intent.attack = swing.attack();
                if (swing.jumpForCrit()) {
                    d.intent.jump = true;
                    combat.onCritJump();
                    log.throttled("Jumping for a critical hit");
                }
                if (swing.weaponWanted() != null && !swing.weaponWanted().isEmpty()) {
                    d.intent.switchToWeapon = swing.weaponWanted();
                }
                d.idea(swing.why());
                d.confidence = swing.confidence();
                // Recovery ticks are not idle ticks: put the shield up for the window in which the
                // AI cannot swing, then take it down the moment the meter is full.
                if (swing.guard()) d.intent.blocking = true;
                if (swing.attack()) log.throttled("Swinging: " + swing.why());
            }
            case POKE -> {
                RangedController.Shot shot = ranged.evaluate(world, config, candidate);
                if (!shot.draw()) ranged.pauseDraw();
                d.intent.useItem = shot.draw();
                d.intent.releaseUse = shot.release();
                if (shot.aimPoint() != null) {
                    var eye = self.pos.add(0, 1.62, 0);
                    d.intent.yaw = shot.aimPoint().sub(eye).yawDegrees();
                    d.intent.pitch = shot.aimPoint().sub(eye).pitchDegrees();
                }
                d.idea(shot.why());
            }
            case HEAL -> {
                HealController.HealDecision hd = heal.evaluate(world, config, candidate);
                if (hd.heal()) {
                    // A shield in the offhand is free damage mitigation while the item is in use,
                    // and it is the difference between "healed under pressure" and "died eating".
                    if (config.combat.shieldUse && world.inventory.hasShield()
                            && candidate != null && candidate.distance < config.healing.safeHealDistance + 4) {
                        d.intent.blocking = true;
                        d.idea("shield up while healing");
                    }
                    d.intent.useItem = true;
                    d.intent.switchToKeyword = hd.itemKeyword();
                    d.idea(hd.why());
                    log.throttled("Healing with " + hd.itemKeyword());
                }
                PlacementController.PlacementRequest p = placement.evaluate(world, config, candidate, sel.goal());
                if (p != null) {
                    d.intent.placeAt = p.pos();
                    d.intent.placeItem = p.itemKeyword();
                    d.idea(p.why());
                }
            }
            case DEFEND, RETREAT, SURVIVE_IMMEDIATE -> {
                if (config.combat.shieldUse && world.inventory.hasShield() && threat.nearTerm() > 0.5) {
                    d.intent.useItem = true;
                    d.intent.blocking = true;
                    d.idea("shield up against pressure");
                }
                PlacementController.PlacementRequest p = placement.evaluate(world, config, candidate, sel.goal());
                if (p != null) {
                    d.intent.placeAt = p.pos();
                    d.intent.placeItem = p.itemKeyword();
                    d.idea(p.why());
                }
            }
            case LOOT -> {
                var ranked = loot.rank(world, config);
                if (!ranked.isEmpty() && !threat.urgent() && !loot.shouldInterrupt(world, config)) {
                    EntityState item = ranked.get(0).item();
                    d.intent.move = item.pos.sub(self.pos).horizontalNormalized();
                    d.intent.sprint = true;
                    d.idea(ranked.get(0).why());
                } else {
                    d.goal = Goal.REPOSITION;
                    d.intent.goal = Goal.REPOSITION;
                }
            }
            case APPROACH -> {
                // Closing distance is the action, but not blindly: a target that is already inside
                // its own reach gets a free hit on the approach unless the shield is up - but only
                // once the gap is small enough that the shield cannot stop the AI closing. Raising
                // it at 3.8 blocks, where the opponent's reach ends, walked the AI into the fight at
                // 35% speed and let a healing opponent kite it forever.
                // Only once the target is inside our own swing range: raising a shield any earlier
                // costs 65% of movement speed and turns the chase into a stalemate.
                double gap = candidate == null ? Double.MAX_VALUE
                        : candidate.distance - config.combat.attackReach;
                if (candidate != null && config.combat.shieldUse && world.inventory.hasShield()
                        && gap < -0.2 && threat.nearTerm() > 0.35) {
                    d.intent.blocking = true;
                    d.idea("shield up on the approach");
                }
            }
            case REPOSITION -> {
                if (candidate != null && config.combat.shieldUse && world.inventory.hasShield()
                        && candidate.distance < config.combat.attackReach + 0.5
                        && threat.nearTerm() > 0.35) {
                    d.intent.blocking = true;
                    d.idea("shield up while repositioning");
                }
                PlacementController.PlacementRequest p = placement.evaluate(world, config, candidate, sel.goal());
                if (p != null) {
                    d.intent.placeAt = p.pos();
                    d.intent.placeItem = p.itemKeyword();
                    d.idea(p.why());
                }
            }
            default -> { }
        }

        // ---- halt guard -----------------------------------------------------------------
        // A halt intent is produced by the safety layer, never by the planner. If one arrives here
        // it means the runtime is shutting down, so strip every action to be safe.
        if (d.intent.goal == Goal.HALT) d.intent.clearActions();

        // ---- warnings the UI shows -----------------------------------------------------
        if (self.inCobweb) d.warn("Stuck in a cobweb");
        if (candidate != null && candidate.blocking && !world.inventory.has("axe")) {
            d.warn("Shield up and no axe to break it");
        }
        if (world.inventory.totalBlocks() == 0 && config.placement.enabled) d.warn("No blocks available");
        if (threat.incomingProjectiles() > 0) d.warn("Incoming projectile");
        if (self.shieldDisabledTicks > 0) d.warn("Shield stunned for " + (self.shieldDisabledTicks / 20.0) + "s");

        d.intent.reason = d.headline();
        return d;
    }

    public OpponentModel opponents() { return opponents; }

    /** Why the planner moved the way it did on the last tick; shown in the movement tab. */
    public String lastMoveWhy() { return lastMoveWhy == null ? "no movement planned yet" : lastMoveWhy; }
    public AimController aim() { return aim; }
    public MovementPlanner movement() { return movement; }
    public PlacementController placement() { return placement; }
    public ThreatAssessor.Assessment lastThreat() { return lastAssessment; }
    public MotionPredictor predictor() { return predictor; }
    public CombatController.Swing lastSwing() { return lastSwing; }

    public void reset() {
        targetSelector.reset();
        goalSelector.reset();
        placement.reset();
        ranged.reset();
        loot.resetTrip();
        opponents.reset();
        movement = new MovementPlanner(seed);
        aim = new AimController(seed);
        aim.resetTo(new SelfState());
        lastGoal = null;
        lastTarget = null;
        lastSwing = null;
    }
}
