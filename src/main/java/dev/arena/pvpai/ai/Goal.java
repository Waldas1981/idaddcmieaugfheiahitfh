package dev.arena.pvpai.ai;

/** High level intent chosen by the goal selector. Ordered roughly by urgency. */
public enum Goal {
    /** Emergency stop / all inputs released. */
    HALT,
    /** Lethal threat right now: lava, void, fall, fatal combo. */
    SURVIVE_IMMEDIATE,
    /** Opponent is dead or gone. */
    IDLE,
    /** Disengage, break line of sight, reset the fight. */
    RETREAT,
    /** Create the space needed for a heal, then heal. */
    HEAL,
    /** Right now is a bad moment to attack; stabilise, block, or reposition. */
    DEFEND,
    /** Ranged pressure only, no melee commit. */
    POKE,
    /** Close the gap to a reachable opponent. */
    APPROACH,
    /** Land a hit, and follow it up when the timing is right. */
    ATTACK,
    /** Exploit a specific opening (shield break, web, fall damage window). */
    EXPLOIT,
    /** Take a useful ground item while it is safe. */
    LOOT,
    /** Terrain work: cover, escape route, high ground. */
    REPOSITION;

    public boolean isCombat() {
        return this == ATTACK || this == EXPLOIT || this == POKE || this == APPROACH;
    }
}
