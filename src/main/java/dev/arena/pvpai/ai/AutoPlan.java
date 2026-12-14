package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The per-session behaviour plan built by Automatic Mode.
 *
 * <p>Pure Java, no Minecraft types, so the whole thing is driven by the self-test suite without a
 * client. It reads a {@link WorldSnapshot} and decides which behaviours are usable <em>right now</em>
 * and how the engine should be configured to use them.
 *
 * <p>It deliberately does not modify {@link PvpConfig}. Automatic choices are session settings, kept
 * separate from the user's saved preferences; {@link #applyTo} writes them into a fresh
 * {@code PvpConfig} copy that the engine runs against, and never writes that copy back to disk.
 */
public final class AutoPlan {

    /** The fighting style detected from the inventory and surroundings. */
    public enum Style {
        /** Sword / axe melee, optionally with a shield. */
        MELEE,
        /** Bow / crossbow with ammunition available. */
        RANGED,
        /** No usable weapon: the AI can only defend, heal and reposition. */
        UNARMED
    }

    private boolean enabled;
    private String kind = "melee";
    private Style style = Style.MELEE;
    private double confidence = 0.5;
    private final List<String> behaviours = new ArrayList<>();
    private final List<String> available = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, Integer> failures = new LinkedHashMap<>();
    private boolean cobwebs;
    private boolean healing;
    private boolean blocks;
    private boolean shield;
    private boolean ranged;
    private boolean axeForShieldBreak;
    private boolean hasWaterBucket;
    private boolean hasPearl;
    private boolean hasCrossbow;
    private boolean hasBow;

    private boolean swordPresent(PvpConfig cfg) { return kind.contains("sword"); }
    private boolean axePresent(PvpConfig cfg) { return kind.contains("axe"); }

    /**
     * Picks the built-in kit profile that best matches the evidence in the inventory. Returns null
     * when nothing matches, which leaves the session on the user's saved kit.
     */
    private static String bestKit(PvpConfig cfg, boolean sword, boolean axe, boolean ranged,
                                  boolean cobwebs, boolean shield) {
        String best = null;
        int bestScore = -1;
        for (PvpConfig.KitProfile k : cfg.kit.profiles) {
            int score = 0;
            boolean kSword = k.weapons.contains("sword");
            boolean kAxe = k.weapons.contains("axe");
            boolean kRanged = k.ranged || k.category.equals("ranged");
            if (sword && kSword) score += 2;
            if (axe && kAxe) score += 2;
            if (ranged && kRanged) score += 3;
            if (!ranged && kRanged) score -= 3;
            if (shield == k.shield) score += 1;
            if (cobwebs == k.cobwebs) score += 1;
            if (k.support == PvpConfig.Support.EXPERIMENTAL) score -= 1;
            if (score > bestScore) { bestScore = score; best = k.id; }
        }
        return bestScore >= 3 ? best : null;
    }

    private AutoPlan() {}

    /** Builds a plan from one snapshot of the world. */
    public static AutoPlan build(WorldSnapshot w, PvpConfig cfg) {
        AutoPlan p = new AutoPlan();
        p.enabled = cfg.auto.enabled;
        InventorySnapshot inv = w.inventory;

        boolean sword = inv.has("_sword") || inv.has(":sword");
        boolean axe = inv.has("_axe") || inv.has(":axe");
        p.hasBow = inv.has("bow") && !inv.has("crossbow");
        p.hasCrossbow = inv.has("crossbow");
        boolean ammo = inv.count("arrow") > 0 || inv.has("firework_rocket");
        p.ranged = (p.hasBow || p.hasCrossbow) && ammo;
        p.shield = inv.hasShield();
        p.healing = inv.hasHealing();
        p.blocks = inv.totalBlocks() > 0;
        p.cobwebs = inv.has("cobweb");
        p.axeForShieldBreak = axe;
        p.hasWaterBucket = inv.has("water_bucket");
        p.hasPearl = inv.has("ender_pearl");

        // ---- which behaviours exist at all, from real item evidence -------------------------
        if (sword) p.available.add("Sword");
        if (axe) p.available.add("Axe");
        if (p.shield) p.available.add("Shield");
        if (p.ranged) p.available.add(p.hasCrossbow ? "Crossbow" : "Bow");
        if (p.healing) p.available.add("Healing");
        if (p.blocks) p.available.add("Blocks");
        if (p.cobwebs) p.available.add("Cobwebs");
        if (p.hasWaterBucket) p.available.add("Water bucket");
        if (p.hasPearl) p.available.add("Ender pearl");
        if (inv.has("totem_of_undying")) p.available.add("Totem");
        if (inv.has("mace")) p.available.add("Mace");
        if (inv.has("trident")) p.available.add("Trident");
        if (inv.has("lava_bucket")) p.available.add("Lava bucket");

        // ---- style --------------------------------------------------------------------------
        boolean melee = sword || axe || inv.has("mace") || inv.has("trident") || inv.has("spear");
        if (melee) {
            p.style = Style.MELEE;
            p.confidence = 0.9;
            p.kind = (sword && axe) ? "mixed" : axe ? "axe" : "sword";
        } else if (p.ranged) {
            p.style = Style.RANGED;
            p.confidence = 0.7;
            p.kind = p.hasCrossbow ? "crossbow" : "bow";
        } else {
            p.style = Style.UNARMED;
            p.kind = "unarmed";
            p.confidence = 0.4;
        }
        if (p.shield) p.kind = p.kind + "_shield";
        if (p.hasPearl) p.kind = p.kind + "_pearl";
        if (p.cobwebs) p.kind = p.kind + "_cobweb";

        // ---- behaviours that will be enabled -----------------------------------------------
        p.behaviours.add("Melee combat" + (p.enabled ? " (automatic)" : ""));
        if (p.shield) p.behaviours.add("Shield guard");
        if (p.axeForShieldBreak) p.behaviours.add("Axe shield-break");
        if (p.ranged) p.behaviours.add("Ranged poke");
        if (p.healing) p.behaviours.add("Automatic healing");
        if (p.blocks) p.behaviours.add("Block placement");
        if (p.cobwebs) p.behaviours.add("Cobweb placement");
        if (p.hasWaterBucket) p.behaviours.add("Water fall-save");
        if (p.hasPearl) p.behaviours.add("Pearl escape");

        // ---- honest warnings about what is missing -----------------------------------------
        if (p.style == Style.UNARMED && !p.healing && !p.blocks) {
            p.warnings.add("No weapon, healing or blocks: cannot fight, only avoid");
        } else if (p.style == Style.UNARMED) {
            p.warnings.add("No weapon in inventory: melee disabled");
        }
        if (!p.healing) p.warnings.add("No healing items");
        if (!p.blocks) p.warnings.add("No blocks for cover or escapes");
        if (p.hasBow && inv.count("arrow") <= 0) p.warnings.add("Bow but no arrows");
        if (p.hasCrossbow && !inv.has("firework_rocket") && inv.count("arrow") <= 0) {
            p.warnings.add("Crossbow but no ammo");
        }
        if (w.inWorld && p.style == Style.MELEE && !sword && !axe && !inv.has("mace")) {
            p.kind = "unarmed_melee";
        }
        return p;
    }

