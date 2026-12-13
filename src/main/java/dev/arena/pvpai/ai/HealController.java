package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.InventorySnapshot;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;

/**
 * Healing and consumable logic. Distinguishes food, golden apples, enchanted gapples and potions,
 * because they have very different timing windows and costs.
 */
public final class HealController {

    public record HealDecision(boolean heal, String itemKeyword, String why, double urgency) {}

    private int interruptedAttempts;
    private int lastUseTick;

    public HealDecision evaluate(WorldSnapshot w, PvpConfig cfg, EntityState target) {
        SelfState self = w.self;
        PvpConfig.Healing h = cfg.healing;
        if (!h.enabled) return new HealDecision(false, "", "healing disabled", 0);

        double threatDistance = target == null ? 99 : target.distance;
        boolean safe = threatDistance >= h.safeHealDistance || (target != null && !target.lineOfSight);
        boolean emergency = self.health <= h.emergencyHealth;

        if (self.health > h.healAtHealth && !needsFood(self, cfg)) {
            return new HealDecision(false, "", "health acceptable", 0);
        }
        if (self.usingItem) {
            return new HealDecision(false, "", "already using an item", 0);
        }

        InventorySnapshot inv = w.inventory;
        String item = pickHeal(inv, self, cfg);
        if (item == null) return new HealDecision(false, "", "no healing available", 0);

        if (emergency) {
            // Even under pressure, a gapple in hand beats dying while running.
            return new HealDecision(true, item, "emergency heal", 1.0);
        }
        // Blocking while eating is exactly the technique a player uses to heal under pressure.
        if (!safe && !self.blocking) {
            return new HealDecision(false, "", "too close to heal safely", 0.6);
        }
        if (h.requireCoverForLongHeal && item.contains("potion") && target != null && target.lineOfSight) {
            return new HealDecision(false, "", "need cover before drinking", 0.4);
        }
        return new HealDecision(true, item, "healing at " + Math.round(self.health) + " hp", 0.5);
    }

    private String pickHeal(InventorySnapshot inv, SelfState self, PvpConfig cfg) {
        PvpConfig.Healing h = cfg.healing;
        for (String pref : h.healPriority) {
            switch (pref) {
                case "golden_apple" -> {
                    if (inv.has("golden_apple") && !inv.has("enchanted_golden_apple") && self.health <= h.gappleHealthCeiling)
                        return "golden_apple";
                }
                case "enchanted_golden_apple" -> {
                    if (inv.has("enchanted_golden_apple")) return "enchanted_golden_apple";
                }
                case "potion" -> {
                    if (inv.has("potion") && (self.health < 12 || self.hasEffect("regeneration"))) return "potion";
                }
                case "food" -> {
                    if (self.food < h.foodHungerThreshold && inv.has("bread") || inv.has("cooked") || inv.has("steak")) {
                        if (self.food < h.foodHungerThreshold) return "food";
                    }
                }
                default -> {
                    if (inv.has(pref)) return pref;
                }
            }
        }
        // Fall back to any item flagged as healing by the inventory scanner.
        for (InventorySnapshot.Slot s : inv.slots) {
            if (!s.empty() && s.isHeal()) return s.shortName();
        }
        return null;
    }

    private boolean needsFood(SelfState self, PvpConfig cfg) {
        return self.food < cfg.healing.foodHungerThreshold && self.health < 20;
    }

    public void onAttemptInterrupted() { interruptedAttempts++; }

    public int interruptedAttempts() { return interruptedAttempts; }
}
