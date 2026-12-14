package dev.arena.pvpai.math;

/** Immutable 3D vector. Plain Java: no Minecraft dependency, unit-testable. */
public record Vec3(double x, double y, double z) {
    public static final Vec3 ZERO = new Vec3(0, 0, 0);

    public Vec3 add(Vec3 o) { return new Vec3(x + o.x, y + o.y, z + o.z); }
    public Vec3 add(double dx, double dy, double dz) { return new Vec3(x + dx, y + dy, z + dz); }
    public Vec3 sub(Vec3 o) { return new Vec3(x - o.x, y - o.y, z - o.z); }
    public Vec3 scale(double s) { return new Vec3(x * s, y * s, z * s); }

    public double dot(Vec3 o) { return x * o.x + y * o.y + z * o.z; }

    public double length() { return Math.sqrt(x * x + y * y + z * z); }
    public double lengthSqr() { return x * x + y * y + z * z; }

    /** Distance from this point to {@code o}. */
    public double distance(Vec3 o) { return sub(o).length(); }

    /** Horizontal (XZ) distance. Combat reach is measured horizontally. */
    public double horizontalDistance(Vec3 o) {
        double dx = x - o.x, dz = z - o.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public Vec3 withY(double ny) { return new Vec3(x, ny, z); }

    /**
     * Horizontal vector 90 degrees to the left of this one (right-hand turn in Minecraft's
     * coordinate system), keeping the Y component at zero.
     */
    public Vec3 perpendicularXZ() { return new Vec3(-z, 0, x); }

    public Vec3 lerp(Vec3 target, double t) {
        double c = Math.max(0, Math.min(1, t));
        return new Vec3(x + (target.x - x) * c, y + (target.y - y) * c, z + (target.z - z) * c);
    }

    /** Unit vector, or zero if this vector has no length. */
    public Vec3 normalized() {
        double l = length();
        return l < 1e-9 ? ZERO : scale(1.0 / l);
    }

    /** Horizontal unit vector, or zero if no horizontal extent. */
    public Vec3 horizontalNormalized() {
        double dx = x, dz = z;
        double l = Math.sqrt(dx * dx + dz * dz);
        return l < 1e-9 ? ZERO : new Vec3(dx / l, 0, dz / l);
    }

    /** Horizontal vector rotated by {@code degrees} around the Y axis (positive = clockwise when seen from above with +Z south). */
    public Vec3 rotateY(double degrees) {
        double r = Math.toRadians(degrees);
        double c = Math.cos(r), s = Math.sin(r);
        return new Vec3(x * c + z * s, y, -x * s + z * c);
    }

    /** Yaw (degrees, Minecraft convention: 0 = +Z south, -90 = +X east). */
    public double yawDegrees() { return Math.toDegrees(Math.atan2(-x, z)); }

    /** Pitch (degrees, negative = looking up). */
    public double pitchDegrees() {
        double h = Math.sqrt(x * x + z * z);
        return -Math.toDegrees(Math.atan2(y, h));
    }

    public static Vec3 fromYawPitch(double yawDeg, double pitchDeg) {
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitch);
        return new Vec3(-Math.sin(yaw) * cosPitch, -Math.sin(pitch), Math.cos(yaw) * cosPitch);
    }

    @Override public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
}
