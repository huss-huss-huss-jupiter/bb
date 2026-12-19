package pl.fortnitemc.data;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.util.Locs;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Lokalizacje areny, zarejestrowane skrzynie i furgonetki Reboot (arena.yml). */
public final class ArenaData {
    public static final String CAMERA = "camera";
    public static final String PEDESTAL = "pedestal";
    public static final String LOBBY = "lobby";
    public static final String BUS_START = "bus_start";
    public static final String BUS_END = "bus_end";
    public static final String ZONE_CENTER = "zone_center";

    private final FortniteMC plugin;
    private final File file;
    private final Map<String, String> locations = new HashMap<>();
    private final Map<String, String> chests = new LinkedHashMap<>();
    private final Set<String> vans = new LinkedHashSet<>();

    public ArenaData(FortniteMC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arena.yml");
    }

    public void load() {
        locations.clear();
        chests.clear();
        vans.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("locations");
        if (s != null) {
            for (String k : s.getKeys(false)) locations.put(k, s.getString(k));
        }
        for (String line : y.getStringList("chests")) {
            int i = line.indexOf('|');
            if (i > 0) chests.put(line.substring(0, i), line.substring(i + 1));
        }
        vans.addAll(y.getStringList("vans"));
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, String> e : locations.entrySet()) y.set("locations." + e.getKey(), e.getValue());
        List<String> list = new ArrayList<>();
        for (Map.Entry<String, String> e : chests.entrySet()) list.add(e.getKey() + "|" + e.getValue());
        y.set("chests", list);
        y.set("vans", new ArrayList<>(vans));
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Nie mozna zapisac arena.yml: " + ex.getMessage());
        }
    }

    public Location get(String name) {
        return Locs.decode(locations.get(name));
    }

    public void set(String name, Location l) {
        locations.put(name, Locs.encode(l));
        save();
    }

    public boolean isChest(Block b) {
        return b != null && chests.containsKey(Locs.blockKey(b));
    }

    public boolean addChest(Block b) {
        String key = Locs.blockKey(b);
        if (chests.containsKey(key)) return false;
        chests.put(key, b.getBlockData().getAsString());
        save();
        return true;
    }

    public boolean removeChest(Block b) {
        boolean r = chests.remove(Locs.blockKey(b)) != null;
        if (r) save();
        return r;
    }

    public void restoreChests() {
        for (Map.Entry<String, String> e : chests.entrySet()) {
            Block b = Locs.blockFromKey(e.getKey());
            if (b == null) continue;
            try {
                b.setBlockData(Bukkit.createBlockData(e.getValue()), false);
            } catch (IllegalArgumentException ignored) {
                // niepoprawne dane bloku
            }
        }
    }

    public boolean isVan(Block b) {
        return b != null && vans.contains(Locs.blockKey(b));
    }

    public boolean addVan(Block b) {
        boolean r = vans.add(Locs.blockKey(b));
        if (r) save();
        return r;
    }

    public boolean removeVan(Block b) {
        boolean r = vans.remove(Locs.blockKey(b));
        if (r) save();
        return r;
    }

    public int chestCount() {
        return chests.size();
    }

    public int vanCount() {
        return vans.size();
    }
}
