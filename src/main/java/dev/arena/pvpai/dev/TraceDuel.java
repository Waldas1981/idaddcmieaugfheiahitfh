package dev.arena.pvpai.dev;

/**
 * Prints one duel tick by tick. A debugging aid, not a test.
 *
 * <pre>TraceDuel RUSHER 1000 120 HARD</pre>
 *
 * <p>Arguments: archetype (required), seed, tick limit, gear tier. Every line shows the distance,
 * the chosen goal, both health pools, what was actually requested (attack / block / jump / airtime)
 * and the engine's own headline. This is how the shield-weave and the crit timing were found: the
 * decision looked correct in the source and wrong in the trace.
 */
public final class TraceDuel {
    private TraceDuel() {}

    public static void main(String[] args) {
        if (args.length == 0) {
            System.out.println("usage: TraceDuel <"
                    + java.util.Arrays.toString(Duel.Archetype.values())
                    + "> [seed] [ticks] [" + java.util.Arrays.toString(Duel.Skill.values()) + "]");
            return;
        }
        Duel.Archetype archetype = Duel.Archetype.valueOf(args[0].toUpperCase());
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 1000;
        int ticks = args.length > 2 ? Integer.parseInt(args[2]) : 200;
        Duel.Skill skill = args.length > 3 ? Duel.Skill.valueOf(args[3].toUpperCase()) : Duel.Skill.NORMAL;
        Duel.trace(archetype, seed, ticks, skill);
    }
}
