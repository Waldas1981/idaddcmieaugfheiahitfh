package dev.arena.pvpai.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Root configuration for the PvP AI. Every field here is read by real code; in-game
 * switches in the UI write straight into this bean and the AI reacts on the next tick.
 *
 * <p>Defaults are deliberately conservative: the AI never takes control until the user
 * explicitly starts it, hazardous placement is off, and destructive placement (lava,
 * explosives) is disabled until enabled in a permitted environment.
 */
public final class PvpConfig {

    public int schemaVersion = 2;

    public General general = new General();
    public Combat combat = new Combat();
    public Movement movement = new Movement();
    public Placement placement = new Placement();
    public Healing healing = new Healing();
    public InventorySettings inventory = new InventorySettings();
    public Looting looting = new Looting();
    public Targeting targeting = new Targeting();
    public Safety safety = new Safety();
    public Learning learning = new Learning();
    public Logging logging = new Logging();
    public KitConfig kit = new KitConfig();
    public ServerProfile server = new ServerProfile();
    public Auto auto = new Auto();

    // ------------------------------------------------------------------ beans

    public static final class General {
        /** True only while the AI is actively controlling the player. Not persisted as enabled on login. */
        public transient boolean running = false;
        /** Master switch: when false the AI refuses to start at all. */
        public boolean masterEnabled = true;
        /** Reaction delay floor in milliseconds; the AI never acts faster than this. */
        public int reactionDelayMs = 110;
        /** How often the full decision cycle runs, in game ticks (1 = every tick). */
        public int decisionIntervalTicks = 1;
        /** Humanisation: extra random delay added to actions, in ticks. */
        public int humanisationJitterTicks = 2;
        /** How far ahead the movement predictor extrapolates opponent motion. */
        public int predictionHorizonTicks = 6;
        /** Show the compact on-screen status panel while running. */
        public boolean showHud = true;
    }

    public static final class Combat {
        public boolean enabled = true;
        /** Use critical hits when the drop distance requirement is met. */
        public boolean criticalHits = true;
        /** Minimum cooldown between deliberate critical-hit jumps. */
        public int critJumpCooldownTicks = 18;
        /** Reset sprint between hits where that mechanic applies to the kit. */
        public boolean sprintReset = true;
        /** Attack only when the target centre is within this horizontal distance. */
        public double attackReach = 3.0;
        /** Extra margin kept away from the exact reach boundary. */
        public double reachSafetyMargin = 0.15;
        /**
         * Minimum horizontal spacing the planner accepts while attacking. Below this the AI is
         * inside the opponent's own reach and orbits out instead of trading.
         */
        public double minSpacing = 1.1;
        /** Maximum horizontal distance pursued during a combo. */
        public double comboChaseDistance = 4.5;
        /** Do not pursue a knocked-back target further than this. */
        public double maxPursueDistance = 9.0;
        /** Below this health the AI prefers to create space. */
        public double retreatHealth = 8.0;
        public boolean shieldUse = true;
        /** Only raise the shield when a threat is actually incoming (avoid turtle mode). */
        public boolean shieldOnlyOnThreat = true;
        /** Switch to an axe to break an active shield, when the kit allows it. */
        public boolean shieldBreakWithAxe = true;
        public int weaponSwitchCooldownTicks = 8;
        /** Maximum turn speed in degrees per second, used for aim smoothing. */
        public double maxTurnDegreesPerSecond = 240.0;
        /** Random aim error half-angle in degrees; keeps the aim human-like. */
        public double aimErrorDegrees = 2.5;
        public boolean rangedEnabled = true;
        public double rangedMinDistance = 6.0;
        public double rangedMaxDistance = 28.0;
        public double rangedPullTimeSeconds = 1.1;
        /** 0 = cautious, 1 = all-in. Scales how eagerly the AI takes trades. */
        public double aggression = 0.55;
        /** 0 = avoid risk, 1 = accepts risk. Gates hazardous placements and dives. */
        public double riskTolerance = 0.35;
        /** Preferred weapon order for melee, highest priority first. */
        public List<String> weaponPriority = new ArrayList<>(List.of("sword", "axe", "mace", "spear", "trident"));
    }

