package pl.fortnitemc.locker;

import org.bukkit.Material;
import pl.fortnitemc.item.Rarity;

public record Cosmetic(LockerCategory category, String id, String name, String skinName, String iaId,
                       Material fallback, Rarity rarity) {
}
