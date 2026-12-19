package pl.fortnitemc.tournament;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.data.PlayerData;

import java.util.ArrayList;
import java.util.List;

/** Punkty Hype i dywizje (Open / Contender / Champion). */
public final class HypeService {
    public record Division(String key, String name, int min) {
    }

    private final FortniteMC plugin;

    public HypeService(FortniteMC plugin) {
        this.plugin = plugin;
    }

    public List<Division> divisions() {
        List<Division> list = new ArrayList<>();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("tournament.divisions");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                ConfigurationSection d = s.getConfigurationSection(k);
                if (d != null) list.add(new Division(k, d.getString("name", k), d.getInt("min", 0)));
            }
        }
        list.sort((a, b) -> Integer.compare(a.min(), b.min()));
        if (list.isEmpty()) list.add(new Division("open", "&7Open", 0));
        return list;
    }

    public Division division(int hype) {
        Division best = divisions().get(0);
        for (Division d : divisions()) {
            if (hype >= d.min()) best = d;
        }
        return best;
    }

    /** Nastepna dywizja lub null, gdy gracz jest w najwyzszej. */
    public Division next(int hype) {
        for (Division d : divisions()) {
            if (d.min() > hype) return d;
        }
        return null;
    }

    public void addElimination(Player killer) {
        int amount = plugin.getConfig().getInt("tournament.hype.elimination", 20);
        PlayerData d = plugin.playerStore().get(killer);
        d.hype += amount;
        d.eliminations++;
        plugin.playerStore().markDirty();
        killer.sendActionBar(plugin.messages().bare("hype-elim", "amount", String.valueOf(amount)));
    }

    public void addVictory(Player winner) {
        int amount = plugin.getConfig().getInt("tournament.hype.victory", 60);
        PlayerData d = plugin.playerStore().get(winner);
        d.hype += amount;
        d.wins++;
        plugin.playerStore().markDirty();
        winner.sendMessage(plugin.messages().comp("hype-win", "amount", String.valueOf(amount)));
    }
}
