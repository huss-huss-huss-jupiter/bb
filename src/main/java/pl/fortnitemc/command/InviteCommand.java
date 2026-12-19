package pl.fortnitemc.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class InviteCommand implements CommandExecutor, TabCompleter {
    private final FortniteMC plugin;

    public InviteCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.messages().send(sender, "players-only");
            return true;
        }
        if (args.length == 0) {
            plugin.messages().send(p, "island-usage");
            return true;
        }
        if (args[0].equalsIgnoreCase("akceptuj")) {
            plugin.islands().accept(p);
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(p)) {
            plugin.messages().send(p, "island-target-offline");
            return true;
        }
        plugin.islands().invite(p, target);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String pre = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if ("akceptuj".startsWith(pre)) out.add("akceptuj");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(pre)) out.add(p.getName());
        }
        return out;
    }
}
