package dev.arena.pvpai.dev;

import dev.arena.pvpai.ai.AiEngine;
import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.ai.Goal;
import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.log.ActivityLog;
import dev.arena.pvpai.math.Vec3;

/**
 * One simulated duel between the AI and a scripted opponent.
 *
 * <p><b>This is a model, not Minecraft.</b> It implements the handful of combat rules that decide
 * most exchanges - reach, the attack meter, the 0.6-block hitbox allowance, knockback, shields,
 * healing - with vanilla numbers, and nothing else. It cannot tell you how the AI performs against
 * a real player; it can tell you whether a change made it better or worse, which is the question
 * every tuning decision actually needs answered.
 */
public final class Duel {

    /** How the scripted opponent behaves. */
    public enum Archetype {
        /** Runs straight at you and swings as often as the meter allows. */
        RUSHER(0.22, 1.00, 0.00, false, 0.0, false),
        /** Keeps reach, circles, and only commits when you are in its own range. */
        ORBITER(0.20, 0.75, 0.45, false, 0.0, false),
        /** Holds a shield up whenever it is not swinging. */
        TURTLE(0.16, 0.45, 0.10, true, 0.0, false),
        /** Backs off to eat as soon as it drops below half health. */
        HEALER(0.19, 0.80, 0.25, false, 0.45, false),
        /** Jump-attacks for crits, the classic aggressive jump archetype. */
        JUMPER(0.21, 0.90, 0.20, false, 0.0, true);

        final double speed;
        final double aggression;
        final double strafe;
        final boolean shield;
        final double healBelow;
        final boolean jumps;

        Archetype(double speed, double aggression, double strafe, boolean shield,
                  double healBelow, boolean jumps) {
            this.speed = speed;
            this.aggression = aggression;
            this.strafe = strafe;
            this.shield = shield;
            this.healBelow = healBelow;
            this.jumps = jumps;
        }
    }

    /**
     * How good the scripted opponent's gear and timing are.
     *
     * <p>The tiers are real vanilla loadouts, not invented difficulty: sword attack speed is 1.6
     * (12.5 ticks to a full charge) and a netherite sword does 8 damage against a diamond sword's
     * 7. Tiers that are not achievable in vanilla are not tested - an opponent with a 9-tick meter
     * and an axe would be a fiction, and tuning against a fiction is how a bot ends up tuned for
     * nothing. Every row of the benchmark is reported at every tier on purpose: a single number per
     * archetype hides exactly the difference that matters.
     */
    public enum Skill {
        /** Underequipped and sloppy: iron sword, misses the full-charge window. */
        EASY(16, 6f),
        /** Same gear as the AI: diamond sword on a full 12-tick charge. */
        NORMAL(12, 7f),
        /** Better gear than the AI: netherite sword, 8 damage on a 13-tick charge. */
        HARD(13, 8f);

        final int meterTicks;
        final float damage;

        Skill(int meterTicks, float damage) {
            this.meterTicks = meterTicks;
            this.damage = damage;
        }
    }

    /** The result of one duel. */
    public record Result(Archetype archetype, boolean aiWon, boolean timedOut, int ticks,
                         int aiHits, int aiSwings, int aiCrits, int aiHeals, int aiBlocked,
                         int aiGuarded, int botHits, int botSwings, int botCrits,
                         float aiHealth, float botHealth) {
        public double accuracy() { return aiSwings == 0 ? 0 : (double) aiHits / aiSwings; }
    }

    // Vanilla combat constants.
    private static final double REACH = 3.0;
    private static final double HITBOX = 0.6;
    /** Gravity and jump impulse, in blocks per tick, matching vanilla closely enough to crit. */
    private static final double GRAVITY = 0.08;
    private static final double JUMP_VELOCITY = 0.42;
    /** Vanilla raises a shield 5 ticks after use is pressed; it does not guard instantly. */
    private static final int SHIELD_DELAY = 5;
    private static final float SWORD_DAMAGE = 7f;
    private static final float CRIT_DAMAGE = 11f;
    private static final float AXE_DAMAGE = 9f;
    private static final int METER_RECOVERY_TICKS = 12;

