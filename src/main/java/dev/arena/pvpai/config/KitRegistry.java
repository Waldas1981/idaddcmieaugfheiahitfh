package dev.arena.pvpai.config;

import dev.arena.pvpai.config.PvpConfig.KitProfile;
import dev.arena.pvpai.config.PvpConfig.Support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in kit catalog.
 *
 * <p>Honesty note that is also surfaced in the UI: only the {@link Support#VERIFIED} kits use
 * mechanics that vanilla Minecraft actually implements and that this mod was written against.
 * Everything else is a <em>category template</em> - a label plus sensible defaults that the user
 * still has to confirm against their own server. Listing a kit here never means "fully supported".
 */
public final class KitRegistry {
    private KitRegistry() {}

    private static final Map<String, KitProfile> KITS = new LinkedHashMap<>();

    static {
        // ---- Verified vanilla categories -------------------------------------------------
        add(kit("vanilla_sword", "Sword PvP", "sword", Support.VERIFIED,
                "Vanilla 1.9+ sword combat: attack cooldown, crits on a falling hit, sprint knockback.",
                List.of("sword"), true, List.of("golden_apple", "food"),
                List.of("cobblestone"), false, false, false, false, 2.7, 8.0, 0.55));

        add(kit("sword_shield", "Sword + Shield", "sword", Support.VERIFIED,
                "Sword with an offhand shield. Shield stun rules are vanilla: axe hits disable shields for 5 s.",
                List.of("sword", "axe"), true, List.of("golden_apple", "food"),
                List.of("cobblestone"), false, false, false, false, 2.7, 8.0, 0.5));

        add(kit("axe_shield", "Axe + Shield", "axe", Support.VERIFIED,
                "Axe as the primary weapon: heavier hits, slower recovery, breaks shields on hit.",
                List.of("axe", "sword"), true, List.of("golden_apple", "food"),
                List.of("cobblestone"), false, false, false, false, 2.7, 9.0, 0.6));

        add(kit("mixed_axe_sword", "Mixed Axe + Sword", "mixed", Support.VERIFIED,
                "Sword for follow-ups, axe for shield-breaking, both weapon slots hotbared.",
                List.of("sword", "axe"), true, List.of("golden_apple", "food"),
                List.of("cobblestone"), false, false, false, false, 2.7, 7.0, 0.62));

        add(kit("uhc", "UHC", "smp", Support.VERIFIED,
                "Vanilla survival combat with limited healing. Every golden apple counts.",
                List.of("sword", "axe", "bow"), true, List.of("golden_apple"),
                List.of("cobblestone", "water_bucket"), true, false, false, false, 2.8, 10.0, 0.45));

        add(kit("golden_apple", "Gapple PvP", "smp", Support.VERIFIED,
                "Golden apples as the main sustain. Pre-chew timing matters more than raw damage.",
                List.of("sword", "axe"), true, List.of("golden_apple", "enchanted_golden_apple"),
                List.of("cobblestone"), false, false, false, false, 2.7, 9.5, 0.5));

        add(kit("bow", "Bow", "ranged", Support.VERIFIED,
                "Charge-based bow with arrow drop. Uses wind-up prediction and releases on confidence.",
                List.of("bow", "sword"), false, List.of("golden_apple", "food"),
                List.of(), true, false, false, false, 12.0, 12.0, 0.4));

        add(kit("crossbow", "Crossbow", "ranged", Support.VERIFIED,
                "Crossbow: instant release after loading. Piercing ignores shields in vanilla.",
                List.of("crossbow", "sword"), false, List.of("golden_apple", "food"),
                List.of(), true, false, false, false, 10.0, 12.0, 0.45));

        add(kit("trident", "Trident", "ranged", Support.VERIFIED,
                "Thrown trident with Loyalty returns to the owner; melee mode is a slow axe-class hit.",
                List.of("trident", "sword"), false, List.of("golden_apple", "food"),
                List.of(), true, false, false, false, 6.0, 11.0, 0.45));

        add(kit("crystal", "Crystal PvP", "crystal", Support.EXPERIMENTAL,
                "End crystal + obsidian placement. Damage modelling is approximate and server rules vary.",
                List.of("sword", "axe"), true, List.of("golden_apple", "totem"),
                List.of("obsidian"), false, false, false, true, 2.7, 12.0, 0.35));

        add(kit("mace", "Mace", "mace", Support.EXPERIMENTAL,
                "Mace smash requires real fall distance; the AI refuses any drop it cannot clear safely.",
                List.of("mace", "sword"), true, List.of("golden_apple"),
                List.of("cobblestone"), false, false, false, false, 3.0, 10.0, 0.4));

        add(kit("cobweb", "Cobweb Control", "control", Support.EXPERIMENTAL,
                "Web placement for control and escape. Self-webbing is experimental and off by default.",
                List.of("sword", "axe"), true, List.of("golden_apple", "food"),
                List.of("cobweb", "cobblestone"), false, true, false, false, 2.7, 8.5, 0.5));

        add(kit("pot", "Potion PvP", "smp", Support.EXPERIMENTAL,
                "Splash healing and debuffs. Potion timing is modelled, but kit rules are server specific.",
                List.of("sword", "axe"), true, List.of("potion", "golden_apple"),
                List.of("cobblestone"), false, false, false, false, 2.7, 9.0, 0.5));

        add(kit("explosive", "Explosive / TNT Minecart", "explosive", Support.UNSUPPORTED,
                "Not implemented. Explosive self-damage modelling is incomplete, so requests are refused.",
                List.of("sword"), true, List.of("golden_apple"),
                List.of(), false, false, true, false, 2.7, 12.0, 0.2));

        add(kit("elytra", "Elytra / Aerial", "aerial", Support.UNSUPPORTED,
                "Not implemented. Aerial pathing and rocket combat are out of scope for this build.",
                List.of("sword"), false, List.of("golden_apple"),
                List.of(), false, false, false, false, 3.0, 10.0, 0.3));

        add(kit("custom", "Custom Kit", "sword", Support.EXPERIMENTAL,
                "Blank template. Fill in your server's items; the AI only uses what it can actually find.",
                List.of("sword", "axe"), true, List.of("golden_apple", "food"),
                List.of("cobblestone"), false, false, false, false, 2.7, 8.0, 0.55));
    }

    private static void add(KitProfile k) { KITS.put(k.id, k); }

    private static KitProfile kit(String id, String name, String category, Support support, String notes,
                                  List<String> weapons, boolean shield, List<String> healing,
                                  List<String> blocks, boolean ranged, boolean cobwebs,
                                  boolean explosives, boolean lava,
                                  double range, double retreatHealth, double aggression) {
        KitProfile k = new KitProfile();
        k.id = id;
        k.name = name;
        k.category = category;
        k.support = support;
        k.notes = notes;
        k.weapons = new ArrayList<>(weapons);
        k.shield = shield;
        k.healing = new ArrayList<>(healing);
        k.blocks = new ArrayList<>(blocks);
        k.ranged = ranged;
        k.cobwebs = cobwebs;
        k.explosives = explosives;
        k.lava = lava;
        k.preferredRange = range;
        k.retreatHealth = retreatHealth;
        k.aggression = aggression;
        return k;
    }

    public static KitProfile defaultKit() { return KITS.get("vanilla_sword"); }

    /** Looks a kit up by id, falling back to the default kit so callers never see null. */
    public static KitProfile byId(String id) {
        if (id == null) return defaultKit();
        KitProfile exact = KITS.get(id);
        if (exact != null) return exact;
        for (KitProfile k : all()) if (k.id.equalsIgnoreCase(id)) return k;
        return defaultKit();
    }

    public static List<KitProfile> all() { return new ArrayList<>(KITS.values()); }
}
