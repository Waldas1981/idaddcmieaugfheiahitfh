package dev.arena.pvpai.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A flattened view of the player's own inventory, as the client is allowed to read it. */
public final class InventorySnapshot {

    public record Slot(int index, String itemId, int count, int durabilityLeft, int durabilityMax,
                       boolean isWeapon, boolean isBlock, boolean isFood, boolean isHeal,
                       boolean isProjectile, boolean isShield, boolean isArmour) {
        public double durabilityPct() {
            return durabilityMax <= 0 ? 1.0 : (double) durabilityLeft / durabilityMax;
        }
        public boolean empty() { return itemId == null || itemId.isEmpty() || count <= 0; }
        /** Last path segment of the item id, e.g. "diamond_sword" from "minecraft:diamond_sword". */
        public String shortName() {
            if (itemId == null) return "";
            int i = itemId.indexOf(':');
            return i < 0 ? itemId : itemId.substring(i + 1);
        }
    }

    public static final InventorySnapshot EMPTY = new InventorySnapshot(new ArrayList<>(), 0, "");

    public final List<Slot> slots;
    public final int selectedHotbarSlot;
    public final String offhand;

    public InventorySnapshot(List<Slot> slots, int selectedHotbarSlot, String offhand) {
        this.slots = slots;
        this.selectedHotbarSlot = selectedHotbarSlot;
        this.offhand = offhand == null ? "" : offhand;
    }

    public boolean has(String keyword) {
        for (Slot s : slots) {
            if (!s.empty() && s.itemId.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    public Slot first(String keyword) {
        for (Slot s : slots) {
            if (!s.empty() && (s.itemId.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))
                    || s.shortName().equalsIgnoreCase(keyword))) return s;
        }
        return null;
    }

    public Slot held() {
        for (Slot s : slots) if (s.index == selectedHotbarSlot) return s;
        return null;
    }

    public int count(String keyword) {
        int total = 0;
        for (Slot s : slots) if (!s.empty() && s.itemId.contains(keyword)) total += s.count;
        return total;
    }

    public boolean hasShield() {
        return offhand.contains("shield") || first("shield") != null;
    }

    public int totalBlocks() {
        int n = 0;
        for (Slot s : slots) if (!s.empty() && s.isBlock()) n += s.count;
        return n;
    }

    public boolean hasHealing() {
        for (Slot s : slots) if (!s.empty() && s.isHeal()) return true;
        return false;
    }
}
