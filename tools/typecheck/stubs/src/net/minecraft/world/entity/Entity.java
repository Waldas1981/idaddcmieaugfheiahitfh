package net.minecraft.world.entity;
public class Entity {
    public double getX() { return 0; }
    public double getY() { return 0; }
    public double getZ() { return 0; }
    public net.minecraft.world.phys.Vec3 position() { return new net.minecraft.world.phys.Vec3(0, 0, 0); }
    public net.minecraft.world.phys.Vec3 getEyePosition() { return new net.minecraft.world.phys.Vec3(0, 0, 0); }
    public net.minecraft.world.phys.Vec3 getDeltaMovement() { return new net.minecraft.world.phys.Vec3(0, 0, 0); }
    public float getYRot() { return 0; }
    public float getXRot() { return 0; }
    public void setYRot(float v) {}
    public void setXRot(float v) {}
    public float yRotO, xRotO;
    public double distanceTo(net.minecraft.world.entity.Entity e) { return 0; }
    public int getId() { return 0; }
    public boolean isAlive() { return true; }
    public net.minecraft.world.phys.AABB getBoundingBox() { return new net.minecraft.world.phys.AABB(0,0,0,0,0,0); }
    public net.minecraft.world.level.Level level() { return null; }
    public net.minecraft.network.chat.Component getName() { return null; }
    public net.minecraft.network.chat.Component getDisplayName() { return null; }
    public boolean hasLineOfSight(net.minecraft.world.entity.Entity other) { return true; }
    public boolean isSpectator() { return false; }
    public boolean isRemoved() { return false; }
    public boolean isSprinting() { return false; }
    public void setSprinting(boolean b) {}
    public void swing(net.minecraft.world.InteractionHand hand, SwingAnimation animation, boolean fromServer) {}
    public boolean onGround() { return true; }
    public boolean isInWater() { return false; }
    public boolean isInLava() { return false; }
    public boolean isOnFire() { return false; }
    public boolean isShiftKeyDown() { return false; }
    public int hurtTime;
    public double fallDistance;
    public net.minecraft.core.BlockPos blockPosition() { return new net.minecraft.core.BlockPos(0, 0, 0); }
    public java.util.Collection<net.minecraft.world.effect.MobEffectInstance> getActiveEffects() { return java.util.List.of(); }
    public net.minecraft.world.entity.EntityType<?> getType() { return null; }

}
