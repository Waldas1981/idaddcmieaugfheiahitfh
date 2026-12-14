package dev.arena.pvpai.client;

import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.core.BlockProbe.BlockInfo;
import dev.arena.pvpai.math.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * Read-only terrain view backed by the client world.
 *
 * <p>Two things here exist because of a real freeze:
 *
 * <ul>
 *   <li><b>Unloaded chunks.</b> {@code level.getBlockState()} on an unloaded chunk <em>blocks the
 *       client thread</em> until the chunk arrives. The path finder probes up to 900 nodes per
 *       search and calls into this probe for every neighbour, so a single search near the edge of
 *       render distance could stall for many seconds. {@link #at} now returns the empty result for
 *       any unloaded chunk without touching the world at all.</li>
 *   <li><b>Repeated lookups.</b> A* re-probes the same blocks constantly. The per-position cache is
 *       cleared once per tick from the client tick handler, which bounds it and keeps the search
 *       cheap.</li>
 * </ul>
 */
public final class TerrainProbe implements BlockProbe {

    private final Map<Long, BlockInfo> cache = new HashMap<>();
    private static final int MAX_CACHE = 4096;

    /** Called once per client tick so stale block data never lingers and the map stays bounded. */
    @Override
    public void invalidate() {
        cache.clear();
    }

    @Override
    public boolean loaded(Vec3 pos) {
        Level level = Compat.mc().level;
        if (level == null) return false;
        return Compat.isChunkLoaded(level, BlockPos.containing(pos.x(), pos.y(), pos.z()));
    }

    @Override
    public BlockInfo at(Vec3 pos) {
        Level level = Compat.mc().level;
        if (level == null) return EMPTY;
        int x = (int) Math.floor(pos.x());
        int y = (int) Math.floor(pos.y());
        int z = (int) Math.floor(pos.z());
        BlockPos bp = new BlockPos(x, y, z);
        // The guard that stops the freeze: checking this is a map lookup, reading the block is not.
        if (!Compat.isChunkLoaded(level, bp)) return EMPTY;

        long key = pack(x, y, z);
        BlockInfo cached = cache.get(key);
        if (cached != null) return cached;

        BlockState state = level.getBlockState(bp);
        BlockInfo info = state == null ? EMPTY : evaluate(state);
        if (cache.size() >= MAX_CACHE) cache.clear();
        cache.put(key, info);
        return info;
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private BlockInfo evaluate(BlockState state) {
        boolean solid = BlockClassifier.blocksMovement(state);
        boolean liquid = BlockClassifier.isLiquid(state);
        boolean passable = !solid;
        float hardness = BlockClassifier.hardness(state);
        boolean hazard = BlockClassifier.isHazard(state);
        return new BlockInfo(solid, liquid, passable, hardness, hazard);
    }

    @Override
    public boolean clearLine(Vec3 from, Vec3 to) {
        // A line of sight crossing unloaded terrain cannot be answered; saying "clear" is the same
        // safe direction the old code took when it returned false, but without the stall.
        if (!loaded(from) || !loaded(to)) return false;
        return Compat.hasLineOfSight(
                new net.minecraft.world.phys.Vec3(from.x(), from.y(), from.z()),
                new net.minecraft.world.phys.Vec3(to.x(), to.y(), to.z()));
    }
}
