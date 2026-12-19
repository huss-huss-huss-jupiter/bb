package pl.fortnitemc.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import pl.fortnitemc.item.Rarity;

import java.util.Locale;

/** Kolorowa poswiata przedmiotow na ziemi zaleznie od rzadkosci. */
public final class RarityGlow {
    private RarityGlow() {
    }

    private static String name(Rarity r) {
        return "fnmc_" + r.name().toLowerCase(Locale.ROOT);
    }

    public static void apply(Item item, Rarity r) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = sb.getTeam(name(r));
        if (t == null) t = sb.registerNewTeam(name(r));
        t.color(r.textColor());
        item.setGlowing(true);
        t.addEntity(item);
    }

    public static void clear(Item item) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Rarity r : Rarity.values()) {
            Team t = sb.getTeam(name(r));
            if (t != null) t.removeEntity(item);
        }
    }
}
