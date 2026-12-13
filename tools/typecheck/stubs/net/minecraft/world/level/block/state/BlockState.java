package net.minecraft.world.level.block.state;
public class BlockState {
    public boolean canBeReplaced() { return true; }
    public net.minecraft.world.level.block.Block getBlock() { return null; }
    public boolean isAir() { return false; }
    public float getDestroySpeed(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) { return 1f; }
    public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) { return null; }
}
