package pl.fortnitemc.item;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.util.Keys;
import pl.fortnitemc.util.Text;

import java.util.*;

/** Definicje broni, leczenia i amunicji z config.yml + tworzenie przedmiotow (ItemsAdder lub fallback). */
public final class ItemRegistry {
    private final FortniteMC plugin;
    private final Map<String, WeaponDef> weapons = new LinkedHashMap<>();
    private final Map<String, HealDef> heals = new LinkedHashMap<>();
    private final Map<String, AmmoDef> ammo = new LinkedHashMap<>();

    public ItemRegistry(FortniteMC plugin) {
        this.plugin = plugin;
        reload();
    }

    public static Material mat(String name, Material def) {
        if (name == null) return def;
        Material m = Material.matchMaterial(name);
        return m == null ? def : m;
    }

    public void reload() {
        weapons.clear();
        heals.clear();
        ammo.clear();
        ConfigurationSection ws = plugin.getConfig().getConfigurationSection("weapons");
        if (ws != null) {
            for (String k : ws.getKeys(false)) {
                ConfigurationSection s = ws.getConfigurationSection(k);
                if (s == null) continue;
                weapons.put(k, new WeaponDef(k, s.getString("ia-id", ""), mat(s.getString("fallback-material"), Material.IRON_HOE),
                        s.getString("name", k), Rarity.parse(s.getString("rarity"), Rarity.COMMON),
                        "PROJECTILE".equalsIgnoreCase(s.getString("mode", "HITSCAN")),
                        s.getDouble("damage", 20), s.getDouble("headshot-multiplier", 1.5), s.getDouble("range", 80),
                        Math.max(1, s.getInt("fire-delay-ticks", 5)), Math.max(1, s.getInt("pellets", 1)),
                        s.getDouble("spread", 1.0), Math.max(1, s.getInt("magazine", 10)), s.getInt("reload-ticks", 40),
                        s.getString("ammo", "ammo_light"), s.getString("sound", "entity.firework_rocket.blast"),
                        s.getDouble("projectile-speed", 2.5), s.getDouble("splash-radius", 0),
                        Math.max(1, s.getInt("loot-weight", 10))));
            }
        }
        ConfigurationSection hs = plugin.getConfig().getConfigurationSection("healing");
        if (hs != null) {
            for (String k : hs.getKeys(false)) {
                ConfigurationSection s = hs.getConfigurationSection(k);
                if (s == null) continue;
                heals.put(k, new HealDef(k, s.getString("ia-id", ""), mat(s.getString("fallback-material"), Material.PAPER),
                        s.getString("name", k), Rarity.parse(s.getString("rarity"), Rarity.COMMON),
                        s.getDouble("heal", 0), s.getDouble("heal-cap", 100), s.getDouble("shield", 0),
                        s.getDouble("shield-cap", 100), Math.max(10, s.getInt("use-ticks", 80)),
                        Math.max(1, s.getInt("loot-weight", 10))));
            }
        }
        ConfigurationSection as = plugin.getConfig().getConfigurationSection("ammo");
        if (as != null) {
            for (String k : as.getKeys(false)) {
                ConfigurationSection s = as.getConfigurationSection(k);
                if (s == null) continue;
                ammo.put(k, new AmmoDef(k, s.getString("ia-id", ""), mat(s.getString("fallback-material"), Material.IRON_NUGGET),
                        s.getString("name", k), Math.max(1, s.getInt("pickup-amount", 30))));
            }
        }
    }

    public Collection<WeaponDef> weapons() {
        return weapons.values();
    }

    public Collection<HealDef> heals() {
        return heals.values();
    }

    public Collection<AmmoDef> ammoDefs() {
        return ammo.values();
    }

    public WeaponDef weapon(String key) {
        return key == null ? null : weapons.get(key);
    }

    public HealDef heal(String key) {
        return key == null ? null : heals.get(key);
    }

    public AmmoDef ammo(String key) {
        return key == null ? null : ammo.get(key);
    }

    /** Przedmiot z ItemsAdder, a gdy go brak - zwykly material zastepczy. */
    public ItemStack baseStack(String iaId, Material fallback) {
        ItemStack s = plugin.itemsAdder().stack(iaId);
        return s != null ? s : new ItemStack(fallback);
    }

