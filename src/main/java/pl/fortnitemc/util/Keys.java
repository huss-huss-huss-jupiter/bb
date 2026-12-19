package pl.fortnitemc.util;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {
    public static NamespacedKey ITEM;
    public static NamespacedKey MAG;
    public static NamespacedKey COSMETIC;
    public static NamespacedKey REBOOT_OWNER;
    public static NamespacedKey ISLAND_ITEM;
    public static NamespacedKey ISLAND_SETTINGS;
    public static NamespacedKey PROJECTILE;

    private Keys() {
    }

    public static void init(Plugin p) {
        ITEM = new NamespacedKey(p, "item");
        MAG = new NamespacedKey(p, "mag");
        COSMETIC = new NamespacedKey(p, "cosmetic");
        REBOOT_OWNER = new NamespacedKey(p, "reboot_owner");
        ISLAND_ITEM = new NamespacedKey(p, "island_item");
        ISLAND_SETTINGS = new NamespacedKey(p, "island_settings");
        PROJECTILE = new NamespacedKey(p, "projectile");
    }
}
