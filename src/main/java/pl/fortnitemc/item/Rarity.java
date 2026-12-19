package pl.fortnitemc.item;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;

import java.util.Locale;

public enum Rarity {
    COMMON("Common", "&7", NamedTextColor.GRAY, Color.fromRGB(0xBFBFBF)),
    UNCOMMON("Uncommon", "&a", NamedTextColor.GREEN, Color.fromRGB(0x3EDB3E)),
    RARE("Rare", "&9", NamedTextColor.BLUE, Color.fromRGB(0x3F6BFF)),
    EPIC("Epic", "&5", NamedTextColor.DARK_PURPLE, Color.fromRGB(0xB13EFF)),
    LEGENDARY("Legendary", "&6", NamedTextColor.GOLD, Color.fromRGB(0xFFB400));

    private final String display;
    private final String legacy;
    private final NamedTextColor textColor;
    private final Color particleColor;

    Rarity(String display, String legacy, NamedTextColor textColor, Color particleColor) {
        this.display = display;
        this.legacy = legacy;
        this.textColor = textColor;
        this.particleColor = particleColor;
    }

    public String display() {
        return display;
    }

    public String legacy() {
        return legacy;
    }

    public NamedTextColor textColor() {
        return textColor;
    }

    public Color particleColor() {
        return particleColor;
    }

    public static Rarity parse(String s, Rarity def) {
        if (s == null) return def;
        try {
            return valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return def;
        }
    }
}
