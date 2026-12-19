package pl.fortnitemc.locker;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.Messages;
import pl.fortnitemc.data.ArenaData;
import pl.fortnitemc.data.PlayerData;
import pl.fortnitemc.item.ItemRegistry;
import pl.fortnitemc.item.Rarity;
import pl.fortnitemc.util.Keys;
import pl.fortnitemc.util.Text;

import java.util.*;

/** Szafka 3D: kamera + obracajacy sie NPC na piedestale, sterowanie myszka / F / Shift. */
public final class LockerManager {
    private final FortniteMC plugin;
    private final Map<UUID, LockerSession> sessions = new HashMap<>();
    private final EnumMap<LockerCategory, List<Cosmetic>> catalog = new EnumMap<>(LockerCategory.class);

    public LockerManager(FortniteMC plugin) {
        this.plugin = plugin;
        reload();
    }

    // ---------------------------------------------------------------- katalog

    public void reload() {
        catalog.clear();
        for (LockerCategory cat : LockerCategory.values()) {
            List<Cosmetic> list = new ArrayList<>();
            ConfigurationSection s = plugin.getConfig().getConfigurationSection("locker." + cat.configKey());
            if (s != null) {
                for (String id : s.getKeys(false)) {
                    ConfigurationSection c = s.getConfigurationSection(id);
                    if (c == null) continue;
                    Material def = cat == LockerCategory.PICKAXES ? Material.IRON_PICKAXE : Material.FEATHER;
                    list.add(new Cosmetic(cat, id, c.getString("name", id), c.getString("skin-name", id),
                            c.getString("ia-id", ""), ItemRegistry.mat(c.getString("fallback-material"), def),
                            Rarity.parse(c.getString("rarity"), Rarity.COMMON)));
                }
            }
            catalog.put(cat, list);
        }
    }

    public List<Cosmetic> list(LockerCategory cat) {
        return catalog.getOrDefault(cat, List.of());
    }

    public Cosmetic selected(PlayerData d, LockerCategory cat) {
        List<Cosmetic> list = list(cat);
        if (list.isEmpty()) return null;
        String id = switch (cat) {
            case SKINS -> d.skin;
            case PICKAXES -> d.pickaxe;
            case GLIDERS -> d.glider;
        };
        for (Cosmetic c : list) {
            if (c.id().equals(id)) return c;
        }
        return list.get(0);
    }

    /** Przedmiot 3D (ItemsAdder lub fallback) oznaczony jako kosmetyk. */
    public ItemStack cosmeticItem(Cosmetic c) {
        if (c == null) return null;
        ItemStack s = plugin.items().baseStack(c.iaId(), c.fallback());
        ItemMeta m = s.getItemMeta();
        m.displayName(Text.item(c.name()));
        m.lore(List.of(Text.item(c.rarity().legacy() + "&l" + c.rarity().display().toUpperCase(Locale.ROOT))));
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        m.getPersistentDataContainer().set(Keys.COSMETIC, PersistentDataType.STRING, c.category().name() + ":" + c.id());
        s.setItemMeta(m);
        return s;
    }

    public boolean isGliderItem(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return false;
        String v = s.getItemMeta().getPersistentDataContainer().get(Keys.COSMETIC, PersistentDataType.STRING);
        return v != null && v.startsWith(LockerCategory.GLIDERS.name() + ":");
    }

    public boolean isCosmetic(ItemStack s) {
        return s != null && s.hasItemMeta()
                && s.getItemMeta().getPersistentDataContainer().has(Keys.COSMETIC, PersistentDataType.STRING);
    }

    // ---------------------------------------------------------------- sesje

    public boolean isInLocker(UUID id) {
        return sessions.containsKey(id);
    }

    LockerSession session(UUID id) {
        return sessions.get(id);
    }

    Collection<LockerSession> sessions() {
        return sessions.values();
    }

