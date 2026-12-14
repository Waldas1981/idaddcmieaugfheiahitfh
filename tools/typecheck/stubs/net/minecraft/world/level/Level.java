package net.minecraft.world.level;
public class Level {
    public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) { return null; }
    public net.minecraft.world.phys.BlockHitResult clip(net.minecraft.world.level.ClipContext ctx) { return null; }
    public net.minecraft.world.entity.Entity getEntity(int id) { return null; }
    public net.minecraft.resources.ResourceKey<Level> dimension() { return null; }
    public long getGameTime() { return 0; }
    public java.util.List<net.minecraft.world.entity.Entity> getEntities(net.minecraft.world.entity.Entity except,
            net.minecraft.world.phys.AABB box) { return java.util.List.of(); }
}
