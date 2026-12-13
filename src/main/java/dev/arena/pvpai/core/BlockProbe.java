package dev.arena.pvpai.core;

import dev.arena.pvpai.math.Vec3;

/**
 * Minimal read-only terrain interface. Implemented client side against a real
 * {@code ClientLevel}; kept here so the AI core can be compiled and unit tested
 * without Minecraft on the classpath.
 */
public interface BlockProbe {
    BlockInfo EMPTY = new BlockInfo(false, false, false, 0, false);

    /** Block at the given position. */
    BlockInfo at(Vec3 pos);

    /**
     * True when the straight line between two points is not obstructed by a solid,
     * full-cube block. Small non-solid decorations must not count as cover.
     */
    boolean clearLine(Vec3 from, Vec3 to);

    record BlockInfo(boolean solid, boolean liquid, boolean passable, float hardness, boolean hazard) {
        public boolean blocksMovement() { return solid && !passable; }
        public boolean isHazard() { return hazard || liquid; }
    }
}
