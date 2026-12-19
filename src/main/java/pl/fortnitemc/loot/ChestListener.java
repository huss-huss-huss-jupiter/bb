package pl.fortnitemc.loot;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.Rarity;
import pl.fortnitemc.util.RarityGlow;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ChestListener implements Listener {
    private final FortniteMC plugin;

    public ChestListener(FortniteMC plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || !plugin.arena().isChest(b)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!plugin.match().isAlive(p) && !p.hasPermission("fortnitemc.admin")) return;
        if (b.getType().isAir()) return;
        open(b);
    }

    private void open(Block b) {
        World w = b.getWorld();
        Location c = b.getLocation().add(0.5, 0.6, 0.5);
        List<ItemStack> loot = plugin.loot().roll();
        Rarity best = Rarity.COMMON;
        for (ItemStack s : loot) {
            Rarity r = plugin.items().rarityOf(s);
            if (r != null && r.ordinal() > best.ordinal()) best = r;
        }
        w.playSound(c, "block.chest.open", SoundCategory.BLOCKS, 1f, 1f);
        w.playSound(c, "entity.experience_orb.pickup", SoundCategory.BLOCKS, 1f, 0.8f + 0.2f * best.ordinal());
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, c, 25, 0.3, 0.3, 0.3, 0.3);
        w.spawnParticle(Particle.DUST, c, 30, 0.35, 0.35, 0.35, 0, new Particle.DustOptions(best.particleColor(), 1.4f));
        b.setType(Material.AIR, false);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (ItemStack s : loot) {
            Item it = w.dropItem(c, s);
            it.setVelocity(new Vector(rnd.nextDouble(-0.12, 0.12), 0.25, rnd.nextDouble(-0.12, 0.12)));
            it.setPickupDelay(15);
            Rarity r = plugin.items().rarityOf(s);
            if (r != null) RarityGlow.apply(it, r);
            if (s.hasItemMeta() && s.getItemMeta().displayName() != null) {
                it.customName(s.getItemMeta().displayName());
                it.setCustomNameVisible(true);
            }
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if ((plugin.arena().isChest(b) || plugin.arena().isVan(b)) && !e.getPlayer().hasPermission("fortnitemc.admin")) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (!e.isCancelled()) RarityGlow.clear(e.getItem());
    }

    @EventHandler
    public void onDespawn(ItemDespawnEvent e) {
        RarityGlow.clear(e.getEntity());
    }
}
