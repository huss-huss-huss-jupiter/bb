package pl.fortnitemc.island;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.Messages;
import pl.fortnitemc.item.ItemRegistry;
import pl.fortnitemc.util.Keys;
import pl.fortnitemc.util.Text;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Kreator wysp Creative: wlasny plaski swiat na gracza, tryb budowania / gry, zaproszenia. */
public final class IslandManager {
    public enum Mode { BUILD, PLAY }

    public static final class Island {
        public final UUID owner;
        public final String worldName;
        public Mode mode = Mode.BUILD;

        Island(UUID owner, String worldName) {
            this.owner = owner;
            this.worldName = worldName;
        }
    }

    private record Invite(UUID owner, long expires) {
    }

    private static final String FLAT_SETTINGS = "{\"biome\":\"minecraft:plains\",\"features\":false,\"lakes\":false,"
            + "\"layers\":[{\"block\":\"minecraft:bedrock\",\"height\":1},{\"block\":\"minecraft:dirt\",\"height\":2},"
            + "{\"block\":\"minecraft:grass_block\",\"height\":1}],\"structure_overrides\":[]}";

    private final FortniteMC plugin;
    private final File file;
    private final Map<UUID, Island> byOwner = new HashMap<>();
    private final Map<String, Island> byWorld = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Map<UUID, Long> toggleCooldown = new HashMap<>();