    /**
     * Applies this plan to a working copy of the config. The saved config is untouched; the
     * runtime uses the returned copy so the engine sees the session's automatic choices.
     */
    public PvpConfig applyTo(PvpConfig saved) {
        PvpConfig copy = saved.deepCopy();

        PvpConfig.Combat combat = copy.combat;
        PvpConfig.Placement placement = copy.placement;
        PvpConfig.Healing healingCfg = copy.healing;

        // Automatic mode can only turn things ON that the inventory supports, and turns OFF what
        // the inventory cannot do. It never turns off something the user explicitly enabled and the
        // inventory supports.
        if (!enabled) return copy;

        combat.rangedEnabled = ranged;
        combat.shieldUse = shield && saved.combat.shieldUse;
        combat.shieldBreakWithAxe = axeForShieldBreak && saved.combat.shieldBreakWithAxe;
        healingCfg.enabled = healing && saved.healing.enabled;
        placement.allowBlocks = blocks && saved.placement.allowBlocks;
        placement.allowCobweb = cobwebs && saved.placement.allowCobweb;
        placement.enabled = (blocks || cobwebs) && saved.placement.enabled;
        copy.movement.fallSaveWater = hasWaterBucket && saved.movement.fallSaveWater;

        // Kit detection from the inventory actually carried. The saved kit is never changed; only
        // the session copy points at the profile that matches what the player is holding.
        if (saved.auto.detectKit) {
            String match = bestKit(saved, swordPresent(saved), axePresent(saved),
                    ranged, cobwebs, shield);
            if (match != null) copy.kit.active = match;
        }
        return copy;
    }

    // ------------------------------------------------------------------ accessors

    public boolean enabled() { return enabled; }
    public String kind() { return kind; }
    public Style style() { return style; }
    public double confidence() { return confidence; }
    public List<String> behaviours() { return behaviours; }
    public List<String> available() { return available; }
    public List<String> warnings() { return warnings; }
    public boolean hasCobwebs() { return cobwebs; }
    public boolean hasHealing() { return healing; }
    public boolean hasBlocks() { return blocks; }
    public boolean hasShield() { return shield; }
    public boolean hasRanged() { return ranged; }
    public boolean hasAxeForShieldBreak() { return axeForShieldBreak; }
    public boolean hasWaterBucket() { return hasWaterBucket; }
    public boolean hasPearl() { return hasPearl; }

    /** True when the plan has at least one usable offensive option. */
    public boolean canFight() {
        return style != Style.UNARMED;
    }

    /** Records that a named action failed. Returns true once it has failed at least {@code limit} times. */
    public boolean noteFailure(String action, int limit) {
        int n = failures.getOrDefault(action, 0) + 1;
        failures.put(action, n);
        return n >= Math.max(1, limit);
    }

    /** Failure count for one action, for the dashboard and tests. */
    public int failureCount(String action) {
        return failures.getOrDefault(action, 0);
    }

    /** Convenience for the engine: is this named action currently parked? */
    public boolean isParked(String action, PvpConfig cfg) {
        return failures.getOrDefault(action, 0) >= Math.max(1, cfg.auto.actionFailLimit);
    }

    /** Human-readable one-liner for the dashboard. */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(style.name().toLowerCase(Locale.ROOT));
        if (!available.isEmpty()) {
            sb.append(": ");
            sb.append(String.join(", ", available));
        }
        return sb.toString();
    }

    /** A compact list for the engine's decision reasoning. */
    public String describe() {
        String s = summary();
        if (!warnings.isEmpty()) s += " - " + warnings.get(0);
        return s;
    }
}
