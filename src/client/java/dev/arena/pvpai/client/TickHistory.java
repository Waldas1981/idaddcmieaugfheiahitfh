package dev.arena.pvpai.client;

import dev.arena.pvpai.ai.Decision;
import dev.arena.pvpai.ai.Goal;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A short rolling history of decisions, used by the HUD (so the UI can show what just happened
 * without re-running the planner) and by the stuck detector.
 */
public final class TickHistory {

    public record Snap(long tick, Goal goal, String reason, double health, String target,
                       int blocksUsed, double confidence) { }

    private final Deque<Snap> history = new ArrayDeque<>();
    private final int capacity;

    public TickHistory(int capacity) { this.capacity = capacity; }

    public void push(long tick, Decision d, double health, int blocksUsed) {
        history.addLast(new Snap(tick, d.goal, d.headline(), health,
                d.target == null ? "-" : d.target.name, blocksUsed, d.confidence));
        while (history.size() > capacity) history.removeFirst();
    }

    public Snap latest() { return history.peekLast(); }
    public Deque<Snap> all() { return new ArrayDeque<>(history); }
    public int size() { return history.size(); }
    public void clear() { history.clear(); }

    /** Fraction of the last N ticks spent in a given goal - shown as "time attacking" style stats. */
    public double fractionOf(Goal goal, int window) {
        int total = 0, count = 0;
        var it = history.descendingIterator();
        while (it.hasNext() && total < window) {
            Snap s = it.next();
            total++;
            if (s.goal() == goal) count++;
        }
        return total == 0 ? 0 : (double) count / total;
    }
}
