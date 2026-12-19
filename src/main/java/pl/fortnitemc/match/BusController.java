package pl.fortnitemc.match;

import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.ItemRegistry;

import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Latajacy Autobus Bojowy: ArmorStand z modelem ItemsAdder, gracze jako pasazerowie. */
final class BusController {
    private final FortniteMC plugin;
    private final MatchManager match;
    private final Set<UUID> riders = new LinkedHashSet<>();
    private ArmorStand stand;
    private BukkitTask task;
    private Location current;
    private Vector step;
    private int ticksLeft;
    private int counter;

    BusController(FortniteMC plugin, MatchManager match) {
        this.plugin = plugin;
        this.match = match;
    }

    void start(Location from, Location to, double blocksPerSecond, Collection<Player> players) {
        World w = from.getWorld();
        Vector delta = to.toVector().subtract(from.toVector());
        double perTick = Math.max(0.1, blocksPerSecond) / 20.0;
        step = delta.clone().normalize().multiply(perTick);
        ticksLeft = (int) Math.ceil(delta.length() / perTick);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.getX(), delta.getZ()));
        current = from.clone();
        current.setYaw(yaw);
        current.setPitch(0f);
        ItemStack model = plugin.items().baseStack(plugin.getConfig().getString("bus.model-item", ""),
                ItemRegistry.mat(plugin.getConfig().getString("bus.fallback-material"), Material.MINECART));
        stand = w.spawn(current, ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setPersistent(false);
            s.setBasePlate(false);
            s.setArms(false);
            s.setSilent(true);
            s.setCollidable(false);
            s.getEquipment().setHelmet(model);
        });
        for (Player p : players) {
            riders.add(p.getUniqueId());
            p.teleport(current);
            stand.addPassenger(p);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        if (stand == null || !stand.isValid()) {
            stop();
            return;
        }
        for (Iterator<UUID> it = riders.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline()) {
                it.remove();
                continue;
            }
            if (!stand.getPassengers().contains(p)) {
                it.remove();
                release(p);
            }
        }
        if (ticksLeft-- <= 0) {
            finish();
            return;
        }
        current.add(step);
        stand.teleport(current, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.EntityState.RETAIN_PASSENGERS);
        counter++;
        if (counter % 40 == 0) {
            current.getWorld().playSound(current, "entity.phantom.flap", SoundCategory.AMBIENT, 4f, 0.6f);
        }
        if (counter % 4 == 0) {
            current.getWorld().spawnParticle(Particle.CLOUD, current.clone().add(0, -1, 0), 3, 0.5, 0.2, 0.5, 0.01);
        }
    }

    private void release(Player p) {
        Location l = current.clone().add(0, -2, 0);
        l.setYaw(p.getLocation().getYaw());
        l.setPitch(p.getLocation().getPitch());
        p.teleport(l);
        match.onBusExit(p);
    }

    private void finish() {
        for (UUID id : new LinkedHashSet<>(riders)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            stand.removePassenger(p);
            release(p);
        }
        riders.clear();
        stop();
        match.onBusFinished();
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (stand != null) {
            stand.eject();
            stand.remove();
            stand = null;
        }
    }
}
