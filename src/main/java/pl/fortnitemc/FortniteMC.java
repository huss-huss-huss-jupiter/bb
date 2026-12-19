package pl.fortnitemc;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;
import pl.fortnitemc.combat.CombatListener;
import pl.fortnitemc.combat.CombatService;
import pl.fortnitemc.command.*;
import pl.fortnitemc.data.ArenaData;
import pl.fortnitemc.data.PlayerDataStore;
import pl.fortnitemc.hook.ItemsAdderHook;
import pl.fortnitemc.hook.SkinsRestorerHook;
import pl.fortnitemc.island.IslandListener;
import pl.fortnitemc.island.IslandManager;
import pl.fortnitemc.item.ItemRegistry;
import pl.fortnitemc.locker.LockerListener;
import pl.fortnitemc.locker.LockerManager;
import pl.fortnitemc.loot.ChestListener;
import pl.fortnitemc.loot.LootService;
import pl.fortnitemc.match.MatchListener;
import pl.fortnitemc.match.MatchManager;
import pl.fortnitemc.match.RebootManager;
import pl.fortnitemc.tournament.HypeService;
import pl.fortnitemc.util.Keys;

public final class FortniteMC extends JavaPlugin {
    private Messages messages;
    private ArenaData arena;
    private PlayerDataStore playerStore;
    private ItemsAdderHook itemsAdder;
    private SkinsRestorerHook skins;
    private ItemRegistry items;
    private HypeService hype;
    private CombatService combat;
    private LootService loot;
    private RebootManager reboot;
    private MatchManager match;
    private IslandManager islands;
    private LockerManager locker;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Keys.init(this);
        messages = new Messages(this);
        itemsAdder = new ItemsAdderHook(this);
        skins = new SkinsRestorerHook(this);
        arena = new ArenaData(this);
        arena.load();
        playerStore = new PlayerDataStore(this);
        playerStore.load();
        items = new ItemRegistry(this);
        hype = new HypeService(this);
        combat = new CombatService(this);
        loot = new LootService(this);
        reboot = new RebootManager(this);
        match = new MatchManager(this);
        islands = new IslandManager(this);
        islands.load();
        locker = new LockerManager(this);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new CombatListener(this), this);
        pm.registerEvents(new LockerListener(this), this);
        pm.registerEvents(new MatchListener(this), this);
        pm.registerEvents(new ChestListener(this), this);
        pm.registerEvents(new IslandListener(this), this);

        bind("szafka", new LockerCommand(this));
        bind("szafkaadmin", new LockerAdminCommand(this));
        bind("startmecz", new StartMatchCommand(this));
        bind("bradmin", new BrAdminCommand(this));
        bind("kreator", new CreatorCommand(this));
        bind("zapros", new InviteCommand(this));
        bind("turniej", new TournamentCommand(this));

        Bukkit.getScheduler().runTaskTimer(this, () -> playerStore.saveIfDirty(), 20L * 300, 20L * 300);
        getLogger().info("FortniteMC wlaczony. ItemsAdder=" + itemsAdder.isReady()
                + ", SkinsRestorer=" + skins.isAvailable());
    }

    @Override
    public void onDisable() {
        if (locker != null) locker.shutdown();
        if (match != null) match.shutdown();
        if (islands != null) islands.save();
        if (playerStore != null) playerStore.save();
        if (arena != null) arena.save();
    }

    private void bind(String name, Object executor) {
        PluginCommand c = getCommand(name);
        if (c == null) {
            getLogger().warning("Brak komendy w plugin.yml: " + name);
            return;
        }
        c.setExecutor((CommandExecutor) executor);
        if (executor instanceof TabCompleter t) c.setTabCompleter(t);
    }

    public void reloadAll() {
        reloadConfig();
        items.reload();
        locker.reload();
    }

    public Messages messages() {
        return messages;
    }

    public ArenaData arena() {
        return arena;
    }

    public PlayerDataStore playerStore() {
        return playerStore;
    }

    public ItemsAdderHook itemsAdder() {
        return itemsAdder;
    }

    public SkinsRestorerHook skins() {
        return skins;
    }

    public ItemRegistry items() {
        return items;
    }

    public HypeService hype() {
        return hype;
    }

    public CombatService combat() {
        return combat;
    }

    public LootService loot() {
        return loot;
    }

    public RebootManager reboot() {
        return reboot;
    }

    public MatchManager match() {
        return match;
    }

    public IslandManager islands() {
        return islands;
    }

    public LockerManager locker() {
        return locker;
    }
}
