package pl.fortnitemc.command;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.Messages;
import pl.fortnitemc.data.ArenaData;

import java.util.List;
import java.util.Locale;

public final class BrAdminCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("bus_start", "bus_end", "zone_center", "add_chest", "add_van",
            "remove_chest", "remove_van", "status", "reload");
    private final FortniteMC plugin;

    public BrAdminCommand(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        Messages m = plugin.messages();
        if (!sender.hasPermission("fortnitemc.admin")) {
            m.send(sender, "no-permission");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.equals("reload")) {
            plugin.reloadAll();
            m.send(sender, "br-reloaded");
            return true;
        }
        if (sub.equals("status")) {
            m.send(sender, "br-status", "chests", String.valueOf(plugin.arena().chestCount()),
                    "vans", String.valueOf(plugin.arena().vanCount()));
            return true;
        }
        if (!(sender instanceof Player p)) {
            m.send(sender, "players-only");
            return true;
        }
        ArenaData a = plugin.arena();
        switch (sub) {
            case "bus_start", "bus_end" -> {
                a.set(sub, p.getLocation());
                m.send(p, "admin-set", "what", sub);
            }
            case "zone_center" -> {
                Location l = p.getLocation();
                a.set(sub, new Location(l.getWorld(), l.getBlockX() + 0.5, l.getY(), l.getBlockZ() + 0.5));
                m.send(p, "admin-set", "what", sub);
            }
            case "add_chest", "add_van", "remove_chest", "remove_van" -> {
                Block b = p.getTargetBlockExact(6);
                if (b == null || b.getType().isAir()) {
                    m.send(p, "br-look-at-block");
                    return true;
                }
                switch (sub) {
                    case "add_chest" -> {
                        a.addChest(b);
                        m.send(p, "br-chest-added");
                    }
                    case "add_van" -> {
                        a.addVan(b);
                        m.send(p, "br-van-added");
                    }
                    case "remove_chest" -> m.send(p, a.removeChest(b) ? "br-chest-removed" : "br-not-registered");
                    default -> m.send(p, a.removeVan(b) ? "br-van-removed" : "br-not-registered");
                }
            }
            default -> m.send(p, "usage-bradmin");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command c, @NotNull String a, @NotNull String[] args) {
        if (args.length != 1) return List.of();
        String pre = args[0].toLowerCase(Locale.ROOT);
        return SUBS.stream().filter(x -> x.startsWith(pre)).toList();
    }
}
