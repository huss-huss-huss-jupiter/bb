package pl.fortnitemc.locker;

import org.bukkit.Bukkit;

/** Oddziela klasy Citizens od reszty pluginu (ladowane tylko gdy Citizens jest wlaczony). */
final class NpcBackends {
    private NpcBackends() {
    }

    static boolean available() {
        return Bukkit.getPluginManager().isPluginEnabled("Citizens");
    }

    static LockerNpc create(String name) {
        return new CitizensLockerNpc(name);
    }
}
