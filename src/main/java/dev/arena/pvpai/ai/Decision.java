package dev.arena.pvpai.ai;

import dev.arena.pvpai.core.EntityState;

import java.util.ArrayList;
import java.util.List;

/** Output of one decision cycle: the chosen goal, the intent and the reasoning trail. */
public final class Decision {
    public Goal goal = Goal.IDLE;
    public Intent intent = new Intent();
    public EntityState target;
    public double confidence = 0.5;

    /** Human readable reasoning steps, mirrored into the activity log. */
    public final List<String> reasoning = new ArrayList<>();
    /** Non fatal problems the user should see in the UI. */
    public final List<String> warnings = new ArrayList<>();

    public Decision idea(String text) {
        reasoning.add(text);
        return this;
    }

    public Decision warn(String text) {
        warnings.add(text);
        return this;
    }

    public String headline() {
        return reasoning.isEmpty() ? goal.name().toLowerCase() : reasoning.get(reasoning.size() - 1);
    }
}
