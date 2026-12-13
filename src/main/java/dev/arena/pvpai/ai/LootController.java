package dev.arena.pvpai.ai;

import dev.arena.pvpai.config.PvpConfig;
import dev.arena.pvpai.core.EntityKind;
import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Ground item triage: what is worth walking to, and when to abandon it. */
public final class LootController {

    public record LootTarget(EntityState item, double score, String why) {}

    private int itemsThisTrip;

    public List<LootTarget> rank(WorldSnapshot w, PvpConfig cfg) {
        List<LootTarget> out = new ArrayList<>();
        if (!cfg.looting.enabled) return out;
        SelfState self = w.self;
        if (self.health < cfg.looting.minHealthToLoot) return out;

        for (EntityState e : w.entities) {
            if (e.kind != EntityKind.ITEM) continue;
            if (e.distance > cfg.looting.maxPickupDistance) continue;
            double score = 10.0 - e.distance;
            String name = e.name.toLowerCase();
            for (String keyword : cfg.looting.interestedKeywords) {
                if (name.contains(keyword.toLowerCase())) { score += 6.0; break; }
            }
            // Gear first: a dropped weapon or armour piece is usually the reason to walk over at
            // all, and it beats food because it changes every later exchange.
            if (name.contains("totem")) score += 24;
            if (name.contains("netherite")) score += 22;
            else if (name.contains("diamond")) score += 18;
            else if (name.contains("iron") || name.contains("_helmet") || name.contains("_chestplate")
                    || name.contains("_leggings") || name.contains("_boots")) score += 12;
            if (name.contains("golden_apple") || name.contains("enchanted_golden_apple")) score += 10;
            out.add(new LootTarget(e, score, "pick up " + e.name));
        }
        out.sort(Comparator.comparingDouble(LootTarget::score).reversed());
        return out;
    }

    public boolean shouldInterrupt(WorldSnapshot w, PvpConfig cfg) {
        return w.self.health < cfg.looting.minHealthToLoot
                || w.self.ticksSinceDamage < 10 && cfg.looting.interruptOnDamage;
    }

    public void notePickup() { itemsThisTrip++; }
    public void resetTrip() { itemsThisTrip = 0; }
    public boolean tripFull(PvpConfig cfg) { return itemsThisTrip >= cfg.looting.maxItemsPerTrip; }
}