    public static final class Movement {
        public boolean enabled = true;
        public boolean sprint = true;
        public boolean strafing = true;
        /** How often to reverse strafe direction, in ticks. */
        public int strafeSwitchTicks = 14;
        /** Chance of a direction change at each interval (0..1) for less predictability. */
        public double strafeRandomness = 0.55;
        public boolean jumpForObstacles = true;
        public boolean avoidHazards = true;
        public boolean avoidEdges = true;
        /** Number of ticks without progress before the AI declares itself stuck. */
        public int stuckTicks = 25;
        /** Backpedal while attacking when low on health. */
        public boolean backpedalWhenLow = true;
        /** Use water bucket to save a dangerous fall if available. */
        public boolean fallSaveWater = true;
        /** Maximum A* nodes explored per path request. */
        public int pathMaxNodes = 900;
        /** Recompute the path at most this often (ticks). */
        public int pathRefreshTicks = 10;
    }

    public static final class Placement {
        public boolean enabled = true;
        public boolean allowBlocks = true;
        /** Hard cap on blocks placed in a single fight. */
        public int blockBudget = 24;
        public boolean allowCobweb = true;
        /** Experimental: web yourself to buy healing time. Off until you have tested it. */
        public boolean cobwebSelfHeal = false;
        public boolean allowWater = true;
        public boolean allowLava = false;
        public boolean allowTrapdoor = false;
        public boolean allowScaffold = true;
        /** Refuse placements that could trap the AI for longer than two seconds. */
        public boolean avoidSelfTrap = true;
        /** Abort a placement when the target is closer than this. */
        public double minPlacementDistance = 1.2;
    }

    public static final class Healing {
        public boolean enabled = true;
        /** Start looking for a heal below this health. */
        public double healAtHealth = 12.0;
        /** Below this health, healing outranks everything except escaping. */
        public double emergencyHealth = 6.0;
        public List<String> healPriority = new ArrayList<>(List.of("golden_apple", "enchanted_golden_apple", "potion", "food"));
        /** Only heal when the opponent is at least this far away (or blocked). */
        public double safeHealDistance = 5.0;
        /** Require cover or a blocked line of sight before a long heal. */
        public boolean requireCoverForLongHeal = true;
        /** Do not waste golden apples above this health. */
        public double gappleHealthCeiling = 17.0;
        /** Eat regular food above this hunger level. */
        public int foodHungerThreshold = 17;
    }

    public static final class InventorySettings {
        public boolean enabled = true;
        public boolean autoEquipArmour = true;
        public boolean autoHotbarLayout = true;
        /** Opening the inventory mid-fight is risky; disabled unless the user accepts it. */
        public boolean interactDuringCombat = false;
        /** Refuse to drop anything unless the user asked for it. */
        public boolean allowDrops = false;
        /** Prefer keeping weapons in the first hotbar slots. */
        public List<String> hotbarPriority = new ArrayList<>(List.of("sword", "axe", "shield", "golden_apple", "blocks", "bow", "water_bucket"));
    }

    public static final class Looting {
        public boolean enabled = true;
        public double maxPickupDistance = 6.0;
        /** Stop looting when health drops below this. */
        public double minHealthToLoot = 10.0;
        public boolean interruptOnDamage = true;
        public int maxItemsPerTrip = 6;
        public List<String> interestedKeywords = new ArrayList<>(List.of("sword", "axe", "apple", "potion", "shield", "totem", "arrow", "block"));
    }

    public static final class Targeting {
        public boolean attackPlayers = true;
        public boolean attackHostileMobs = true;
        public boolean requireLineOfSight = true;
        public double maxTargetDistance = 32.0;
        public int switchCooldownTicks = 20;
        /** Player names that must never be attacked (teammates, staff). */
        public List<String> ignoreNames = new ArrayList<>();
        /** True keeps the same target until it is lost, false picks the closest each cycle. */
        public boolean stickyTarget = true;
        /** Do not attack players on the same team/scoreboard team where detectable. */
        public boolean respectTeams = true;
    }

    public static final class Safety {
        /** The user must tick this in the UI before the AI can start. */
        public boolean stopOnDeath = true;
        public boolean stopOnDisconnect = true;
        public boolean stopOnDimensionChange = true;
        public boolean stopOnScreenOpen = true;
        public boolean visibleIndicator = true;
        /** Release all synthetic inputs when the emergency stop fires. */
        public boolean hardReleaseInputs = true;
        /** Auto-stop when a server sends a message containing any of these words. */
        public List<String> stopKeywords = new ArrayList<>(List.of("ban", "kick", "hack", "cheat", "macro"));
    }

