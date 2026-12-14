package net.minecraft.client.multiplayer;
public class MultiPlayerGameMode {
    public boolean attack(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity target) { return true; }
    public net.minecraft.world.InteractionResult useItemOn(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) { return null; }
    public net.minecraft.world.InteractionResult useItem(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) { return null; }
}
