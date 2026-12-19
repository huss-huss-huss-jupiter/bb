package pl.fortnitemc.command;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.data.ArenaData;

import java.util.List;
import java.util.Locale;

public final class LockerAdminCommand implements CommandExecutor, TabCompleter {
    private final FortniteMC plugin;

    public LockerAdminCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("fortnitemc.admin")) {
            plugin.messages().send(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player p)) {
            plugin.messages().send(sender, "players-only");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        Location l = p.getLocation();
        switch (sub) {
            case "camera" -> plugin.arena().set(ArenaData.CAMERA, l);
            case "pedestal" -> plugin.arena().set(ArenaData.PEDESTAL,
                    new Location(l.getWorld(), l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5, l.getYaw(), 0f));
            case "lobby" -> plugin.arena().set(ArenaData.LOBBY, l);
            default -> {
                plugin.messages().send(p, "usage-szafkaadmin");
                return true;
            }
        }
        plugin.messages().send(p, "admin-set", "what", sub);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {
        return args.length == 1 ? List.of("camera", "pedestal", "lobby") : List.of();
    }
}
