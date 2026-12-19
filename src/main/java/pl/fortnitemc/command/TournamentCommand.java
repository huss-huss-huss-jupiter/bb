package pl.fortnitemc.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.data.PlayerData;
import pl.fortnitemc.tournament.HypeService;
import pl.fortnitemc.util.Text;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class TournamentCommand implements CommandExecutor, TabCompleter {
    private final FortniteMC plugin;

    public TournamentCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "top" -> top(sender);
            case "stats" -> {
                PlayerData d = resolve(sender, args.length > 1 ? args[1] : null);
                if (d != null) stats(sender, d);
            }
            default -> {
                PlayerData d = resolve(sender, null);
                if (d != null) stats(sender, d);
                top(sender);
            }
        }
        return true;
    }

    private PlayerData resolve(CommandSender sender, String name) {
        if (name == null) {
            if (sender instanceof Player p) return plugin.playerStore().get(p);
            plugin.messages().send(sender, "players-only");
            return null;
        }
        Optional<PlayerData> d = plugin.playerStore().find(name);
        if (d.isEmpty()) {
            plugin.messages().send(sender, "island-target-offline");
            return null;
        }
        return d.get();
    }

    private void stats(CommandSender to, PlayerData d) {
        HypeService h = plugin.hype();
        HypeService.Division div = h.division(d.hype);
        HypeService.Division next = h.next(d.hype);
        to.sendMessage(plugin.messages().bare("turniej-stats", "player", d.name));
        to.sendMessage(Text.c("&7Dywizja: " + div.name()));
        to.sendMessage(Text.c("&7Hype: &e" + d.hype + (next == null ? " &8(maksymalna dywizja)"
                : " &8(do " + Text.strip(next.name()) + ": " + (next.min() - d.hype) + ")")));
        to.sendMessage(Text.c("&7Victory Royale: &6" + d.wins + " &8| &7Eliminacje: &c" + d.eliminations
                + " &8| &7Mecze: &f" + d.matches));
        int rank = plugin.playerStore().rankOf(d.id);
        if (rank > 0) to.sendMessage(Text.c("&7Pozycja w rankingu: &b#" + rank));
    }

    private void top(CommandSender to) {
        to.sendMessage(plugin.messages().bare("turniej-top"));
        List<PlayerData> top = plugin.playerStore().top(10);
        if (top.isEmpty()) {
            to.sendMessage(Text.c("&7Brak danych - zagraj mecz!"));
            return;
        }
        int i = 1;
        for (PlayerData d : top) {
            to.sendMessage(Text.c("&e#" + i++ + " &f" + d.name + " &8- &e" + d.hype + " Hype &8(" + plugin.hype().division(d.hype).name() + "&8)"));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {
        if (args.length == 1) return List.of("top", "stats");
        if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        return List.of();
    }
}
