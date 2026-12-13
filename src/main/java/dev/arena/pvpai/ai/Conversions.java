package dev.arena.pvpai.ai;

import dev.arena.pvpai.math.Vec3;

import java.util.Locale;

/**
 * Small conversions shared by the executor and the behaviour layer. Kept free of Minecraft types
 * so it can be unit tested.
 */
public final class Conversions {
    private Conversions() {}

    /** Relative movement vector in Minecraft's local space: x = strafe right, z = forward. */
    public record LocalMove(double right, double forward) {}

    /**
     * Converts a world-space movement direction into local forward/strafe input, given the yaw the
     * player will have this tick. This is how the executor presses W/A/S/D.
     */
    public static LocalMove toLocal(Vec3 worldDir, double yawDeg) {
        if (worldDir.lengthSqr() < 1e-9) return new LocalMove(0, 0);
        Vec3 forwardVec = new Vec3(-Math.sin(Math.toRadians(yawDeg)), 0, Math.cos(Math.toRadians(yawDeg)));
        Vec3 rightVec = new Vec3(Math.cos(Math.toRadians(yawDeg)), 0, Math.sin(Math.toRadians(yawDeg)));
        double f = worldDir.dot(forwardVec);
        double r = worldDir.dot(rightVec);
        return new LocalMove(clampUnit(r), clampUnit(f));
    }

    private static double clampUnit(double v) {
        if (v > 0.35) return 1;
        if (v < -0.35) return -1;
        return 0;
    }

    /** True when the item id looks like the given weapon class. */
    public static boolean isWeaponClass(String itemId, String weapon) {
        if (itemId == null) return false;
        String id = itemId.toLowerCase(Locale.ROOT);
        return switch (weapon) {
            case "sword" -> id.endsWith("_sword") || id.equals("sword");
            case "axe" -> id.endsWith("_axe") || id.equals("axe");
            case "mace" -> id.equals("mace");
            case "trident" -> id.equals("trident");
            case "spear" -> id.contains("spear");
            case "bow" -> id.equals("bow");
            case "crossbow" -> id.equals("crossbow");
            default -> id.contains(weapon.toLowerCase(Locale.ROOT));
        };
    }
}
