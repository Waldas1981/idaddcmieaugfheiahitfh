package dev.arena.pvpai.dev;

/**
 * The duel benchmark: every opponent archetype, at every skill tier, over a fixed set of seeds.
 *
 * <p>This prints numbers about the model in {@link Duel}. It says nothing about how the bot fares
 * against a human: the opponents are scripts, and a script cannot feint.
 */
public final class RunDuel {
    private RunDuel() {}

    public static void main(String[] args) {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 30;
        int ticks = args.length > 1 ? Integer.parseInt(args[1]) : 600;
        System.out.printf("%-8s %-7s %-6s %-8s %-8s %-8s %-7s %-7s %-6s%n",
                "opp", "skill", "wins", "acc", "hits", "guarded", "taken", "crits", "ticks");
        for (Duel.Skill skill : Duel.Skill.values()) {
            for (Duel.Archetype t : Duel.Archetype.values()) {
                int wins = 0;
                double acc = 0;
                int hits = 0, swings = 0, crits = 0, guarded = 0, taken = 0, totalTicks = 0;
                for (int i = 0; i < n; i++) {
                    var r = Duel.run(t, skill, 1000 + i, ticks);
                    if (r.aiWon()) wins++;
                    acc += r.accuracy();
                    hits += r.aiHits();
                    swings += r.aiSwings();
                    crits += r.aiCrits();
                    guarded += r.aiGuarded();
                    taken += r.botHits();
                    totalTicks += r.ticks();
                }
                System.out.printf("%-8s %-7s %2d/%-3d %-6.0f %-8s %-8d %-7d %-7d %-6.1f%n",
                        t, skill, wins, n, 100 * acc / n, hits + "/" + swings,
                        guarded, taken, crits, (double) totalTicks / n);
            }
        }

        // Ablation: the same fights with no shield at all. This is the attribution check.
        System.out.println();
        System.out.println("ablation - same scripts, shield use disabled");
        System.out.printf("%-8s %-7s %-6s %-7s %-7s%n", "opp", "skill", "wins", "taken", "ticks");
        for (Duel.Skill skill : Duel.Skill.values()) {
            for (Duel.Archetype t : Duel.Archetype.values()) {
                int wins = 0, taken = 0, totalTicks = 0;
                for (int i = 0; i < n; i++) {
                    var r = Duel.runWithoutShield(t, skill, 1000 + i, ticks);
                    if (r.aiWon()) wins++;
                    taken += r.botHits();
                    totalTicks += r.ticks();
                }
                System.out.printf("%-8s %-7s %2d/%-3d %-7d %-7.1f%n",
                        t, skill, wins, n, taken, (double) totalTicks / n);
            }
        }

        // The tanky row: same scripts, twice the health. This is the honesty check - a build that
        // only wins short fights fails here, and no amount of tuning removes that fact.
        System.out.println();
        System.out.println("opponent with 40 HP (no vanilla equivalent; a stress test only)");
        System.out.printf("%-8s %-7s %-6s %-8s %-8s %-7s %-6s%n",
                "opp", "skill", "wins", "acc", "hits", "taken", "ticks");
        for (Duel.Skill skill : Duel.Skill.values()) {
            for (Duel.Archetype t : Duel.Archetype.values()) {
                int wins = 0;
                double acc = 0;
                int hits = 0, swings = 0, taken = 0, totalTicks = 0;
                for (int i = 0; i < n; i++) {
                    var r = Duel.runTanky(t, skill, 1000 + i, ticks);
                    if (r.aiWon()) wins++;
                    acc += r.accuracy();
                    hits += r.aiHits();
                    swings += r.aiSwings();
                    taken += r.botHits();
                    totalTicks += r.ticks();
                }
                System.out.printf("%-8s %-7s %2d/%-3d %-6.0f %-8s %-7d %-6.1f%n",
                        t, skill, wins, n, 100 * acc / n, hits + "/" + swings, taken,
                        (double) totalTicks / n);
            }
        }
    }
}
