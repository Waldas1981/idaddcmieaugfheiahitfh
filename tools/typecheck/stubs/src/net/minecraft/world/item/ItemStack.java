package net.minecraft.world.item;
public class ItemStack {
    public boolean isEmpty() { return true; }
    public net.minecraft.world.item.Item getItem() { return null; }
    public int getCount() { return 0; }
    public boolean isDamageableItem() { return false; }
    public int getMaxDamage() { return 0; }
    public int getDamageValue() { return 0; }
    public boolean is(net.minecraft.world.item.Item item) { return false; }
    public net.minecraft.core.component.DataComponentMap getComponents() { return null; }
}
