package pl.fortnitemc.item;

import org.bukkit.Material;

public record AmmoDef(String key, String iaId, Material fallback, String name, int pickupAmount) {
}
