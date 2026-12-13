package dev.arena.pvpai.metrics;

import java.util.LinkedHashMap;
import java.util.Map;

/** Counters for the session, shown in the UI. Everything here is measured, never estimated. */
public final class SessionStats {
    public long startedAtMs;
    public long ticks;
    public int fights;
    public int hitsLanded;
    public int swings;
    public int crits;
    public int shieldBreaks;
    public int damageDealt;
    public float damageTaken;
    public int healsUsed;
    public int healsInterrupted;
    public int blocksPlaced;
    public int placementsFailed;
    public int selfTraps;
    public int escapes;
    public int escapeFailures;
    public int stuckTicks;
    public int deaths;
    public int itemsPickedUp;
    public int goalSwitches;
    public int emergencyStops;

    private final Map<String, Integer> goalCounts = new LinkedHashMap<>();

    public void noteGoal(String goal) {
        goalSwitches++;
        goalCounts.merge(goal, 1, Integer::sum);
    }

    public double hitRate() { return swings == 0 ? 0 : (double) hitsLanded / swings; }

    public Map<String, Integer> goalCounts() { return new LinkedHashMap<>(goalCounts); }

    public String summary() {
        return String.format(
                "ticks=%d fights=%d hits=%d/%d (%.0f%%) crits=%d dmg=%d/%d heals=%d blocks=%d traps=%d stops=%d",
                ticks, fights, hitsLanded, swings, hitRate() * 100, crits, damageDealt,
                (int) damageTaken, healsUsed, blocksPlaced, selfTraps, emergencyStops);
    }

    public void reset() {
        startedAtMs = System.currentTimeMillis();
        ticks = fights = hitsLanded = swings = crits = shieldBreaks = damageDealt = 0;
        damageTaken = 0;
        healsUsed = healsInterrupted = blocksPlaced = placementsFailed = selfTraps = 0;
        escapes = escapeFailures = stuckTicks = deaths = itemsPickedUp = goalSwitches = 0;
        emergencyStops = 0;
        goalCounts.clear();
    }

    public SessionStats() { startedAtMs = System.currentTimeMillis(); }
}
