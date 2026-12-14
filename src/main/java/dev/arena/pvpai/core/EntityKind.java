package dev.arena.pvpai.core;

/** What sort of thing the AI is looking at. Only categories the AI can observe are listed. */
public enum EntityKind {
    PLAYER,
    HOSTILE_MOB,
    /** Arrow, trident, fireball and similar things that can hurt the player. */
    PROJECTILE,
    /** Dropped item. */
    ITEM,
    /** End crystal, primed TNT and similar - dangerous until proven otherwise. */
    EXPLOSIVE,
    OTHER
}
