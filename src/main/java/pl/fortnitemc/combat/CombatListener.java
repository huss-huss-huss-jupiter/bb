package pl.fortnitemc.combat;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.HealDef;
import pl.fortnitemc.item.WeaponDef;

public final class CombatListener implements Listener {
    private final FortniteMC plugin;
    private final CombatService combat;

    public CombatListener(FortniteMC plugin) {
        this.plugin = plugin;
        this.combat = plugin.combat();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String key = plugin.items().keyOf(hand);
        if (key == null) return;
        Block clicked = e.getClickedBlock();
        if (clicked != null && (plugin.arena().isChest(clicked) || plugin.arena().isVan(clicked))) return;
        WeaponDef w = plugin.items().weapon(key);
        if (w != null) {
            e.setCancelled(true);
            if (combat.canFight(p)) combat.tryFire(p, hand, w);
            return;
        }
        HealDef h = plugin.items().heal(key);
        if (h != null) {
            e.setCancelled(true);
            if (combat.canFight(p)) combat.startHeal(p, h);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (plugin.locker().isInLocker(p.getUniqueId())) return;
        WeaponDef w = plugin.items().weaponOf(p.getInventory().getItemInMainHand());
        if (w == null || !combat.canFight(p)) return;
        e.setCancelled(true);
        combat.startReload(p, w);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        combat.cancelAll(p.getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && combat.canFight(p)) combat.showWeaponBar(p);
        });
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        combat.handleProjectileHit(e);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && combat.isHealing(p.getUniqueId()) && e.getFinalDamage() > 0) {
            combat.cancelHeal(p.getUniqueId());
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        combat.cancelAll(e.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        combat.purge(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (!plugin.match().isParticipant(p) && !plugin.islands().isPlayWorld(p.getWorld()) && combat.hasProfile(p)) {
                combat.resetProfile(p);
            }
        }, 5L);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && combat.hasProfile(p)) {
            e.setCancelled(true);
            p.setFoodLevel(20);
        }
    }

    @EventHandler
    public void onRegen(EntityRegainHealthEvent e) {
        if (e.getEntity() instanceof Player p && combat.hasProfile(p)
                && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) {
            e.setCancelled(true);
        }
    }
}
