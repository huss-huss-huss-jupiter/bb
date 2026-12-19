package pl.fortnitemc.match;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.Messages;
import pl.fortnitemc.data.ArenaData;
import pl.fortnitemc.data.PlayerData;
import pl.fortnitemc.locker.Cosmetic;
import pl.fortnitemc.locker.LockerCategory;
import pl.fortnitemc.util.Text;

import java.time.Duration;
import java.util.*;

/** Cykl zycia meczu Battle Royale: autobus, skok, lotnia, burza, eliminacje, zwyciestwo. */
public final class MatchManager {
    public enum State { IDLE, BUS, RUNNING }

    public static final class MatchPlayer {
        public final UUID id;
        public final String name;
        public final int team;
        public boolean alive = true;
        public boolean onBus;
        public boolean airborne;
        public boolean gliding;
        public ItemStack savedHelmet;
        public Location deathLocation;
        public int kills;

        MatchPlayer(UUID id, String name, int team) {
            this.id = id;
            this.name = name;
            this.team = team;
        }
    }

    private final FortniteMC plugin;
    private final Map<UUID, MatchPlayer> players = new LinkedHashMap<>();
    private State state = State.IDLE;
    private World world;
    private int teamCount;
    private boolean ending;
    private Boolean oldImmediateRespawn;
    private BusController bus;
    private StormController storm;
    private BukkitTask gliderTask;
    private BukkitTask timeoutTask;

    public MatchManager(FortniteMC plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- zapytania

    public State state() {
        return state;
    }

    public boolean isActive() {
        return state != State.IDLE;
    }

    public World world() {
        return world;
    }

    public MatchPlayer get(UUID id) {
        return players.get(id);
    }

    public Collection<MatchPlayer> all() {
        return players.values();
    }

    public boolean isParticipant(Player p) {
        return players.containsKey(p.getUniqueId());
    }

    public boolean isAlive(Player p) {
        MatchPlayer mp = players.get(p.getUniqueId());
        return mp != null && mp.alive;
    }

    public boolean isOnBus(UUID id) {
        MatchPlayer mp = players.get(id);
        return mp != null && mp.onBus;
    }

    public boolean isEliminated(UUID id) {
        MatchPlayer mp = players.get(id);
        return mp != null && !mp.alive;
    }

    public boolean sameTeam(UUID a, UUID b) {
        MatchPlayer x = players.get(a);
        MatchPlayer y = players.get(b);
        return x != null && y != null && x.team == y.team;
    }

    public List<Player> aliveTeammates(UUID of) {
        List<Player> list = new ArrayList<>();
        MatchPlayer me = players.get(of);
        if (me == null) return list;
        for (MatchPlayer mp : players.values()) {
            if (mp.team == me.team && mp.alive && !mp.id.equals(of)) {
                Player p = Bukkit.getPlayer(mp.id);
                if (p != null) list.add(p);
            }
        }
        return list;
    }

    private boolean teamHasAlive(int team) {
        for (MatchPlayer mp : players.values()) {
            if (mp.team == team && mp.alive) return true;
        }
        return false;
    }

    public void broadcast(Component c) {
        for (MatchPlayer mp : players.values()) {
            Player p = Bukkit.getPlayer(mp.id);
            if (p != null) p.sendMessage(c);
        }
    }

    // ---------------------------------------------------------------- start

    public void start(CommandSender sender) {
        Messages m = plugin.messages();
        if (state != State.IDLE) {
            m.send(sender, "match-already");
            return;
        }
        ArenaData a = plugin.arena();
        Location lobby = a.get(ArenaData.LOBBY);
        Location busStart = a.get(ArenaData.BUS_START);
        Location busEnd = a.get(ArenaData.BUS_END);
        Location zone = a.get(ArenaData.ZONE_CENTER);
        List<String> missing = new ArrayList<>();
        if (lobby == null) missing.add("lobby (/szafkaadmin lobby)");
        if (busStart == null) missing.add("bus_start");
        if (busEnd == null) missing.add("bus_end");
        if (zone == null) missing.add("zone_center");
        if (busStart != null && busEnd != null && busStart.getWorld() != busEnd.getWorld()) missing.add("bus_start/bus_end w tym samym swiecie");
        if (busStart != null && busEnd != null && busStart.getWorld() == busEnd.getWorld() && busStart.distance(busEnd) < 20) missing.add("bus_start i bus_end min. 20 blokow od siebie");
        if (!missing.isEmpty()) {
            m.send(sender, "match-need-config", "what", String.join(", ", missing));
            return;
        }
        List<Player> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.locker().isInLocker(p.getUniqueId())) continue;
            if (plugin.islands().islandOf(p.getWorld()) != null) continue;
            if (!p.getWorld().equals(lobby.getWorld())) continue;
            list.add(p);
        }
        if (list.size() < Math.max(1, plugin.getConfig().getInt("match.min-players", 1))) {
            m.send(sender, "match-no-players");
            return;
        }

