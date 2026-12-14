package net.minecraft.world.entity;

import net.minecraft.world.entity.SwingAnimation;
public class LivingEntity extends Entity {
    public float getHealth() { return 20; }
    public float getMaxHealth() { return 20; }
    public float getAbsorptionAmount() { return 0; }
    public boolean isBlocking() { return false; }
    public boolean isUsingItem() { return false; }
    public net.minecraft.world.item.ItemStack getItemBySlot(EquipmentSlot slot) { return null; }
    public net.minecraft.world.item.ItemStack getMainHandItem() { return null; }
    public net.minecraft.world.item.ItemStack getOffhandItem() { return null; }
    public boolean hasEffect(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) { return false; }
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) { return new net.minecraft.world.entity.EntityDimensions(); }
}