    public static final class Learning {
        public boolean enabled = false;
        public boolean recordingConsent = false;
        public boolean recordDemonstrations = false;
        public int minSamplesBeforeTraining = 5000;
        public String modelFile = "models/pvpai-model.bin";
        /** When true and no model is present, the rule engine drives the AI. */
        public boolean fallbackToRules = true;
        public double imitationBlend = 0.35;
    }

    public static final class Logging {
        public int maxLines = 200;
        public boolean toChat = false;
        public boolean toFile = true;
        public boolean verbose = false;
    }

    /**
     * Automatic mode: one Start press and the AI decides which behaviours to use from what the
     * player is actually carrying. These are saved preferences; the per-session choices the
     * automatic planner makes at runtime are kept in a separate {@code AutoPlan} and are never
     * written back here, so an automatic decision cannot silently overwrite what the user set.
     */
    public static final class Auto {
        /** Default on: Start scans and adapts with no further clicks. */
        public boolean enabled = true;
        /** Refresh the behaviour plan every N ticks while running. */
        public int rescanEveryTicks = 20;
        /** Select a kit profile from the inventory at Start. */
        public boolean detectKit = true;
        /** Only enable behaviours the inventory actually supports. */
        public boolean requireItems = true;
        /** Max ticks an action may keep failing before it is parked for the session. */
        public int actionFailLimit = 2;
    }

    public static final class KitConfig {
        public String active = "vanilla_sword";
        public List<KitProfile> profiles = new ArrayList<>();
    }

    public static final class ServerProfile {
        public String name = "private_test";
        public boolean assumeVanillaCombat = true;
        public boolean assumeShieldStun = true;
        public boolean assumeKnockbackNormal = true;
        public boolean inventoryAllowedInCombat = false;
        public boolean blockPlacementAllowed = true;
        public boolean explosivesAllowed = false;
        public boolean crystalPvpAllowed = false;
        public boolean automationAllowed = true;
        public List<String> disabledItems = new ArrayList<>();
    }

    /** A kit description: which items exist, what the AI may do with them, how sure we are. */
    public static final class KitProfile {
        public String id = "custom";
        public String name = "Custom";
        public String category = "sword";
        public String notes = "Custom kit, no verified mechanics beyond vanilla defaults.";
        public Support support = Support.EXPERIMENTAL;
        public List<String> weapons = new ArrayList<>(List.of("sword"));
        public boolean shield = true;
        public List<String> healing = new ArrayList<>(List.of("golden_apple"));
        public List<String> blocks = new ArrayList<>(List.of("cobblestone"));
        public boolean ranged = false;
        public boolean cobwebs = false;
        public boolean explosives = false;
        public boolean lava = false;
        public double preferredRange = 2.6;
        public double retreatHealth = 8.0;
        public double aggression = 0.55;

        public KitProfile copy() {
            KitProfile k = new KitProfile();
            k.id = id; k.name = name; k.category = category; k.notes = notes; k.support = support;
            k.weapons = new ArrayList<>(weapons);
            k.shield = shield;
            k.healing = new ArrayList<>(healing);
            k.blocks = new ArrayList<>(blocks);
            k.ranged = ranged;
            k.cobwebs = cobwebs;
            k.explosives = explosives;
            k.lava = lava;
            k.preferredRange = preferredRange;
            k.retreatHealth = retreatHealth;
            k.aggression = aggression;
            return k;
        }
    }

    public enum Support { VERIFIED, EXPERIMENTAL, UNSUPPORTED }

    // ------------------------------------------------------------------ helpers

    /** Deep copy via JSON round trip, used when switching kits or resetting a session. */
    public String toJson() { return Json.write(this); }

    public static PvpConfig fromJson(String text) {
        PvpConfig cfg = new PvpConfig();
        Object tree = Json.parse(text);
        ConfigBinder.apply(cfg, tree);
        return cfg;
    }

