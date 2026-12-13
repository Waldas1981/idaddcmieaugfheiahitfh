package net.minecraft.world.phys;
public class AABB {
    public AABB(double x1, double y1, double z1, double x2, double y2, double z2) {}
    public AABB inflate(double d) { return this; }
    public AABB expandTowards(double x, double y, double z) { return this; }
    public boolean intersects(AABB other) { return false; }
}
