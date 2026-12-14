package net.minecraft.core;
public enum Direction {
    DOWN, UP, NORTH, SOUTH, WEST, EAST;
    public int getStepX() { return 0; }
    public int getStepY() { return 0; }
    public int getStepZ() { return 0; }
    public Direction getOpposite() { return this; }
}