    /**
     * Explicit deep copy. Deliberately NOT a JSON round trip: that flattens List<KitProfile> into
     * raw maps, which then fail on activeKit() during play. Every mutable member is copied here.
     */
    public PvpConfig deepCopy() {
        PvpConfig c = new PvpConfig();
        c.schemaVersion = this.schemaVersion;

        c.general.running = this.general.running;
        c.general.masterEnabled = this.general.masterEnabled;
        c.general.reactionDelayMs = this.general.reactionDelayMs;
        c.general.decisionIntervalTicks = this.general.decisionIntervalTicks;
        c.general.humanisationJitterTicks = this.general.humanisationJitterTicks;
        c.general.predictionHorizonTicks = this.general.predictionHorizonTicks;
        c.general.showHud = this.general.showHud;

        c.combat.enabled = this.combat.enabled;
        c.combat.criticalHits = this.combat.criticalHits;
        c.combat.critJumpCooldownTicks = this.combat.critJumpCooldownTicks;
        c.combat.sprintReset = this.combat.sprintReset;
        c.combat.attackReach = this.combat.attackReach;
        c.combat.reachSafetyMargin = this.combat.reachSafetyMargin;
        c.combat.minSpacing = this.combat.minSpacing;
        c.combat.comboChaseDistance = this.combat.comboChaseDistance;
        c.combat.maxPursueDistance = this.combat.maxPursueDistance;
        c.combat.retreatHealth = this.combat.retreatHealth;
        c.combat.shieldUse = this.combat.shieldUse;
        c.combat.shieldOnlyOnThreat = this.combat.shieldOnlyOnThreat;
        c.combat.shieldBreakWithAxe = this.combat.shieldBreakWithAxe;
        c.combat.weaponSwitchCooldownTicks = this.combat.weaponSwitchCooldownTicks;
        c.combat.maxTurnDegreesPerSecond = this.combat.maxTurnDegreesPerSecond;
        c.combat.aimErrorDegrees = this.combat.aimErrorDegrees;
        c.combat.rangedEnabled = this.combat.rangedEnabled;
        c.combat.rangedMinDistance = this.combat.rangedMinDistance;
        c.combat.rangedMaxDistance = this.combat.rangedMaxDistance;
        c.combat.rangedPullTimeSeconds = this.combat.rangedPullTimeSeconds;
        c.combat.aggression = this.combat.aggression;
        c.combat.riskTolerance = this.combat.riskTolerance;
        c.combat.weaponPriority = new ArrayList<>(this.combat.weaponPriority);

        c.movement.enabled = this.movement.enabled;
        c.movement.sprint = this.movement.sprint;
        c.movement.strafing = this.movement.strafing;
        c.movement.strafeSwitchTicks = this.movement.strafeSwitchTicks;
        c.movement.strafeRandomness = this.movement.strafeRandomness;
        c.movement.jumpForObstacles = this.movement.jumpForObstacles;
        c.movement.avoidHazards = this.movement.avoidHazards;
        c.movement.avoidEdges = this.movement.avoidEdges;
        c.movement.stuckTicks = this.movement.stuckTicks;
        c.movement.backpedalWhenLow = this.movement.backpedalWhenLow;
        c.movement.fallSaveWater = this.movement.fallSaveWater;
        c.movement.pathMaxNodes = this.movement.pathMaxNodes;
        c.movement.pathRefreshTicks = this.movement.pathRefreshTicks;

        c.placement.enabled = this.placement.enabled;
        c.placement.allowBlocks = this.placement.allowBlocks;
        c.placement.blockBudget = this.placement.blockBudget;
        c.placement.allowCobweb = this.placement.allowCobweb;
        c.placement.cobwebSelfHeal = this.placement.cobwebSelfHeal;
        c.placement.allowWater = this.placement.allowWater;
        c.placement.allowLava = this.placement.allowLava;
        c.placement.allowTrapdoor = this.placement.allowTrapdoor;
        c.placement.allowScaffold = this.placement.allowScaffold;
        c.placement.avoidSelfTrap = this.placement.avoidSelfTrap;
        c.placement.minPlacementDistance = this.placement.minPlacementDistance;

        c.healing.enabled = this.healing.enabled;
        c.healing.healAtHealth = this.healing.healAtHealth;
        c.healing.emergencyHealth = this.healing.emergencyHealth;
        c.healing.healPriority = new ArrayList<>(this.healing.healPriority);
        c.healing.safeHealDistance = this.healing.safeHealDistance;
        c.healing.requireCoverForLongHeal = this.healing.requireCoverForLongHeal;
        c.healing.gappleHealthCeiling = this.healing.gappleHealthCeiling;
        c.healing.foodHungerThreshold = this.healing.foodHungerThreshold;

        c.inventory.enabled = this.inventory.enabled;
        c.inventory.autoEquipArmour = this.inventory.autoEquipArmour;
        c.inventory.autoHotbarLayout = this.inventory.autoHotbarLayout;
        c.inventory.interactDuringCombat = this.inventory.interactDuringCombat;
        c.inventory.allowDrops = this.inventory.allowDrops;
        c.inventory.hotbarPriority = new ArrayList<>(this.inventory.hotbarPriority);

        c.looting.enabled = this.looting.enabled;
        c.looting.maxPickupDistance = this.looting.maxPickupDistance;
        c.looting.minHealthToLoot = this.looting.minHealthToLoot;
        c.looting.interruptOnDamage = this.looting.interruptOnDamage;
        c.looting.maxItemsPerTrip = this.looting.maxItemsPerTrip;
        c.looting.interestedKeywords = new ArrayList<>(this.looting.interestedKeywords);

        c.targeting.attackPlayers = this.targeting.attackPlayers;
        c.targeting.attackHostileMobs = this.targeting.attackHostileMobs;
        c.targeting.requireLineOfSight = this.targeting.requireLineOfSight;
        c.targeting.maxTargetDistance = this.targeting.maxTargetDistance;
        c.targeting.switchCooldownTicks = this.targeting.switchCooldownTicks;
        c.targeting.ignoreNames = new ArrayList<>(this.targeting.ignoreNames);
        c.targeting.stickyTarget = this.targeting.stickyTarget;
        c.targeting.respectTeams = this.targeting.respectTeams;

        c.safety.stopOnDeath = this.safety.stopOnDeath;
        c.safety.stopOnDisconnect = this.safety.stopOnDisconnect;
        c.safety.stopOnDimensionChange = this.safety.stopOnDimensionChange;
        c.safety.stopOnScreenOpen = this.safety.stopOnScreenOpen;
        c.safety.visibleIndicator = this.safety.visibleIndicator;
        c.safety.hardReleaseInputs = this.safety.hardReleaseInputs;
        c.safety.stopKeywords = new ArrayList<>(this.safety.stopKeywords);

        c.learning.enabled = this.learning.enabled;
        c.learning.recordingConsent = this.learning.recordingConsent;
        c.learning.recordDemonstrations = this.learning.recordDemonstrations;
        c.learning.minSamplesBeforeTraining = this.learning.minSamplesBeforeTraining;
        c.learning.modelFile = this.learning.modelFile;
        c.learning.fallbackToRules = this.learning.fallbackToRules;
        c.learning.imitationBlend = this.learning.imitationBlend;

        c.logging.maxLines = this.logging.maxLines;
        c.logging.toChat = this.logging.toChat;
        c.logging.toFile = this.logging.toFile;
        c.logging.verbose = this.logging.verbose;

        c.kit.active = this.kit.active;
        c.kit.profiles = new ArrayList<>();
        for (KitProfile k : this.kit.profiles) c.kit.profiles.add(k.copy());

        c.server.name = this.server.name;
        c.server.assumeVanillaCombat = this.server.assumeVanillaCombat;
        c.server.assumeShieldStun = this.server.assumeShieldStun;
        c.server.assumeKnockbackNormal = this.server.assumeKnockbackNormal;
        c.server.inventoryAllowedInCombat = this.server.inventoryAllowedInCombat;
        c.server.blockPlacementAllowed = this.server.blockPlacementAllowed;
        c.server.explosivesAllowed = this.server.explosivesAllowed;
        c.server.crystalPvpAllowed = this.server.crystalPvpAllowed;
        c.server.automationAllowed = this.server.automationAllowed;
        c.server.disabledItems = new ArrayList<>(this.server.disabledItems);

        c.auto.enabled = this.auto.enabled;
        c.auto.rescanEveryTicks = this.auto.rescanEveryTicks;
        c.auto.detectKit = this.auto.detectKit;
        c.auto.requireItems = this.auto.requireItems;
        c.auto.actionFailLimit = this.auto.actionFailLimit;
        return c;
    }

    public KitProfile activeKit() {
        for (KitProfile k : kit.profiles) {
            if (k.id.equals(kit.active)) return k;
        }
        return KitRegistry.defaultKit();
    }
}
