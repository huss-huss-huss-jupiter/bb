package pl.fortnitemc.island;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import pl.fortnitemc.FortniteMC;

public final class IslandListener implements Listener {
    private final FortniteMC plugin;

    public IslandListener(FortniteMC plugin) {
        this.plugin = plugin;
    }

    private IslandManager im() {
        return plugin.islands();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) return;
        if (!im().isSettingsItem(e.getPlayer().getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        im().toggleMode(e.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (im().islandOf(e.getFrom()) != null && im().islandOf(p.getWorld()) == null) im().leave(p);
        if (im().islandOf(p.getWorld()) != null) im().enter(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (im().islandOf(p.getWorld()) != null) im().enter(p);
        }, 10L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (im().islandOf(p.getWorld()) == null) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.setDroppedExp(0);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.isDead()) p.spigot().respawn();
        }, 2L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        var is = im().islandOf(p.getWorld());
        if (is == null) return;
        Location sp = p.getWorld().getSpawnLocation().clone().add(0.5, 0, 0.5);
        e.setRespawnLocation(sp);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && im().islandOf(p.getWorld()) != null) im().enter(p);
        }, 2L);
    }
}