    private Duel() {}

    public static Result run(Archetype archetype, long seed, int maxTicks) {
        return simulate(archetype, Skill.NORMAL, seed, maxTicks, false);
    }

    /**
     * The opponent with twice the health. Nothing in vanilla makes a player that tanky, but the row
     * answers a question the other tiers cannot: does the AI still win once the fight lasts long
     * enough for its own attack meter to become the limiting factor, or does it only win because
     * five hits opens with five swings?
     */
    public static Result runTanky(Archetype archetype, Skill skill, long seed, int maxTicks) {
        return simulate(archetype, skill, seed, maxTicks, false, 40f, true);
    }

    /**
     * The same duel with shield use switched off.
     *
     * <p>This is the only way to attribute the result to the right code: if the score does not
     * change when shields are removed, the shield logic is not what is winning, and any claim that
     * it is would be false.
     */
    public static Result runWithoutShield(Archetype archetype, Skill skill, long seed, int maxTicks) {
        return simulate(archetype, skill, seed, maxTicks, false, 20f, false);
    }

    public static Result run(Archetype archetype, Skill skill, long seed, int maxTicks) {
        return simulate(archetype, skill, seed, maxTicks, false);
    }

    /** Same duel, but prints the AI's decision every few ticks. Used when tuning. */
    public static Result trace(Archetype archetype, long seed, int maxTicks) {
        return simulate(archetype, Skill.NORMAL, seed, maxTicks, true);
    }

    public static Result trace(Archetype archetype, long seed, int maxTicks, Skill skill) {
        return simulate(archetype, skill, seed, maxTicks, true);
    }

    private static Result simulate(Archetype archetype, Skill skill, long seed, int maxTicks,
                                   boolean trace) {
        return simulate(archetype, skill, seed, maxTicks, trace, 20f, true);
    }

