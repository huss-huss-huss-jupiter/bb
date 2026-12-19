package pl.fortnitemc.item;

import org.bukkit.Material;

public record WeaponDef(String key, String iaId, Material fallback, String name, Rarity rarity,
                        boolean projectile, double damage, double headshotMultiplier, double range,
                        int fireDelay, int pellets, double spread, int magazine, int reloadTicks,
                        String ammo, String sound, double projectileSpeed, double splashRadius, int weight) {
}
