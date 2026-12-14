package net.minecraft.world.phys;
public class HitResult {
    public enum Type { MISS, BLOCK, ENTITY }
    public Type getType() { return Type.MISS; }
    public Vec3 getLocation() { return new Vec3(0, 0, 0); }
}
