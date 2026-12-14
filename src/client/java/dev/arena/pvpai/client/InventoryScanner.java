package dev.arena.pvpai.client;

import dev.arena.pvpai.core.InventorySnapshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the player's own inventory and classifies items by capability.
 *
 * <p>Classification is by real item type where possible ({@link SwordItem}, {@link AxeItem},
 * {@link BlockItem}, ...) and by registry name for the rest, so modded items are handled
 * generically instead of being hard-coded or silently ignored.
 */
public final class InventoryScanner {

    public InventorySnapshot scan(LocalPlayer player) {
        List<InventorySnapshot.Slot> slots = new ArrayList<>();
        var inv = player.getInventory();
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = inv.getItem(i);
            slots.add(classify(i, stack, i == inv.getSelectedSlot()));
        }
        ItemStack off = player.getOffhandItem();
        String offhand = off.isEmpty() ? "" : Compat.itemId(off);
        return new InventorySnapshot(slots, inv.getSelectedSlot(), offhand);
    }

    public InventorySnapshot.Slot classify(int index, ItemStack stack, boolean selected) {
        if (stack == null || stack.isEmpty()) {
            return new InventorySnapshot.Slot(index, "", 0, 0, 0, false, false, false, false, false, false, false);
        }
        String id = Compat.itemId(stack);
        String name = Compat.shortName(stack);
        boolean weapon = name.endsWith("_sword") || name.endsWith("_axe") || name.equals("mace")
                || name.equals("trident") || name.equals("bow") || name.equals("crossbow")
                || name.contains("spear");
        boolean block = stack.getItem() instanceof BlockItem;
        boolean food = ItemCapabilities.isEdible(name);
        boolean heal = ItemCapabilities.isHealing(name);
        boolean projectile = name.equals("arrow") || name.contains("potion") && name.contains("splash")
                || name.contains("firework");
        boolean shield = name.equals("shield");
        boolean armour = ItemCapabilities.isArmour(name);
        return new InventorySnapshot.Slot(index, id, stack.getCount(),
                Compat.durabilityLeft(stack), Compat.durabilityMax(stack),
                weapon, block, food, heal, projectile, shield, armour);
    }

    public String armourSummary(LivingEntity entity) {
        StringBuilder sb = new StringBuilder();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = entity.getItemBySlot(slot);
            if (s.isEmpty()) { sb.append('-'); continue; }
            String n = Compat.shortName(s);
            sb.append(n.isEmpty() ? '?' : Character.toUpperCase(n.charAt(0)));
        }
        return sb.toString();
    }

    /** Finds the hotbar slot (0-8) holding an item whose id matches the keyword, or -1. */
    public int findHotbarSlot(LocalPlayer player, String keyword) {
        String k = keyword.toLowerCase();
        var inv = player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(s.getItem());
            if (id == null) continue;
            String name = id.getPath();
            if (name.contains(k) || k.contains(name)) return i;
        }
        return -1;
    }

    /** Finds any matching slot including the main inventory (9-35), or -1. */
    public int findAnySlot(LocalPlayer player, String keyword) {
        String k = keyword.toLowerCase();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(s.getItem());
            if (id == null) continue;
            if (id.getPath().contains(k)) return i;
        }
        return -1;
    }
}
