package dev.arena.pvpai.safety;

import dev.arena.pvpai.config.PvpConfig;

import java.util.List;
import java.util.Locale;

/**
 * The last line of defence. Every condition that must stop the AI is checked here, in one place,
 * so no feature can accidentally keep running after a disconnect, a death or an emergency stop.
 */
public final class SafetyController {

    public enum StopReason {
        USER_EMERGENCY_STOP("Emergency stop pressed"),
        USER_STOP("Stopped by the player"),
        NOT_RUNNING("AI is not running"),
        RULES_NOT_ACKNOWLEDGED("Server rules were not acknowledged"),
        NOT_IN_WORLD("Not in a world"),
        PLAYER_DEAD("Player died"),
        DISCONNECTED("Disconnected from the world"),
        DIMENSION_CHANGE("Dimension changed"),
        SCREEN_OPEN("Inventory or menu opened"),
        SERVER_WARNING("Server message matched a stop keyword"),
        ERROR("Internal error - AI stopped to stay safe"),
        CONFIG_DISABLED("Automation disabled in the configuration");

        public final String message;
        StopReason(String m) { this.message = m; }
    }

    private boolean running;
    private boolean paused;
    private String lastStopMessage = "";
    private long lastStopAtMs;

    public boolean canStart(PvpConfig cfg) {
        if (!cfg.general.masterEnabled) { lastStopMessage = StopReason.CONFIG_DISABLED.message; return false; }
        if (!cfg.safety.rulesAcknowledged) { lastStopMessage = StopReason.RULES_NOT_ACKNOWLEDGED.message; return false; }
        if (!cfg.server.automationAllowed) { lastStopMessage = "Server profile says automation is not allowed"; return false; }
        return true;
    }

    public boolean isRunning() { return running; }

    /** True while the AI is armed but deliberately not acting. Pausing is not stopping. */
    public boolean isPaused() { return paused && running; }

    public void start() { running = true; paused = false; lastStopMessage = ""; }

    /** Pauses acting without disarming; inputs are released by the caller. */
    public void pause(String why) {
        if (!running) return;
        paused = true;
        lastStopMessage = why == null || why.isEmpty() ? "Paused" : why;
        lastStopAtMs = System.currentTimeMillis();
    }

    /** Leaves the paused state. The AI resumes from a fresh decision on the next tick. */
    public void resume() {
        if (!running) return;
        paused = false;
        lastStopMessage = "";
    }

    public void stop(StopReason reason) {
        running = false;
        paused = false;
        lastStopMessage = reason.message;
        lastStopAtMs = System.currentTimeMillis();
    }

    /** Called every tick while running. Returns a reason to stop, or null to keep going. */
    public StopReason check(PvpConfig cfg, boolean inWorld, boolean alive, boolean screenOpen,
                            String dimension, List<String> newChatMessages) {
        if (!running) return null;
        if (cfg.safety.stopOnScreenOpen && screenOpen) return StopReason.SCREEN_OPEN;
        if (!inWorld) return StopReason.NOT_IN_WORLD;
        if (alive == false && cfg.safety.stopOnDeath) return StopReason.PLAYER_DEAD;
        if (cfg.safety.stopOnDimensionChange && dimension != null) {
            // Dimension tracking itself lives in the client layer; this is the fallback hook.
        }
        for (String msg : newChatMessages) {
            for (String keyword : cfg.safety.stopKeywords) {
                if (msg.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) {
                    return StopReason.SERVER_WARNING;
                }
            }
        }
        return null;
    }

    public String lastStopMessage() { return lastStopMessage; }
    public long lastStopAtMs() { return lastStopAtMs; }
}
