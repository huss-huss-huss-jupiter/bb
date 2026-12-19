package pl.fortnitemc.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import pl.fortnitemc.FortniteMC;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Trwaly zapis danych graczy (YAML): Hype, statystyki, wybrane kosmetyki. */
public final class PlayerDataStore {
    private final FortniteMC plugin;
    private final File file;
    private final Map<UUID, PlayerData> map = new HashMap<>();
    private boolean dirty;

    public PlayerDataStore(FortniteMC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
    }

    public void load() {
        map.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("players");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            try {
                UUID id = UUID.fromString(key);
                PlayerData d = new PlayerData(id, s.getString("name", "?"));
                d.hype = s.getInt("hype");
                d.wins = s.getInt("wins");
                d.eliminations = s.getInt("eliminations");
                d.matches = s.getInt("matches");
                d.skin = s.getString("skin");
                d.pickaxe = s.getString("pickaxe");
                d.glider = s.getString("glider");
                d.appliedSkin = s.getString("applied-skin");
                map.put(id, d);
            } catch (IllegalArgumentException ignored) {
                // zly UUID
            }
        }
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (PlayerData d : map.values()) {
            String p = "players." + d.id + ".";
            y.set(p + "name", d.name);
            y.set(p + "hype", d.hype);
            y.set(p + "wins", d.wins);
            y.set(p + "eliminations", d.eliminations);
            y.set(p + "matches", d.matches);
            y.set(p + "skin", d.skin);
            y.set(p + "pickaxe", d.pickaxe);
            y.set(p + "glider", d.glider);
            y.set(p + "applied-skin", d.appliedSkin);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Nie mozna zapisac players.yml: " + ex.getMessage());
        }
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    public void markDirty() {
        dirty = true;
    }

    public PlayerData get(UUID id, String name) {
        PlayerData d = map.computeIfAbsent(id, k -> new PlayerData(k, name));
        if (name != null && !name.equals(d.name)) {
            d.name = name;
            dirty = true;
        }
        return d;
    }

    public PlayerData get(Player p) {
        return get(p.getUniqueId(), p.getName());
    }

    public Optional<PlayerData> find(String name) {
        for (PlayerData d : map.values()) {
            if (d.name.equalsIgnoreCase(name)) return Optional.of(d);
        }
        return Optional.empty();
    }

    public List<PlayerData> top(int n) {
        List<PlayerData> list = new ArrayList<>(map.values());
        list.sort((a, b) -> Integer.compare(b.hype, a.hype));
        return list.subList(0, Math.min(n, list.size()));
    }

    public int rankOf(UUID id) {
        List<PlayerData> list = new ArrayList<>(map.values());
        list.sort((a, b) -> Integer.compare(b.hype, a.hype));
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(id)) return i + 1;
        }
        return -1;
    }
}
