package pl.fortnitemc.match;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import pl.fortnitemc.FortniteMC;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Burza oparta na WorldBorder: fazy (oczekiwanie -> zwezanie) z konfigurowalnymi obrazeniami. */
final class StormController {
    private record Phase(int wait, int shrink, double radius, double damage) {
    }

    private enum Stage { WAIT, SHRINK, DONE }

    private final FortniteMC plugin;
    private final List<Phase> phases = new ArrayList<>();
    private World world;
    private BossBar bar;
    private BukkitTask task;
    private Stage stage = Stage.DONE;
    private int index;
    private int remaining;
    private Collection<UUID> audience = List.of();

    StormController(FortniteMC plugin) {
        this.plugin = plugin;
    }

    void start(World world, Location center, Collection<UUID> audience) {
        this.world = world;
        this.audience = audience;
        phases.clear();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("storm.phases");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                ConfigurationSection p = s.getConfigurationSection(k);
                if (p == null) continue;
                phases.add(new Phase(Math.max(1, p.getInt("wait-seconds", 60)), Math.max(1, p.getInt("shrink-seconds", 60)),
                        Math.max(1.0, p.getDouble("radius", 50)), p.getDouble("damage", 1.0)));
            }
        }
        WorldBorder border = world.getWorldBorder();
        border.setCenter(center);
        border.setSize(Math.max(10.0, plugin.getConfig().getDouble("storm.initial-radius", 500)) * 2);
        border.setDamageBuffer(0);
        border.setDamageAmount(0);
        border.setWarningDistance(10);
        bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        for (UUID id : audience) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.showBossBar(bar);
        }
        index = 0;
        if (phases.isEmpty()) {
            stage = Stage.DONE;
        } else {
            enterWait();
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        update();
    }

    private void enterWait() {
        Phase ph = phases.get(index);
        stage = Stage.WAIT;
        remaining = ph.wait();
        world.getWorldBorder().setDamageAmount(ph.damage());
    }

    private void tick() {
        if (stage == Stage.DONE) {
            update();
            return;
        }
        remaining--;
        if (remaining <= 0) {
            Phase ph = phases.get(index);
            if (stage == Stage.WAIT) {
                stage = Stage.SHRINK;
                remaining = ph.shrink();
                world.getWorldBorder().setSize(ph.radius() * 2, ph.shrink());
                broadcast(plugin.messages().comp("storm-shrink-msg", "phase", String.valueOf(index + 1)));
            } else {
                index++;
                if (index >= phases.size()) {
                    stage = Stage.DONE;
                } else {
                    enterWait();
                }
            }
        }
        update();
    }

    private void update() {
        if (bar == null) return;
        String time = String.format("%d:%02d", Math.max(0, remaining) / 60, Math.max(0, remaining) % 60);
        if (stage == Stage.WAIT) {
            Phase ph = phases.get(index);
            bar.name(plugin.messages().bare("storm-wait-bar", "phase", String.valueOf(index + 1), "time", time));
            bar.progress(clamp(remaining / (float) ph.wait()));
        } else if (stage == Stage.SHRINK) {
            Phase ph = phases.get(index);
            bar.name(plugin.messages().bare("storm-shrink-bar", "phase", String.valueOf(index + 1), "time", time));
            bar.progress(clamp(remaining / (float) ph.shrink()));
        } else {
            bar.name(plugin.messages().bare("storm-final-bar"));
            bar.progress(1f);
        }
    }

    private static float clamp(float f) {
        return Math.max(0f, Math.min(1f, f));
    }

    private void broadcast(Component c) {
        for (UUID id : audience) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(c);
        }
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (bar != null) {
            for (UUID id : audience) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.hideBossBar(bar);
            }
            bar = null;
        }
        if (world != null) {
            world.getWorldBorder().reset();
            world = null;
        }
    }
}
