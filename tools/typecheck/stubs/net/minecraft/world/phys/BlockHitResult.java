package net.minecraft.world.phys;
public class BlockHitResult extends HitResult {
    public BlockHitResult(Vec3 pos, net.minecraft.core.Direction side, net.minecraft.core.BlockPos blockPos, boolean inside) {}
    public net.minecraft.core.Direction getDirection() { return net.minecraft.core.Direction.UP; }
    public net.minecraft.core.BlockPos getBlockPos() { return new net.minecraft.core.BlockPos(0, 0, 0); }
}