    public IslandManager(FortniteMC plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "islands.yml");
    }

    public void load() {
        byOwner.clear();
        byWorld.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("islands");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                UUID owner = UUID.fromString(k);
                Island is = new Island(owner, "island_" + owner);
                try {
                    is.mode = Mode.valueOf(s.getString(k + ".mode", "BUILD"));
                } catch (IllegalArgumentException ex) {
                    is.mode = Mode.BUILD;
                }
                byOwner.put(owner, is);
                byWorld.put(is.worldName, is);
            } catch (IllegalArgumentException ignored) {
                // zly UUID
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Island is : byOwner.values()) y.set("islands." + is.owner + ".mode", is.mode.name());
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Nie mozna zapisac islands.yml: " + ex.getMessage());
        }
    }

    public Island islandOf(World w) {
        return w == null ? null : byWorld.get(w.getName());
    }

    public boolean isPlayWorld(World w) {
        Island is = islandOf(w);
        return is != null && is.mode == Mode.PLAY;
    }

    // ---------------------------------------------------------------- swiat

    private World ensureWorld(String name, boolean created) {
        World w = Bukkit.getWorld(name);
        if (w != null) return w;
        WorldCreator wc = new WorldCreator(name);
        wc.environment(World.Environment.NORMAL);
        wc.type(WorldType.FLAT);
        wc.generateStructures(false);
        wc.generatorSettings(FLAT_SETTINGS);
        w = wc.createWorld();
        if (w == null) return null;
        w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        w.setTime(6000);
        w.setDifficulty(Difficulty.PEACEFUL);
        int y = w.getHighestBlockYAt(0, 0) + 1;
        w.setSpawnLocation(0, y, 0);
        w.getWorldBorder().setCenter(0.5, 0.5);
        w.getWorldBorder().setSize(plugin.getConfig().getDouble("islands.world-border-size", 300));
        if (created && plugin.getConfig().getBoolean("islands.register-in-multiverse", true)
                && Bukkit.getPluginManager().isPluginEnabled("Multiverse-Core")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mv import " + name + " normal");
        }
        return w;
    }

    private Location spawn(World w) {
        int y = w.getHighestBlockYAt(0, 0) + 1;
        return new Location(w, 0.5, y, 0.5);
    }

    public boolean busy(Player p) {
        return plugin.match().isParticipant(p) || plugin.locker().isInLocker(p.getUniqueId());
    }

    /** /kreator: tworzy (jesli trzeba) i teleportuje wlasciciela na wyspe. */
    public void open(Player p) {
        Messages m = plugin.messages();
        if (busy(p)) {
            m.send(p, "island-busy");
            return;
        }
        Island is = byOwner.get(p.getUniqueId());
        boolean created = false;
        if (is == null) {
            is = new Island(p.getUniqueId(), "island_" + p.getUniqueId());
            byOwner.put(is.owner, is);
            byWorld.put(is.worldName, is);
            created = true;
        }
        World w = ensureWorld(is.worldName, created);
        if (w == null) {
            byOwner.remove(is.owner);
            byWorld.remove(is.worldName);
            p.sendMessage(Text.c("&cNie udalo sie utworzyc swiata wyspy."));
            return;
        }
        if (created) {
            save();
            m.send(p, "island-created");
        } else {
            m.send(p, "island-teleport");
        }
        teleportTo(p, is);
    }

    private void teleportTo(Player p, Island is) {
        World w = ensureWorld(is.worldName, false);
        if (w == null) return;
        p.teleport(spawn(w));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) enter(p);
        });
    }

    // ---------------------------------------------------------------- tryby

    /** Aplikuje tryb wyspy na graczu znajdujacym sie w jej swiecie (idempotentne). */
    public void enter(Player p) {
        Island is = islandOf(p.getWorld());
        if (is == null) return;
        if (is.mode == Mode.BUILD) {
            removeTagged(p, false);
            plugin.combat().resetProfile(p);
            p.setGameMode(GameMode.CREATIVE);
        } else {
            p.setGameMode(GameMode.ADVENTURE);
            plugin.combat().applyProfile(p);
            giveLoadout(p);
        }
        if (is.owner.equals(p.getUniqueId())) ensureSettingsItem(p);
    }

    /** Sprzatanie po opuszczeniu wyspy. */
    public void leave(Player p) {
        removeTagged(p, true);
        plugin.combat().resetProfile(p);
        if (!plugin.match().isParticipant(p)) p.setGameMode(Bukkit.getDefaultGameMode());
    }

    public void toggleMode(Player p) {
        Messages m = plugin.messages();
        Island is = islandOf(p.getWorld());
        if (is == null) return;
        if (!is.owner.equals(p.getUniqueId())) {
            m.send(p, "island-not-owner");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - toggleCooldown.getOrDefault(p.getUniqueId(), 0L) < 1500) return;
        toggleCooldown.put(p.getUniqueId(), now);
        is.mode = is.mode == Mode.BUILD ? Mode.PLAY : Mode.BUILD;
        save();
        for (Player o : p.getWorld().getPlayers()) {
            enter(o);
            o.sendMessage(m.comp(is.mode == Mode.BUILD ? "island-mode-build" : "island-mode-play"));
            o.playSound(o.getLocation(), "block.note_block.pling", SoundCategory.PLAYERS, 1f, is.mode == Mode.BUILD ? 1.6f : 0.8f);
        }
    }

    private ItemStack tag(ItemStack s, NamespacedKeyHolder holder) {
        ItemMeta meta = s.getItemMeta();
        meta.getPersistentDataContainer().set(holder.key(), PersistentDataType.BYTE, (byte) 1);
        s.setItemMeta(meta);
        return s;
    }

    private record NamespacedKeyHolder(org.bukkit.NamespacedKey key) {
    }

    public ItemStack settingsItem() {
        ItemStack s = plugin.items().baseStack(plugin.getConfig().getString("islands.settings-item", ""),
                ItemRegistry.mat(plugin.getConfig().getString("islands.settings-fallback-material"), Material.NETHER_STAR));
        ItemMeta meta = s.getItemMeta();
        meta.displayName(Text.item("&b&lUstawienia wyspy"));
        meta.lore(List.of(Text.item("&7Prawy przycisk: przelacz tryb"), Text.item("&aBudowanie &7(Creative) &8/ &cGra &7(Adventure + bronie)")));
        s.setItemMeta(meta);
        return tag(s, new NamespacedKeyHolder(Keys.ISLAND_SETTINGS));
    }

    public boolean isSettingsItem(ItemStack s) {
        return s != null && s.hasItemMeta()
                && s.getItemMeta().getPersistentDataContainer().has(Keys.ISLAND_SETTINGS, PersistentDataType.BYTE);
    }

    private boolean isLoadoutItem(ItemStack s) {
        return s != null && s.hasItemMeta()
                && s.getItemMeta().getPersistentDataContainer().has(Keys.ISLAND_ITEM, PersistentDataType.BYTE);
    }

    private void ensureSettingsItem(Player p) {
        PlayerInventory inv = p.getInventory();
        for (ItemStack s : inv.getContents()) {
            if (isSettingsItem(s)) return;
        }
        if (inv.getItem(8) == null) inv.setItem(8, settingsItem());
        else inv.addItem(settingsItem());
    }

    private void removeTagged(Player p, boolean includeSettings) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (isLoadoutItem(s) || (includeSettings && isSettingsItem(s))) inv.setItem(i, null);
        }
    }

    private void giveLoadout(Player p) {
        removeTagged(p, false);
        for (String entry : plugin.getConfig().getStringList("islands.play-loadout")) {
            String key = entry;
            int amount = 1;
            int star = entry.indexOf('*');
            if (star > 0) {
                key = entry.substring(0, star).trim();
                try {
                    amount = Math.max(1, Integer.parseInt(entry.substring(star + 1).trim()));
                } catch (NumberFormatException ignored) {
                    amount = 1;
                }
            }
            int remaining = amount;
            while (remaining > 0) {
                ItemStack s = plugin.items().ammo(key) != null
                        ? plugin.items().createAmmo(key, Math.min(remaining, 64))
                        : plugin.items().create(key);
                if (s == null) break;
                remaining -= plugin.items().ammo(key) != null ? s.getAmount() : remaining;
                p.getInventory().addItem(tag(s, new NamespacedKeyHolder(Keys.ISLAND_ITEM)));
            }
        }
    }

    // ---------------------------------------------------------------- zaproszenia

    public void invite(Player owner, Player target) {
        Messages m = plugin.messages();
        Island is = byOwner.get(owner.getUniqueId());
        if (is == null) {
            m.send(owner, "island-no-island");
            return;
        }
        invites.put(target.getUniqueId(), new Invite(owner.getUniqueId(), System.currentTimeMillis() + 60_000L));
        m.send(owner, "island-invite-sent", "player", target.getName());
        Component msg = m.comp("island-invite-received", "owner", owner.getName())
                .clickEvent(ClickEvent.runCommand("/zapros akceptuj"));
        target.sendMessage(msg);
    }

    public void accept(Player p) {
        Messages m = plugin.messages();
        Invite inv = invites.remove(p.getUniqueId());
        if (inv == null) {
            m.send(p, "island-invite-none");
            return;
        }
        if (System.currentTimeMillis() > inv.expires()) {
            m.send(p, "island-invite-expired");
            return;
        }
        Island is = byOwner.get(inv.owner());
        if (is == null) {
            m.send(p, "island-invite-expired");
            return;
        }
        if (busy(p)) {
            m.send(p, "island-busy");
            return;
        }
        m.send(p, "island-teleport");
        teleportTo(p, is);
    }
}
