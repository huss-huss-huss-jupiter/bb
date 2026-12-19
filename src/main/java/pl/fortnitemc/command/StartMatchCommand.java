package pl.fortnitemc.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;

import java.util.List;

public final class StartMatchCommand implements CommandExecutor, TabCompleter {
    private final FortniteMC plugin;

    public StartMatchCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("fortnitemc.admin")) {
            plugin.messages().send(sender, "no-permission");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("stop")) {
            if (!plugin.match().isActive()) {
                plugin.messages().send(sender, "match-none");
                return true;
            }
            plugin.match().end();
            plugin.messages().send(sender, "match-stopped");
            return true;
        }
        plugin.match().start(sender);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {
        return args.length == 1 ? List.of("stop") : List.of();
    }
}
