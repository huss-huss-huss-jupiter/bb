package pl.fortnitemc.match;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.FortniteMC;

import java.util.UUID;

public final class MatchListener implements Listener {
    private final FortniteMC plugin;

    public MatchListener(FortniteMC plugin) {
        this.plugin = plugin;
    }

    private MatchManager mm() {
        return plugin.match();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        MatchManager.MatchPlayer mp = mm().get(p.getUniqueId());
        if (mp == null || !mp.alive) return;
        e.deathMessage(null);
        e.setDroppedExp(0);
        e.setKeepInventory(false);
        e.getDrops().removeIf(s -> plugin.locker().isCosmetic(s));
        mm().eliminate(p, p.getKiller(), true);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.isDead()) p.spigot().respawn();
        }, 2L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        MatchManager.MatchPlayer mp = mm().get(p.getUniqueId());
        if (mp == null || mp.alive || mp.deathLocation == null) return;
        Location l = mp.deathLocation.clone().add(0, 3, 0);
        e.setRespawnLocation(l);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && mm().isEliminated(p.getUniqueId())) p.setGameMode(GameMode.SPECTATOR);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        mm().onPlayerQuit(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (mm().isEliminated(p.getUniqueId())) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && mm().isEliminated(p.getUniqueId())) {
                    p.setGameMode(GameMode.SPECTATOR);
                    Location z = plugin.arena().get(pl.fortnitemc.data.ArenaData.ZONE_CENTER);
                    if (z != null) p.teleport(z.clone().add(0, 40, 0));
                }
            }, 5L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && mm().isOnBus(p.getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPickup(EntityPickupItemEvent e) {
        ItemStack st = e.getItem().getItemStack();
        UUID owner = plugin.reboot().ownerOf(st);
        if (owner == null) return;
        if (!(e.getEntity() instanceof Player p) || !mm().isAlive(p)
                || owner.equals(p.getUniqueId()) || !mm().sameTeam(owner, p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onVanClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        if (e.getClickedBlock() == null || !plugin.arena().isVan(e.getClickedBlock())) return;
        e.setCancelled(true);
        plugin.reboot().tryRevive(e.getPlayer(), e.getClickedBlock());
    }

    // ----- ochrona kosmetykow

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent e) {
        ItemStack s = e.getItemDrop().getItemStack();
        if (plugin.locker().isCosmetic(s) && mm().isParticipant(e.getPlayer())) e.setCancelled(true);
        if (s.hasItemMeta() && s.getItemMeta().getPersistentDataContainer()
                .has(pl.fortnitemc.util.Keys.ISLAND_SETTINGS, org.bukkit.persistence.PersistentDataType.BYTE)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        boolean glider = plugin.locker().isGliderItem(e.getCurrentItem())
                && e.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR;
        if (glider && mm().isParticipant(p)) e.setCancelled(true);
        ItemStack cur = e.getCurrentItem();
        ItemStack cursor = e.getCursor();
        boolean settings = isSettings(cur) || isSettings(cursor);
        if (settings && (e.getClickedInventory() == null || e.getClickedInventory().getType() != InventoryType.PLAYER
                || e.isShiftClick())) {
            e.setCancelled(true);
        }
    }

    private boolean isSettings(ItemStack s) {
        return s != null && s.hasItemMeta() && s.getItemMeta().getPersistentDataContainer()
                .has(pl.fortnitemc.util.Keys.ISLAND_SETTINGS, org.bukkit.persistence.PersistentDataType.BYTE);
    }
}
