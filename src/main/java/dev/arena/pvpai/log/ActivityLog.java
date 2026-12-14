package dev.arena.pvpai.log;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * Bounded in-memory activity log shown in the UI. Nothing leaves the machine: the log is only
 * optionally mirrored to the game log file, and the user can clear it at any moment.
 */
public final class ActivityLog {

    public enum Level { INFO, ACTION, WARN, ERROR }

    public record Entry(long tick, Level level, String message) {
        public String formatted() {
            return "[" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] "
                    + (level == Level.INFO ? "" : level.name().toLowerCase() + ": ") + message;
        }
    }

    private final Deque<Entry> entries = new ArrayDeque<>();
    private int maxLines;
    private long tick;
    private Consumer<Entry> sink;
    private int suppressed;

    public ActivityLog(int maxLines) { this.maxLines = Math.max(20, maxLines); }

    public void setMaxLines(int n) { this.maxLines = Math.max(20, n); }
    public void setTick(long t) { this.tick = t; }
    public void setSink(Consumer<Entry> s) { this.sink = s; }

    public void info(String msg) { add(Level.INFO, msg); }
    public void action(String msg) { add(Level.ACTION, msg); }
    public void warn(String msg) { add(Level.WARN, msg); }
    public void error(String msg) { add(Level.ERROR, msg); }

    public void add(Level lvl, String msg) {
        Entry e = new Entry(tick, lvl, msg);
        entries.addLast(e);
        while (entries.size() > maxLines) entries.removeFirst();
        if (sink != null) { try { sink.accept(e); } catch (Exception ignored) { } }
    }

    /** Deduplicated logging: repeated identical actions get collapsed instead of flooding. */
    private String lastMessage;
    private int repeats;

    public void throttled(String msg) {
        if (msg.equals(lastMessage)) {
            repeats++;
            if (repeats != 5 && repeats % 20 != 0) { suppressed++; return; }
            add(Level.ACTION, msg + " (x" + repeats + ")");
        } else {
            lastMessage = msg;
            repeats = 1;
            suppressed = 0;
            add(Level.ACTION, msg);
        }
    }

    public List<Entry> recent(int n) {
        List<Entry> out = new ArrayList<>();
        int i = 0;
        for (Entry e : entries) {
            if (i++ >= entries.size() - n) out.add(e);
        }
        return out;
    }

    public List<Entry> all() { return new ArrayList<>(entries); }
    public void clear() { entries.clear(); }
    public int size() { return entries.size(); }
    public int suppressed() { return suppressed; }
}
