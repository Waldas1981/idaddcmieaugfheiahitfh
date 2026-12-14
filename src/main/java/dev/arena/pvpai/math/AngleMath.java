package dev.arena.pvpai.math;

/** Angle helpers with Minecraft's yaw/pitch conventions. */
public final class AngleMath {
    private AngleMath() {}

    /** Wraps an angle to [-180, 180). */
    public static double wrapDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    /** Shortest signed difference from {@code from} to {@code to}, in degrees. */
    public static double delta(double from, double to) {
        return wrapDegrees(to - from);
    }

    /** Moves {@code from} towards {@code to} by at most {@code maxStep} degrees. */
    public static double step(double from, double to, double maxStep) {
        double d = delta(from, to);
        if (Math.abs(d) <= maxStep) return wrapDegrees(to);
        return wrapDegrees(from + Math.signum(d) * maxStep);
    }

    public static double clampPitch(double pitch) {
        return Math.max(-90.0, Math.min(90.0, pitch));
    }

    /** Converts a maximum turning speed (deg per second) into a per-tick step. */
    public static double perTick(double degPerSecond, double ticksPerSecond) {
        return degPerSecond / Math.max(1.0, ticksPerSecond);
    }
}