    public void open(Player p) {
        Messages m = plugin.messages();
        if (sessions.containsKey(p.getUniqueId())) {
            m.send(p, "locker-already");
            return;
        }
        if (plugin.match().isParticipant(p)) {
            m.send(p, "locker-in-match");
            return;
        }
        if (!NpcBackends.available()) {
            m.send(p, "locker-need-citizens");
            return;
        }
        ArenaData a = plugin.arena();
        Location cam = a.get(ArenaData.CAMERA);
        Location ped = a.get(ArenaData.PEDESTAL);
        Location lobby = a.get(ArenaData.LOBBY);
        if (cam == null || ped == null || lobby == null) {
            m.send(p, "locker-not-ready");
            return;
        }
        PlayerData data = plugin.playerStore().get(p);
        LockerSession s = new LockerSession(p, data);
        s.origin = p.getLocation().clone();
        s.walkSpeed = p.getWalkSpeed() <= 0f ? 0.2f : p.getWalkSpeed();
        s.flySpeed = p.getFlySpeed() <= 0f ? 0.1f : p.getFlySpeed();
        s.gameMode = p.getGameMode();
        s.allowFlight = p.getAllowFlight();
        s.flying = p.isFlying();
        s.invulnerable = p.isInvulnerable();
        for (LockerCategory cat : LockerCategory.values()) {
            List<Cosmetic> l = list(cat);
            s.index.put(cat, Math.max(0, l.indexOf(selected(data, cat))));
        }
        for (LockerCategory cat : LockerCategory.values()) {
            if (!list(cat).isEmpty()) {
                s.category = cat;
                break;
            }
        }
        sessions.put(p.getUniqueId(), s);
        try {
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(true);
            p.setFlying(true);
            p.setWalkSpeed(0f);
            p.setFlySpeed(0f);
            p.setInvulnerable(true);
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (!o.equals(p)) p.hidePlayer(plugin, o);
            }
            p.teleport(cam);
            s.npc = NpcBackends.create(p.getName());
            s.npc.spawn(ped);
            s.bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
            p.showBossBar(s.bar);
            refreshPreview(s, true);
            refreshBar(s);
            hideNpcFromOthers(s);
            double step = plugin.getConfig().getDouble("locker.rotation-step-degrees", 6.0);
            s.rotateTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                s.angle = (s.angle + step * 2) % 360;
                s.npc.rotate((float) (s.angle > 180 ? s.angle - 360 : s.angle));
            }, 2L, 2L);
            s.uiTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!p.isOnline()) return;
                sendActionBar(s);
                if (++s.uiTicks % 2 == 0) hideNpcFromOthers(s);
            }, 1L, 15L);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Blad otwierania szafki: " + ex);
            end(s, false);
            m.send(p, "locker-error", "error", String.valueOf(ex.getMessage()));
        }
    }

    private void hideNpcFromOthers(LockerSession s) {
        if (s.npc == null) return;
        Entity e = s.npc.entity();
        if (e == null) return;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.equals(s.player)) o.hideEntity(plugin, e);
        }
    }

    void onJoin(Player joiner) {
        for (LockerSession s : sessions.values()) {
            s.player.hidePlayer(plugin, joiner);
            if (s.npc != null && s.npc.entity() != null) joiner.hideEntity(plugin, s.npc.entity());
        }
    }

    private void sendActionBar(LockerSession s) {
        String raw = plugin.getConfig().getString("locker.actionbar.format", "");
        String text = plugin.getConfig().getString("locker.actionbar.plain", "");
        if (plugin.getConfig().getBoolean("locker.actionbar.use-font-images", true) && plugin.itemsAdder().canReplaceFonts()) {
            String replaced = plugin.itemsAdder().replaceFonts(s.player, raw);
            if (!replaced.equals(raw)) text = replaced;
        }
        s.player.sendActionBar(Text.c(text));
    }

    private Cosmetic current(LockerSession s, LockerCategory cat) {
        List<Cosmetic> l = list(cat);
        if (l.isEmpty()) return null;
        int i = Math.floorMod(s.index.getOrDefault(cat, 0), l.size());
        return l.get(i);
    }

    private void refreshBar(LockerSession s) {
        if (s.bar == null) return;
        Cosmetic c = current(s, s.category);
        int total = list(s.category).size();
        String catName = plugin.messages().raw("category-" + s.category.configKey());
        String name = c == null ? plugin.messages().raw("locker-empty") : c.name();
        s.bar.name(plugin.messages().bare("locker-bossbar", "category", catName, "name", name,
                "index", String.valueOf(c == null ? 0 : s.index.get(s.category) + 1), "total", String.valueOf(total)));
        if (c != null) s.bar.color(switch (c.rarity()) {
            case COMMON -> BossBar.Color.WHITE;
            case UNCOMMON -> BossBar.Color.GREEN;
            case RARE -> BossBar.Color.BLUE;
            case EPIC -> BossBar.Color.PURPLE;
            case LEGENDARY -> BossBar.Color.YELLOW;
        });
    }

    private void refreshPreview(LockerSession s, boolean skinChanged) {
        Cosmetic pick = current(s, LockerCategory.PICKAXES);
        Cosmetic glider = current(s, LockerCategory.GLIDERS);
        if (pick != null) s.npc.setHand(cosmeticItem(pick));
        if (glider != null) s.npc.setHead(cosmeticItem(glider));
        Cosmetic skin = current(s, LockerCategory.SKINS);
        if (skin != null && skinChanged) {
            final int token = ++s.skinToken;
            plugin.skins().resolveTexture(skin.skinName(), tex -> {
                if (token != s.skinToken || !sessions.containsKey(s.player.getUniqueId())) return;
                s.npc.setSkin(skin.id(), skin.skinName(), tex);
                Bukkit.getScheduler().runTaskLater(plugin, () -> hideNpcFromOthers(s), 3L);
            });
        }
    }

    // ---------------------------------------------------------------- sterowanie

    public void navigate(Player p, int delta) {
        LockerSession s = sessions.get(p.getUniqueId());
        if (s == null || !s.debounce()) return;
        List<Cosmetic> l = list(s.category);
        if (l.isEmpty()) return;
        s.index.put(s.category, Math.floorMod(s.index.get(s.category) + delta, l.size()));
        p.playSound(p.getLocation(), "ui.button.click", org.bukkit.SoundCategory.MASTER, 0.6f, 1.4f);
        refreshPreview(s, s.category == LockerCategory.SKINS);
        refreshBar(s);
    }

    public void switchCategory(Player p) {
        LockerSession s = sessions.get(p.getUniqueId());
        if (s == null || !s.debounce()) return;
        LockerCategory c = s.category;
        for (int i = 0; i < LockerCategory.values().length; i++) {
            c = c.next();
            if (!list(c).isEmpty()) break;
        }
        s.category = c;
        p.playSound(p.getLocation(), "ui.button.click", org.bukkit.SoundCategory.MASTER, 0.7f, 1.0f);
        refreshBar(s);
    }

    public void confirm(Player p) {
        LockerSession s = sessions.get(p.getUniqueId());
        if (s == null) return;
        PlayerData d = s.data;
        Cosmetic skin = current(s, LockerCategory.SKINS);
        Cosmetic pick = current(s, LockerCategory.PICKAXES);
        Cosmetic glider = current(s, LockerCategory.GLIDERS);
        if (pick != null) d.pickaxe = pick.id();
        if (glider != null) d.glider = glider.id();
        boolean skinChange = skin != null && !skin.id().equals(d.appliedSkin);
        if (skin != null) d.skin = skin.id();
        plugin.playerStore().markDirty();
        end(s, true);
        Messages m = plugin.messages();
        m.send(p, "locker-saved");
        if (skinChange) {
            m.send(p, "skin-applying");
            plugin.skins().apply(p, skin.skinName(), ok -> {
                if (ok) {
                    d.appliedSkin = skin.id();
                    plugin.playerStore().markDirty();
                    m.send(p, "skin-applied");
                } else {
                    m.send(p, "skin-failed");
                }
            });
        }
    }

    /** Wyjscie bez zapisu (np. rozlaczenie gracza). */
    public void close(Player p) {
        LockerSession s = sessions.get(p.getUniqueId());
        if (s != null) end(s, false);
    }

    public void shutdown() {
        for (LockerSession s : new ArrayList<>(sessions.values())) end(s, true);
    }

    private void end(LockerSession s, boolean toLobby) {
        Player p = s.player;
        sessions.remove(p.getUniqueId());
        if (s.rotateTask != null) s.rotateTask.cancel();
        if (s.uiTask != null) s.uiTask.cancel();
        if (s.npc != null) s.npc.destroy();
        if (s.bar != null) p.hideBossBar(s.bar);
        p.setFlySpeed(s.flySpeed);
        p.setWalkSpeed(s.walkSpeed);
        p.setFlying(false);
        p.setAllowFlight(s.allowFlight);
        if (s.allowFlight) p.setFlying(s.flying);
        p.setInvulnerable(s.invulnerable);
        p.setGameMode(s.gameMode);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.equals(p)) p.showPlayer(plugin, o);
        }
        p.sendActionBar(Component.empty());
        Location dest = null;
        if (toLobby) dest = plugin.arena().get(ArenaData.LOBBY);
        if (dest == null && toLobby) dest = s.origin;
        if (dest != null && p.isOnline()) p.teleport(dest);
    }
}