    private static Result simulate(Archetype archetype, Skill skill, long seed, int maxTicks,
                                   boolean trace, float botStartHealth, boolean useShield) {
        java.util.Random random = new java.util.Random(seed);
        PvpConfig cfg = new PvpConfig();
        // The duel is a fair test: the AI gets no settings a player could not use.
        cfg.safety.rulesAcknowledged = true;
        cfg.server.automationAllowed = true;
        cfg.combat.shieldUse = useShield;

        FakeWorld world = new FakeWorld();
        // A real loadout carries an axe as well as a sword: the axe is the only thing that gets a
        // shield out of the way, so a duel without one is not a fair test of the AI's shield logic.
        world.snapshot.inventory = FakeWorld.inventory(
                "diamond_sword", "iron_axe", "shield", "golden_apple", "cobblestone");
        world.self().heldItem = "minecraft:diamond_sword";
        // Start positions vary per seed. A single fixed spawn made every "30 duels" run the same
        // duel 30 times, which is not a benchmark - it is one measurement repeated.
        double startAngle = random.nextDouble() * Math.PI * 2;
        double startDistance = 5.0 + random.nextDouble() * 3.0;
        double startZ = Math.sin(startAngle) * startDistance;
        double startX = Math.cos(startAngle) * startDistance;
        EntityState bot = world.addPlayer(startX, 4, startZ, "opponent");
        bot.heldItem = "minecraft:diamond_sword";
        bot.targetingPlayer = true;

        AiEngine engine = new AiEngine(cfg, new ActivityLog(200), seed);

        float aiHp = 20, botHp = botStartHealth;
        float aiMeter = 1f, botMeter = 1f;
        int aiDrawTicks = 0, botHealTicks = 0, ticksSinceDamage = 200;
        int aiHits = 0, aiSwings = 0, aiCrits = 0, aiHeals = 0, aiBlocked = 0, aiGuarded = 0;
        int botHits = 0, botSwings = 0, botCrits = 0;
        double aiY = 0, aiVy = 0, aiFall = 0, botY = 0, botVy = 0;
        int aiGuardTicks = 0, botGuardTicks = 0;
        // The inventory switch is real: if the AI asks for the axe, the next tick it is holding it.
        String aiHeld = "minecraft:diamond_sword";

        boolean aiOnGround = true, botOnGround = true;

        for (int tick = 1; tick <= maxTicks; tick++) {
            // ---- opponent decides and moves ------------------------------------------------
            Vec3 toSelf = world.self().pos.sub(bot.pos).horizontalNormalized();
            Vec3 side = toSelf.perpendicularXZ();
            double strafeSign = Math.sin(tick / 17.0 * (1 + archetype.strafe)) >= 0 ? 1 : -1;

            Vec3 wish = toSelf.scale(archetype.aggression);
            if (archetype == Archetype.ORBITER || archetype == Archetype.HEALER) {
                double want = botHp < archetype.healBelow * botStartHealth ? 7.5 : 2.4;
                double err = bot.distance - want;
                wish = toSelf.scale(Math.max(-1, Math.min(1, err)) * 0.9)
                        .add(side.scale(archetype.strafe * strafeSign));
            }
            if (archetype == Archetype.HEALER && botHp < archetype.healBelow * botStartHealth) {
                wish = toSelf.scale(-1); // run, then heal
                botHealTicks++;
                if (botHealTicks >= 32) { botHp = Math.min(botStartHealth, botHp + 8); botHealTicks = 0; }
            } else {
                botHealTicks = 0;
            }
            bot.pos = bot.pos.add(wish.horizontalNormalized().scale(archetype.speed));
            bot.velocity = wish;
            bot.inWater = false;

            // ---- observer refresh -----------------------------------------------------------
            world.step();
            bot.distance = world.self().pos.horizontalDistance(bot.pos);
            bot.lineOfSight = true;
            // Shields only exist while the opponent is not mid-swing.
            bot.blocking = botGuardTicks > SHIELD_DELAY;
            world.self().health = aiHp;
            world.self().ticksSinceDamage = ticksSinceDamage;
            world.self().heldItem = aiHeld;
            world.self().attackCooldown = aiMeter;
            // Vertical motion is simulated properly so crits are real: the engine may only claim a
            // crit when the body is genuinely airborne and falling.
            world.self().onGround = aiOnGround;
            world.self().fallDistance = aiFall;
            world.self().velocity = new Vec3(0, aiVy, 0);

            Decision d = engine.tick(world.snapshot);
            if (d.intent.switchToWeapon != null && !d.intent.switchToWeapon.isEmpty()) {
                aiHeld = "minecraft:" + (d.intent.switchToWeapon.contains("axe") ? "iron_axe"
                        : d.intent.switchToWeapon.contains("sword") ? "diamond_sword" : "diamond_sword");
            }
            // Vanilla slows a blocking player to walking speed. A shield is not free mobility, and a
            // sim that lets the AI guard and sprint at the same time is measuring a fantasy.
            double moveSpeed = world.self().blocking || d.intent.blocking ? 0.22 * 0.35 : 0.22;
            world.moveSelf(d.intent, moveSpeed);
            bot.distance = world.self().pos.horizontalDistance(bot.pos);

            // ---- vertical physics for the AI ------------------------------------------------
            if (d.intent.jump && aiOnGround) { aiVy = JUMP_VELOCITY; aiOnGround = false; }
            if (!aiOnGround) {
                aiVy -= GRAVITY;
                aiY += aiVy;
                if (aiVy < 0) aiFall += -aiVy;
                if (aiY <= 0) { aiY = 0; aiVy = 0; aiOnGround = true; aiFall = 0; }
            }
            if (aiOnGround) aiFall = 0;

            // A guard only exists SHIELD_DELAY ticks after the use key goes down. Modelling the
            // delay is the difference between an AI that guards and an AI that thinks it guards.
            // The client never releases the use key just because it swings: ActionExecutor returns
            // straight out of `act` after an attack, so a shield that is already up stays up through
            // the swing. Model that, otherwise the AI is charged a 5-tick re-raise for attacking -
            // a cost vanilla does not charge it.
            boolean useHeld = d.intent.blocking || (aiGuardTicks > 0 && d.intent.attacking());
            if (useHeld) aiGuardTicks++; else aiGuardTicks = 0;
            boolean aiGuarding = aiGuardTicks > SHIELD_DELAY && aiDrawTicks == 0;

            // ---- AI attacks -----------------------------------------------------------------
            if (d.intent.attacking()) {
                aiSwings++;
                if (aiMeter >= 0.92f) {
                    aiMeter = 0f;
                    boolean inRange = world.self().pos.horizontalDistance(bot.pos) <= REACH + HITBOX;
                    if (inRange) {
                        // A raised shield blocks a frontal hit unless an axe breaks it.
                        boolean throughShield = botGuardTicks > SHIELD_DELAY && aiHeld.endsWith("_axe");
                        if (botGuardTicks > SHIELD_DELAY && !throughShield) {
                            aiBlocked++;
                        } else {
                            aiHits++;
                            // A crit needs a real fall, exactly as the client code checks.
                            boolean crit = !aiOnGround && aiFall > 0 && aiVy < 0;
                            if (crit) { aiCrits++; botHp -= CRIT_DAMAGE; }
                            else botHp -= aiHeld.endsWith("_axe") ? AXE_DAMAGE : SWORD_DAMAGE;
                        }
                    }
                }
            }
            if (d.goal == Goal.HEAL && d.intent.useItem) {
                if (aiDrawTicks++ >= 32) { aiHp = Math.min(20, aiHp + 8); aiDrawTicks = 0; aiHeals++; }
            } else {
                aiDrawTicks = 0;
            }
            aiMeter = Math.min(1f, aiMeter + 1f / METER_RECOVERY_TICKS);

            // ---- opponent attacks -----------------------------------------------------------
            // The scripted opponent jumps too, when its archetype says so.
            if (archetype.jumps && botOnGround && bot.distance < REACH && random.nextInt(24) == 0) {
                botVy = JUMP_VELOCITY;
                botOnGround = false;
            }
            if (!botOnGround) {
                botVy -= GRAVITY;
                botY += botVy;
                if (botY <= 0) { botY = 0; botVy = 0; botOnGround = true; }
            }
            if (archetype.shield && botMeter < 0.9) botGuardTicks++; else botGuardTicks = 0;
            botMeter = Math.min(1f, botMeter + 1f / skill.meterTicks);
            double botDist = world.self().pos.horizontalDistance(bot.pos);
            boolean botWantsToSwing = botMeter >= 0.92 && botDist <= REACH + HITBOX
                    && !(archetype == Archetype.HEALER && botHp < archetype.healBelow * botStartHealth);
            if (botWantsToSwing) {
                botSwings++;
                botMeter = 0f;
                if (aiGuarding) {
                    // A real block: no damage at all, which is why the guard window matters.
                    aiGuarded++;
                } else {
                    botHits++;
                    boolean botCrit = !botOnGround && botVy < 0;
                    if (botCrit) { botCrits++; aiHp -= skill.damage * 1.5f; }
                    else aiHp -= skill.damage;
                    ticksSinceDamage = 0;
                }
            }

            if (trace) {
                System.out.printf("    t=%3d d=%.2f goal=%-10s hp=%.0f botHp=%.0f atk=%s blk=%s jump=%s air=%s vy=%.2f fall=%.2f why=%s%n",
                        tick, world.self().pos.horizontalDistance(bot.pos), d.goal, aiHp, botHp,
                        d.intent.attacking(), d.intent.blocking, d.intent.jump, !aiOnGround, aiVy, aiFall,
                        d.headline());
            }

            ticksSinceDamage++;
            if (botHp <= 0) return new Result(archetype, true, false, tick, aiHits, aiSwings, aiCrits,
                    aiHeals, aiBlocked, aiGuarded, botHits, botSwings, botCrits, aiHp, 0);
            if (aiHp <= 0) return new Result(archetype, false, false, tick, aiHits, aiSwings, aiCrits,
                    aiHeals, aiBlocked, aiGuarded, botHits, botSwings, botCrits, 0, botHp);
        }
        return new Result(archetype, false, true, maxTicks, aiHits, aiSwings, aiCrits, aiHeals,
                aiBlocked, aiGuarded, botHits, botSwings, botCrits, aiHp, botHp);
    }
}
