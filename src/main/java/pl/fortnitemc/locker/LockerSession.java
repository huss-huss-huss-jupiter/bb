package pl.fortnitemc.locker;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import pl.fortnitemc.data.PlayerData;

import java.util.EnumMap;

final class LockerSession {
    final Player player;
    final PlayerData data;
    final EnumMap<LockerCategory, Integer> index = new EnumMap<>(LockerCategory.class);
    LockerCategory category = LockerCategory.SKINS;
    LockerNpc npc;
    BossBar bar;
    BukkitTask rotateTask;
    BukkitTask uiTask;

    Location origin;
    float walkSpeed;
    float flySpeed;
    GameMode gameMode;
    boolean allowFlight;
    boolean flying;
    boolean invulnerable;

    double angle;
    long lastInput;
    int skinToken;
    int uiTicks;

    LockerSession(Player player, PlayerData data) {
        this.player = player;
        this.data = data;
    }

    boolean debounce() {
        long now = System.currentTimeMillis();
        if (now - lastInput < 120) return false;
        lastInput = now;
        return true;
    }
}
