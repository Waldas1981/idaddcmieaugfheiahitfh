package net.minecraft.core;
public class BlockPos {
    public static final BlockPos ZERO = new BlockPos(0, 0, 0);
    public BlockPos(int x, int y, int z) {}
    public static BlockPos containing(double x, double y, double z) { return ZERO; }
    public BlockPos relative(Direction d) { return this; }
    public int getX() { return 0; }
    public int getY() { return 0; }
    public int getZ() { return 0; }
}
