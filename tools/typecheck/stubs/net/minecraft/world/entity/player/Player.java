package net.minecraft.world.entity.player;
public class Player extends net.minecraft.world.entity.LivingEntity {
    public net.minecraft.world.entity.player.Inventory getInventory() { return new net.minecraft.world.entity.player.Inventory(); }
    public net.minecraft.world.phys.Vec3 getLookAngle() { return new net.minecraft.world.phys.Vec3(0, 0, 1); }
    public net.minecraft.world.food.FoodData getFoodData() { return new net.minecraft.world.food.FoodData(); }

}