        world = busStart.getWorld();
        oldImmediateRespawn = world.getGameRuleValue(GameRule.DO_IMMEDIATE_RESPAWN);
        world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
        a.restoreChests();

        Collections.shuffle(list);
        int teamSize = Math.max(1, plugin.getConfig().getInt("match.team-size", 1));
        teamCount = (int) Math.ceil(list.size() / (double) teamSize);
        players.clear();
        ending = false;
        for (int i = 0; i < list.size(); i++) {
            Player p = list.get(i);
            MatchPlayer mp = new MatchPlayer(p.getUniqueId(), p.getName(), i / teamSize);
            mp.onBus = true;
            players.put(p.getUniqueId(), mp);
            prepare(p);
        }
        state = State.BUS;
        bus = new BusController(plugin, this);
        bus.start(busStart, busEnd, plugin.getConfig().getDouble("bus.speed-blocks-per-second", 14.0), list);
        storm = new StormController(plugin);
        storm.start(world, zone, new ArrayList<>(players.keySet()));
        gliderTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGliders, 2L, 2L);
        long max = plugin.getConfig().getLong("match.max-duration-minutes", 30) * 60L * 20L;
        timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            broadcast(plugin.messages().comp("match-timeout"));
            end();
        }, max);

        Title title = Title.title(plugin.messages().bare("match-title"), plugin.messages().bare("match-subtitle"),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800)));
        for (Player p : list) p.showTitle(title);
        for (Player p : list) {
            PlayerData d = plugin.playerStore().get(p);
            d.matches++;
        }
        plugin.playerStore().markDirty();
    }

    private void prepare(Player p) {
        p.getInventory().clear();
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setGameMode(GameMode.SURVIVAL);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        plugin.combat().applyProfile(p);
        giveLoadout(p);
    }

    private void giveLoadout(Player p) {
        PlayerData d = plugin.playerStore().get(p);
        Cosmetic pick = plugin.locker().selected(d, LockerCategory.PICKAXES);
        ItemStack item = plugin.locker().cosmeticItem(pick);
        if (item != null) p.getInventory().setItem(0, item);
    }

    // ---------------------------------------------------------------- autobus i lotnia

    void onBusExit(Player p) {
        MatchPlayer mp = players.get(p.getUniqueId());
        if (mp == null) return;
        mp.onBus = false;
        mp.airborne = true;
        p.setFallDistance(0f);
    }

    void onBusFinished() {
        if (state == State.BUS) state = State.RUNNING;
        bus = null;
    }

    public void markAirborne(Player p) {
        MatchPlayer mp = players.get(p.getUniqueId());
        if (mp != null) {
            mp.airborne = true;
            mp.onBus = false;
        }
    }

    private double heightAboveGround(Player p) {
        Location l = p.getLocation();
        var hit = l.getWorld().rayTraceBlocks(l, new Vector(0, -1, 0), 400, FluidCollisionMode.ALWAYS, true);
        if (hit == null) return 400;
        return l.getY() - hit.getHitPosition().getY();
    }

    private void tickGliders() {
        double deploy = plugin.getConfig().getDouble("match.glider-deploy-height", 35.0);
        for (MatchPlayer mp : players.values()) {
            if (!mp.airborne || !mp.alive) continue;
            Player p = Bukkit.getPlayer(mp.id);
            if (p == null || !p.isOnline() || p.getGameMode() == GameMode.SPECTATOR) continue;
            double h = heightAboveGround(p);
            if (!mp.gliding && h <= deploy) {
                deployGlider(p, mp);
            } else if (mp.gliding && (p.isOnGround() || h <= 0.6)) {
                landGlider(p, mp);
            } else if (!mp.gliding && p.isOnGround()) {
                mp.airborne = false;
            }
        }
    }

    private void deployGlider(Player p, MatchPlayer mp) {
        mp.gliding = true;
        mp.savedHelmet = p.getInventory().getHelmet();
        PlayerData d = plugin.playerStore().get(p);
        ItemStack glider = plugin.locker().cosmeticItem(plugin.locker().selected(d, LockerCategory.GLIDERS));
        if (glider != null) p.getInventory().setHelmet(glider);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        p.getWorld().playSound(p.getLocation(), "entity.bat.takeoff", SoundCategory.PLAYERS, 1f, 1.2f);
        p.sendActionBar(plugin.messages().bare("glider-open"));
    }

    private void landGlider(Player p, MatchPlayer mp) {
        mp.gliding = false;
        mp.airborne = false;
        p.removePotionEffect(PotionEffectType.SLOW_FALLING);
        if (plugin.locker().isGliderItem(p.getInventory().getHelmet())) {
            p.getInventory().setHelmet(mp.savedHelmet);
        }
        mp.savedHelmet = null;
        p.setFallDistance(0f);
        p.sendActionBar(plugin.messages().bare("glider-land"));
    }

    // ---------------------------------------------------------------- eliminacje

    public void eliminate(Player victim, Player killer, boolean announce) {
        MatchPlayer mp = players.get(victim.getUniqueId());
        if (mp == null || !mp.alive) return;
        mp.alive = false;
        mp.onBus = false;
        mp.airborne = false;
        mp.gliding = false;
        mp.deathLocation = victim.getLocation().clone();
        plugin.combat().cancelAll(victim.getUniqueId());
        victim.removePotionEffect(PotionEffectType.SLOW_FALLING);

        String weapon = null;
        if (killer != null && !killer.equals(victim)) {
            MatchPlayer km = players.get(killer.getUniqueId());
            if (km != null) km.kills++;
            plugin.hype().addElimination(killer);
            weapon = plugin.combat().lastWeapon(victim.getUniqueId(), killer.getUniqueId());
        }
        if (announce) {
            if (killer != null && !killer.equals(victim)) {
                broadcast(plugin.messages().comp("elim-player", "victim", victim.getName(), "killer", killer.getName(),
                        "weapon", weapon == null ? "?" : Text.strip(weapon)));
            } else {
                broadcast(plugin.messages().comp("elim-env", "victim", victim.getName()));
            }
        }
        if (announce && teamHasAlive(mp.team)) {
            plugin.reboot().dropCard(victim, mp.deathLocation);
        }
        checkWin();
    }

    public boolean revive(Player owner, Location van) {
        MatchPlayer mp = players.get(owner.getUniqueId());
        if (mp == null || mp.alive || ending) return false;
        mp.alive = true;
        mp.airborne = true;
        mp.gliding = false;
        mp.onBus = false;
        owner.setGameMode(GameMode.SURVIVAL);
        for (PotionEffect e : new ArrayList<>(owner.getActivePotionEffects())) owner.removePotionEffect(e.getType());
        plugin.combat().applyProfile(owner);
        owner.getInventory().clear();
        giveLoadout(owner);
        Location spawn = van.clone().add(0.5, plugin.getConfig().getDouble("reboot.spawn-height", 80), 0.5);
        owner.teleport(spawn);
        owner.setFallDistance(0f);
        return true;
    }

    private void checkWin() {
        if (state == State.IDLE || ending) return;
        Set<Integer> alive = new HashSet<>();
        for (MatchPlayer mp : players.values()) if (mp.alive) alive.add(mp.team);
        boolean over = teamCount > 1 ? alive.size() <= 1 : alive.isEmpty();
        if (!over) return;
        if (alive.isEmpty()) {
            ending = true;
            Bukkit.getScheduler().runTaskLater(plugin, this::end, 60L);
            return;
        }
        win(alive.iterator().next());
    }

    private void win(int team) {
        ending = true;
        List<String> names = new ArrayList<>();
        for (MatchPlayer mp : players.values()) {
            if (mp.team != team || !mp.alive) continue;
            Player p = Bukkit.getPlayer(mp.id);
            if (p == null) continue;
            names.add(p.getName());
            plugin.hype().addVictory(p);
            p.showTitle(Title.title(plugin.messages().bare("victory-title"), plugin.messages().bare("victory-subtitle"),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(6), Duration.ofSeconds(1))));
            p.playSound(p.getLocation(), "ui.toast.challenge_complete", SoundCategory.MASTER, 1f, 1f);
            Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
            var meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().withColor(Color.ORANGE, Color.YELLOW).with(FireworkEffect.Type.STAR).build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        }
        broadcast(plugin.messages().comp("victory-broadcast", "players", String.join(", ", names)));
        plugin.playerStore().markDirty();
        long delay = plugin.getConfig().getLong("match.victory-delay-seconds", 12) * 20L;
        Bukkit.getScheduler().runTaskLater(plugin, this::end, delay);
    }

    public void onPlayerQuit(Player p) {
        MatchPlayer mp = players.get(p.getUniqueId());
        if (mp == null || !mp.alive) return;
        for (ItemStack s : p.getInventory().getContents()) {
            if (s != null && !plugin.locker().isCosmetic(s)) p.getWorld().dropItemNaturally(p.getLocation(), s);
        }
        p.getInventory().clear();
        eliminate(p, null, true);
        plugin.combat().resetProfile(p);
    }

    // ---------------------------------------------------------------- koniec

    public void end() {
        if (state == State.IDLE) return;
        if (gliderTask != null) gliderTask.cancel();
        if (timeoutTask != null) timeoutTask.cancel();
        gliderTask = null;
        timeoutTask = null;
        if (bus != null) bus.stop();
        bus = null;
        if (storm != null) storm.stop();
        storm = null;
        plugin.reboot().clearAll();
        Location lobby = plugin.arena().get(ArenaData.LOBBY);
        for (MatchPlayer mp : players.values()) {
            Player p = Bukkit.getPlayer(mp.id);
            if (p == null || !p.isOnline()) continue;
            if (p.getVehicle() != null) p.leaveVehicle();
            for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
            p.getInventory().clear();
            p.setGameMode(Bukkit.getDefaultGameMode());
            plugin.combat().resetProfile(p);
            p.setHealth(Math.min(20.0, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
            p.setFoodLevel(20);
            p.setFireTicks(0);
            p.setFallDistance(0f);
            if (lobby != null) p.teleport(lobby);
        }
        if (world != null && oldImmediateRespawn != null) {
            world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, oldImmediateRespawn);
        }
        plugin.arena().restoreChests();
        players.clear();
        world = null;
        state = State.IDLE;
        ending = false;
        plugin.playerStore().save();
    }

    public void shutdown() {
        end();
    }
}