    public String keyOf(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return null;
        return s.getItemMeta().getPersistentDataContainer().get(Keys.ITEM, PersistentDataType.STRING);
    }

    public WeaponDef weaponOf(ItemStack s) {
        return weapon(keyOf(s));
    }

    public HealDef healOf(ItemStack s) {
        return heal(keyOf(s));
    }

    public Rarity rarityOf(ItemStack s) {
        String k = keyOf(s);
        if (k == null) return null;
        WeaponDef w = weapons.get(k);
        if (w != null) return w.rarity();
        HealDef h = heals.get(k);
        return h != null ? h.rarity() : null;
    }

    public int mag(ItemStack s) {
        if (s == null || !s.hasItemMeta()) return 0;
        return s.getItemMeta().getPersistentDataContainer().getOrDefault(Keys.MAG, PersistentDataType.INTEGER, 0);
    }

    public void setMag(ItemStack s, int v) {
        ItemMeta m = s.getItemMeta();
        m.getPersistentDataContainer().set(Keys.MAG, PersistentDataType.INTEGER, v);
        s.setItemMeta(m);
    }

    public ItemStack create(String key) {
        WeaponDef w = weapons.get(key);
        if (w != null) return createWeapon(w);
        HealDef h = heals.get(key);
        if (h != null) return createHeal(h);
        AmmoDef a = ammo.get(key);
        if (a != null) return createAmmo(key, a.pickupAmount());
        return null;
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d);
    }

    private ItemStack createWeapon(WeaponDef w) {
        ItemStack s = baseStack(w.iaId(), w.fallback());
        ItemMeta m = s.getItemMeta();
        m.displayName(Text.item(w.rarity().legacy() + w.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(Text.item(w.rarity().legacy() + "&l" + w.rarity().display().toUpperCase(Locale.ROOT)));
        lore.add(Text.item("&7Obrazenia: &f" + fmt(w.damage()) + (w.pellets() > 1 ? " &7x &f" + w.pellets() : "")));
        lore.add(Text.item("&7Szybkostrzelnosc: &f" + fmt(20.0 / w.fireDelay()) + "/s"));
        lore.add(Text.item("&7Magazynek: &f" + w.magazine()));
        AmmoDef a = ammo.get(w.ammo());
        lore.add(Text.item("&7Amunicja: &f" + (a != null ? Text.strip(a.name()) : w.ammo())));
        lore.add(Text.item("&8PPM &7strzal  &8F &7przeladowanie"));
        m.lore(lore);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        m.getPersistentDataContainer().set(Keys.ITEM, PersistentDataType.STRING, w.key());
        m.getPersistentDataContainer().set(Keys.MAG, PersistentDataType.INTEGER, w.magazine());
        s.setItemMeta(m);
        return s;
    }

    private ItemStack createHeal(HealDef h) {
        ItemStack s = baseStack(h.iaId(), h.fallback());
        ItemMeta m = s.getItemMeta();
        m.displayName(Text.item(h.rarity().legacy() + h.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(Text.item(h.rarity().legacy() + "&l" + h.rarity().display().toUpperCase(Locale.ROOT)));
        if (h.heal() > 0) lore.add(Text.item("&7Leczenie: &c+" + fmt(h.heal()) + " HP &7(max " + fmt(h.healCap()) + ")"));
        if (h.shield() > 0) lore.add(Text.item("&7Tarcza: &b+" + fmt(h.shield()) + " &7(max " + fmt(h.shieldCap()) + ")"));
        lore.add(Text.item("&7Czas uzycia: &f" + fmt(h.useTicks() / 20.0) + "s"));
        m.lore(lore);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        m.getPersistentDataContainer().set(Keys.ITEM, PersistentDataType.STRING, h.key());
        s.setItemMeta(m);
        return s;
    }

    public ItemStack createAmmo(String key, int amount) {
        AmmoDef a = ammo.get(key);
        if (a == null) return null;
        ItemStack s = baseStack(a.iaId(), a.fallback());
        ItemMeta m = s.getItemMeta();
        m.displayName(Text.item("&f" + a.name()));
        m.getPersistentDataContainer().set(Keys.ITEM, PersistentDataType.STRING, a.key());
        s.setItemMeta(m);
        s.setAmount(Math.max(1, Math.min(amount, s.getMaxStackSize())));
        return s;
    }
}
