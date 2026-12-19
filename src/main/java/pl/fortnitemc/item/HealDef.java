package pl.fortnitemc.item;

import org.bukkit.Material;

public record HealDef(String key, String iaId, Material fallback, String name, Rarity rarity,
                      double heal, double healCap, double shield, double shieldCap, int useTicks, int weight) {
}
