package pl.fortnitemc.loot;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.*;

import java.util.*;

/** Losowanie lupu ze skrzyn wg rzadkosci Fortnite. */
public final class LootService {
    private final FortniteMC plugin;
    private final Random rnd = new Random();

    public LootService(FortniteMC plugin) {
        this.plugin = plugin;
    }

    public List<ItemStack> roll() {
        FileConfiguration c = plugin.getConfig();
        ItemRegistry items = plugin.items();
        int min = Math.max(1, c.getInt("chests.items-min", 3));
        int max = Math.max(min, c.getInt("chests.items-max", 5));
        int n = min + rnd.nextInt(max - min + 1);
        double ww = c.getDouble("chests.category-weights.weapon", 50);
        double wh = c.getDouble("chests.category-weights.heal", 30);
        double wa = c.getDouble("chests.category-weights.ammo", 20);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double r = rnd.nextDouble() * (ww + wh + wa);
            if (r < ww) {
                WeaponDef w = pickWeapon();
                if (w != null) {
                    out.add(items.create(w.key()));
                    AmmoDef a = items.ammo(w.ammo());
                    if (a != null) out.add(items.createAmmo(a.key(), a.pickupAmount()));
                }
            } else if (r < ww + wh) {
                HealDef h = pickHeal();
                if (h != null) out.add(items.create(h.key()));
            } else {
                List<AmmoDef> list = new ArrayList<>(items.ammoDefs());
                if (!list.isEmpty()) {
                    AmmoDef a = list.get(rnd.nextInt(list.size()));
                    out.add(items.createAmmo(a.key(), a.pickupAmount()));
                }
            }
        }
        out.removeIf(Objects::isNull);
        return out;
    }

    private Rarity pickRarity(Set<Rarity> available) {
        if (available.isEmpty()) return null;
        double total = 0;
        Map<Rarity, Double> weights = new EnumMap<>(Rarity.class);
        for (Rarity r : available) {
            double w = plugin.getConfig().getDouble("chests.rarity-weights." + r.name(), 10);
            weights.put(r, w);
            total += w;
        }
        double roll = rnd.nextDouble() * total;
        for (Map.Entry<Rarity, Double> e : weights.entrySet()) {
            roll -= e.getValue();
            if (roll <= 0) return e.getKey();
        }
        return available.iterator().next();
    }

    private WeaponDef pickWeapon() {
        Set<Rarity> have = EnumSet.noneOf(Rarity.class);
        for (WeaponDef w : plugin.items().weapons()) have.add(w.rarity());
        Rarity r = pickRarity(have);
        if (r == null) return null;
        List<WeaponDef> pool = new ArrayList<>();
        for (WeaponDef w : plugin.items().weapons()) if (w.rarity() == r) pool.add(w);
        int total = pool.stream().mapToInt(WeaponDef::weight).sum();
        int roll = rnd.nextInt(Math.max(1, total));
        for (WeaponDef w : pool) {
            roll -= w.weight();
            if (roll < 0) return w;
        }
        return pool.get(0);
    }

    private HealDef pickHeal() {
        Set<Rarity> have = EnumSet.noneOf(Rarity.class);
        for (HealDef h : plugin.items().heals()) have.add(h.rarity());
        Rarity r = pickRarity(have);
        if (r == null) return null;
        List<HealDef> pool = new ArrayList<>();
        for (HealDef h : plugin.items().heals()) if (h.rarity() == r) pool.add(h);
        int total = pool.stream().mapToInt(HealDef::weight).sum();
        int roll = rnd.nextInt(Math.max(1, total));
        for (HealDef h : pool) {
            roll -= h.weight();
            if (roll < 0) return h;
        }
        return pool.get(0);
    }
}
