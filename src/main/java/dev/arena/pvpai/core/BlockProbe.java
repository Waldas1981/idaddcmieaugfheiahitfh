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
     * True when the client has this chunk loaded.
     *
     * <p>Critical on the client: {@code level.getBlockState()} on an unloaded chunk BLOCKS the
     * client thread while it asks the server / disk for it. Calling it in a per-tick loop over
     * hundreds of A* nodes is what froze the game. Probes that cannot answer cheaply return false
     * and callers treat the block as unknown.
     */
    default boolean loaded(Vec3 pos) { return true; }

    /** Drops any per-tick cache; called once per client tick. No-op for stateless probes. */
    default void invalidate() { }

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
