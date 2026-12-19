package pl.fortnitemc.match;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.ItemRegistry;
import pl.fortnitemc.item.Rarity;
import pl.fortnitemc.util.Keys;
import pl.fortnitemc.util.RarityGlow;
import pl.fortnitemc.util.Text;

import java.util.*;

/** Karty Reboot (wypadaja po smierci, wygasaja) i Furgonetki Reboot (odradzaja kolegow). */
public final class RebootManager {
    private record Card(UUID owner, String ownerName, UUID itemEntity, BukkitTask expiry, BukkitTask beacon) {
    }

    private final FortniteMC plugin;
    private final Map<UUID, Card> cards = new HashMap<>();

    public RebootManager(FortniteMC plugin) {
        this.plugin = plugin;
    }

    public UUID ownerOf(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return null;
        String v = s.getItemMeta().getPersistentDataContainer().get(Keys.REBOOT_OWNER, PersistentDataType.STRING);
        if (v == null) return null;
        try {
            return UUID.fromString(v);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private ItemStack createCard(Player dead) {
        ItemStack s = plugin.items().baseStack(plugin.getConfig().getString("reboot.card-item", ""),
                ItemRegistry.mat(plugin.getConfig().getString("reboot.card-fallback-material"), Material.NAME_TAG));
        ItemMeta m = s.getItemMeta();
        m.displayName(Text.item(plugin.messages().raw("reboot-card-name", "player", dead.getName())));
        m.lore(List.of(Text.item("&7Zanies te karte do &bFurgonetki Reboot&7,"), Text.item("&7aby odrodzic kolege z druzyny.")));
        m.getPersistentDataContainer().set(Keys.REBOOT_OWNER, PersistentDataType.STRING, dead.getUniqueId().toString());
        s.setItemMeta(m);
        s.setAmount(1);
        return s;
    }

    public void dropCard(Player dead, Location at) {
        UUID owner = dead.getUniqueId();
        expire(owner, false);
        World w = at.getWorld();
        Item item = w.dropItem(at.clone().add(0, 0.5, 0), createCard(dead));
        item.setUnlimitedLifetime(true);
        item.setInvulnerable(true);
        item.setVelocity(new Vector(0, 0.2, 0));
        RarityGlow.apply(item, Rarity.LEGENDARY);
        item.customName(Text.c(plugin.messages().raw("reboot-card-name", "player", dead.getName())));
        item.setCustomNameVisible(true);
        int seconds = Math.max(5, plugin.getConfig().getInt("reboot.card-lifetime-seconds", 90));
        BukkitTask expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> expire(owner, true), seconds * 20L);
        BukkitTask beacon = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (item.isValid()) {
                item.getWorld().spawnParticle(Particle.END_ROD, item.getLocation().add(0, 0.6, 0), 4, 0.15, 0.4, 0.15, 0.02);
            }
        }, 10L, 10L);
        cards.put(owner, new Card(owner, dead.getName(), item.getUniqueId(), expiry, beacon));
        for (Player mate : plugin.match().aliveTeammates(owner)) {
            mate.sendMessage(plugin.messages().comp("reboot-dropped", "player", dead.getName(), "seconds", String.valueOf(seconds)));
            mate.playSound(mate.getLocation(), "block.note_block.chime", SoundCategory.PLAYERS, 1f, 1.5f);
        }
    }

    private void expire(UUID owner, boolean notify) {
        Card c = cards.remove(owner);
        if (c == null) return;
        c.expiry().cancel();
        c.beacon().cancel();
        Entity e = Bukkit.getEntity(c.itemEntity());
        if (e != null) {
            if (e instanceof Item it) RarityGlow.clear(it);
            e.remove();
        }
        for (Player p : Bukkit.getOnlinePlayers()) removeCards(p.getInventory(), owner);
        World w = plugin.match().world();
        if (w != null) {
            for (Item it : w.getEntitiesByClass(Item.class)) {
                if (owner.equals(ownerOf(it.getItemStack()))) {
                    RarityGlow.clear(it);
                    it.remove();
                }
            }
        }
        if (notify) {
            plugin.match().broadcast(plugin.messages().comp("reboot-expired", "player", c.ownerName()));
        }
    }

    private void removeCards(PlayerInventory inv, UUID owner) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s != null && owner.equals(ownerOf(s))) inv.setItem(i, null);
        }
    }

    public void clearAll() {
        for (UUID owner : new ArrayList<>(cards.keySet())) expire(owner, false);
    }

    /** Klikniecie prawym na zarejestrowany blok furgonetki. */
    public void tryRevive(Player user, Block van) {
        MatchManager mm = plugin.match();
        var m = plugin.messages();
        if (!mm.isAlive(user)) return;
        ItemStack hand = user.getInventory().getItemInMainHand();
        UUID owner = ownerOf(hand);
        if (owner == null) {
            m.send(user, "reboot-need-card");
            return;
        }
        if (!mm.sameTeam(user.getUniqueId(), owner) || owner.equals(user.getUniqueId())) {
            m.send(user, "reboot-wrong-team");
            return;
        }
        if (!mm.isEliminated(owner)) {
            m.send(user, "reboot-not-eliminated");
            return;
        }
        Player target = Bukkit.getPlayer(owner);
        if (target == null || !target.isOnline()) {
            m.send(user, "reboot-offline");
            return;
        }
        hand.setAmount(hand.getAmount() - 1);
        user.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
        expire(owner, false);
        if (!mm.revive(target, van.getLocation())) return;

        World w = van.getWorld();
        Location c = van.getLocation().add(0.5, 1.2, 0.5);
        w.playSound(c, "block.beacon.activate", SoundCategory.PLAYERS, 2f, 1.2f);
        w.playSound(c, "entity.firework_rocket.launch", SoundCategory.PLAYERS, 2f, 0.8f);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, c, 60, 0.5, 1.0, 0.5, 0.4);
        double height = plugin.getConfig().getDouble("reboot.spawn-height", 80);
        for (double y = 0; y <= height; y += 1.5) {
            w.spawnParticle(Particle.END_ROD, c.clone().add(0, y, 0), 2, 0.1, 0.1, 0.1, 0.0);
        }
        mm.broadcast(m.comp("reboot-revived", "player", target.getName(), "by", user.getName()));
    }
}
