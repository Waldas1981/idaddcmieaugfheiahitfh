package dev.arena.pvpai.client;

import dev.arena.pvpai.core.BlockProbe;
import dev.arena.pvpai.core.BlockProbe.BlockInfo;
import dev.arena.pvpai.math.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only terrain view backed by the client world. Cheap: no chunk loads, no world scans. */
public final class TerrainProbe implements BlockProbe {

    @Override
    public BlockInfo at(Vec3 pos) {
        BlockPos bp = BlockPos.containing(pos.x(), pos.y(), pos.z());
        BlockState state = Compat.blockAt(bp);
        if (state == null) return EMPTY;
        return evaluate(state);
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
        return Compat.hasLineOfSight(
                new net.minecraft.world.phys.Vec3(from.x(), from.y(), from.z()),
                new net.minecraft.world.phys.Vec3(to.x(), to.y(), to.z()));
    }
}
