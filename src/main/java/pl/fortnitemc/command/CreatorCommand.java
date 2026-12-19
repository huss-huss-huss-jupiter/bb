package pl.fortnitemc.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;

public final class CreatorCommand implements CommandExecutor {
    private final FortniteMC plugin;

    public CreatorCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.messages().send(sender, "players-only");
            return true;
        }
        plugin.islands().open(p);
        return true;
    }
}
