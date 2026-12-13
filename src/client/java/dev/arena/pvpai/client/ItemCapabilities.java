package dev.arena.pvpai.client;

import java.util.Set;

/**
 * Item capability tables by registry id.
 *
 * <p>This is the "configurable capability system" the design asks for, in its simplest honest
 * form: a known list for vanilla behaviour, plus conservative defaults for anything modded. It
 * exists so the AI never pretends to understand an arbitrary item - an unknown item is treated as
 * "not food, not healing, not a weapon" unless its id matches one of these patterns.
 */
public final class ItemCapabilities {

    private ItemCapabilities() {}

    private static final Set<String> EDIBLE = Set.of(
            "bread", "apple", "golden_apple", "enchanted_golden_apple", "carrot", "golden_carrot",
            "potato", "baked_potato", "beetroot", "beetroot_soup", "mushroom_stew", "rabbit_stew",
            "beef", "cooked_beef", "porkchop", "cooked_porkchop", "chicken", "cooked_chicken",
            "mutton", "cooked_mutton", "rabbit", "cooked_rabbit", "cod", "cooked_cod", "salmon",
            "cooked_salmon", "melon_slice", "sweet_berries", "glow_berries", "cookie", "cake",
            "pumpkin_pie", "dried_kelp", "honey_bottle", "chorus_fruit", "rotten_flesh",
            "spider_eye", "poisonous_potato", "pufferfish", "suspicious_stew"
    );

    private static final Set<String> HEALING = Set.of(
            "golden_apple", "enchanted_golden_apple", "honey_bottle", "totem_of_undying",
            "lingering_potion", "splash_potion", "potion"
    );

    private static final Set<String> ARMOUR_PART = Set.of(
            "helmet", "chestplate", "leggings", "boots"
    );

    public static boolean isEdible(String shortName) {
        return EDIBLE.contains(shortName);
    }

    public static boolean isHealing(String shortName) {
        if (HEALING.contains(shortName)) return true;
        if (shortName.contains("potion")) return true;
        return isEdible(shortName) && (shortName.contains("golden") || shortName.contains("honey"));
    }

    public static boolean isArmour(String shortName) {
        for (String part : ARMOUR_PART) if (shortName.endsWith(part)) return true;
        return shortName.equals("shield") || shortName.equals("elytra") || shortName.equals("turtle_helmet");
    }

    public static boolean isWeapon(String shortName) {
        return shortName.endsWith("_sword") || shortName.endsWith("_axe")
                || shortName.equals("mace") || shortName.equals("trident")
                || shortName.equals("bow") || shortName.equals("crossbow")
                || shortName.contains("spear");
    }

    /** True for the blocks that are worth carrying for cover and escapes. */
    public static boolean isUsefulBlock(String shortName) {
        return shortName.contains("cobble") || shortName.contains("planks") || shortName.contains("stone")
                || shortName.contains("dirt") || shortName.contains("deepslate") || shortName.contains("obsidian")
                || shortName.contains("cobweb") || shortName.contains("scaffolding") || shortName.contains("ladder");
    }
}
