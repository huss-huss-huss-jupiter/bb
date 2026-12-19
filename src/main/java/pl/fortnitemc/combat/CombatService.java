package pl.fortnitemc.combat;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import pl.fortnitemc.FortniteMC;
import pl.fortnitemc.item.AmmoDef;
import pl.fortnitemc.item.HealDef;
import pl.fortnitemc.item.WeaponDef;
import pl.fortnitemc.match.MatchManager;
import pl.fortnitemc.util.Keys;
import pl.fortnitemc.util.Text;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Profil walki (HP/tarcza), strzelanie (raycast / pocisk), przeladowanie i leczenie. */
public final class CombatService {
    private record Hit(String weapon, UUID shooter, long time) {
    }

    private final FortniteMC plugin;
    private final Map<UUID, Long> nextShot = new HashMap<>();
    private final Map<UUID, BukkitTask> reloading = new HashMap<>();
    private final Map<UUID, BukkitTask> healing = new HashMap<>();
    private final Map<UUID, Hit> lastHit = new HashMap<>();

    public CombatService(FortniteMC plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- profil

    public void applyProfile(Player p) {
        double hp = plugin.getConfig().getDouble("combat.max-health", 100);
        double sh = plugin.getConfig().getDouble("combat.max-shield", 100);
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh != null) mh.setBaseValue(hp);
        AttributeInstance ma = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (ma != null) ma.setBaseValue(sh);
        p.setHealthScale(20.0);
        p.setHealthScaled(true);
        p.setHealth(Math.min(hp, mh == null ? 20 : mh.getValue()));
        p.setAbsorptionAmount(0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
    }

    public void resetProfile(Player p) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh != null) {
            mh.setBaseValue(mh.getDefaultValue());
            if (p.getHealth() > mh.getValue()) p.setHealth(mh.getValue());
        }
        AttributeInstance ma = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (ma != null) ma.setBaseValue(ma.getDefaultValue());
        p.setHealthScaled(false);
        p.setAbsorptionAmount(0);
    }

    public boolean hasProfile(Player p) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        return mh != null && mh.getBaseValue() != mh.getDefaultValue();
    }

    public boolean canFight(Player p) {
        if (p.getGameMode() == GameMode.SPECTATOR || p.isDead()) return false;
        return plugin.match().isAlive(p) || plugin.islands().isPlayWorld(p.getWorld());
    }

    // ---------------------------------------------------------------- amunicja

    public int countAmmo(Player p, String ammoKey) {
        int n = 0;
        for (ItemStack s : p.getInventory().getContents()) {
            if (s != null && ammoKey.equals(plugin.items().keyOf(s))) n += s.getAmount();
        }
        return n;
    }

    private int removeAmmo(Player p, String ammoKey, int amount) {
        int left = amount;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s == null || !ammoKey.equals(plugin.items().keyOf(s))) continue;
            int take = Math.min(left, s.getAmount());
            left -= take;
            if (take >= s.getAmount()) inv.setItem(i, null);
            else s.setAmount(s.getAmount() - take);
        }
        return amount - left;
    }

    public void showWeaponBar(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        WeaponDef w = plugin.items().weaponOf(hand);
        if (w == null) return;
        int mag = plugin.items().mag(hand);
        p.sendActionBar(Text.c(w.rarity().legacy() + w.name() + " &f" + mag + "&7/&f" + w.magazine()
                + " &8| &e" + countAmmo(p, w.ammo())));
    }

    // ---------------------------------------------------------------- strzelanie

    public void tryFire(Player p, ItemStack stack, WeaponDef w) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long next = nextShot.get(id);
        if (next != null && now < next) return;
        if (reloading.containsKey(id)) return;
        int mag = plugin.items().mag(stack);
        if (mag <= 0) {
            nextShot.put(id, now + 300);
            if (!startReload(p, w)) {
                p.sendActionBar(plugin.messages().bare("combat-no-ammo"));
                p.playSound(p.getLocation(), "block.dispenser.fail", SoundCategory.PLAYERS, 0.6f, 1.4f);
            }
            return;
        }
        nextShot.put(id, now + w.fireDelay() * 50L);
        plugin.items().setMag(stack, mag - 1);
        p.getInventory().setItemInMainHand(stack);

        p.getWorld().playSound(p.getLocation(), w.sound(), SoundCategory.PLAYERS, 1.3f, 1.0f);
        if (w.projectile()) shootProjectile(p, w);
        else shootHitscan(p, w);
        showWeaponBar(p);
    }

    private Vector spread(Vector dir, double degrees) {
        Vector d = dir.clone().normalize();
        if (degrees <= 0) return d;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector up = Math.abs(d.getY()) > 0.99 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector right = d.clone().crossProduct(up).normalize();
        Vector realUp = right.clone().crossProduct(d).normalize();
        double angle = r.nextDouble() * Math.PI * 2;
        double radius = Math.tan(Math.toRadians(degrees)) * Math.sqrt(r.nextDouble());
        return d.add(right.multiply(Math.cos(angle) * radius)).add(realUp.multiply(Math.sin(angle) * radius)).normalize();
    }

    private boolean validTarget(Player shooter, Entity e) {
        if (e.equals(shooter)) return false;
        if (!(e instanceof LivingEntity le) || e instanceof ArmorStand || le.isDead() || !le.isValid()) return false;
        if (e instanceof Player t) {
            if (t.hasMetadata("NPC")) return false;
            if (t.getGameMode() == GameMode.SPECTATOR || t.getGameMode() == GameMode.CREATIVE) return false;
            MatchManager mm = plugin.match();
            if (mm.isParticipant(shooter)) {
                return mm.isAlive(t) && !mm.isOnBus(t.getUniqueId())
                        && (plugin.getConfig().getBoolean("match.friendly-fire", false)
                        || !mm.sameTeam(shooter.getUniqueId(), t.getUniqueId()));
            }
            return plugin.islands().isPlayWorld(shooter.getWorld()) && t.getWorld().equals(shooter.getWorld());
        }
        return true;
    }

    private void shootHitscan(Player p, WeaponDef w) {
        World world = p.getWorld();
        Location eye = p.getEyeLocation();
        for (int i = 0; i < w.pellets(); i++) {
            Vector dir = spread(eye.getDirection(), w.spread());
            RayTraceResult r = world.rayTrace(eye, dir, w.range(), FluidCollisionMode.NEVER, true, 0.12,
                    ent -> validTarget(p, ent));
            Vector endVec = r == null ? eye.toVector().add(dir.clone().multiply(w.range())) : r.getHitPosition();
            trail(world, eye.toVector().add(dir.clone().multiply(1.0)).subtract(new Vector(0, 0.15, 0)), endVec, w);
            if (r == null) continue;
            if (r.getHitEntity() instanceof LivingEntity target) {
                boolean head = r.getHitPosition().getY() >= target.getEyeLocation().getY() - 0.2;
                double dmg = w.damage() * (head ? w.headshotMultiplier() : 1.0);
                damage(p, target, dmg, head, w.name());
                world.spawnParticle(Particle.CRIT, r.getHitPosition().toLocation(world), 6, 0.1, 0.1, 0.1, 0.2);
            } else if (r.getHitBlock() != null) {
                world.spawnParticle(Particle.CRIT, r.getHitPosition().toLocation(world), 3, 0.05, 0.05, 0.05, 0.1);
            }
        }
    }

    private void trail(World world, Vector from, Vector to, WeaponDef w) {
        Vector delta = to.clone().subtract(from);
        double len = delta.length();
        if (len < 0.5) return;
        double step = Math.max(1.0, len / 30.0);
        Vector dir = delta.normalize();
        Particle.DustOptions dust = new Particle.DustOptions(w.rarity().particleColor(), 0.7f);
        for (double d = 0; d < len; d += step) {
            Vector pos = from.clone().add(dir.clone().multiply(d));
            world.spawnParticle(Particle.DUST, pos.getX(), pos.getY(), pos.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    private void damage(Player shooter, LivingEntity target, double amount, boolean head, String weaponName) {
        target.setNoDamageTicks(0);
        target.damage(amount, shooter);
        if (target instanceof Player victim) {
            lastHit.put(victim.getUniqueId(), new Hit(weaponName, shooter.getUniqueId(), System.currentTimeMillis()));
        }
        shooter.playSound(shooter.getLocation(), "entity.arrow.hit_player", SoundCategory.PLAYERS, 0.7f, head ? 1.7f : 1.2f);
    }

    /** Nazwa broni, ktora ostatnio trafila ofiare (do 15 s) wystrzelona przez danego gracza. */
    public String lastWeapon(UUID victim, UUID killer) {
        Hit h = lastHit.get(victim);
        if (h == null || !h.shooter().equals(killer) || System.currentTimeMillis() - h.time() > 15000) return null;
        return h.weapon();
    }

    private void shootProjectile(Player p, WeaponDef w) {
        Vector dir = spread(p.getEyeLocation().getDirection(), w.spread());
        Snowball sb = p.launchProjectile(Snowball.class, dir.multiply(w.projectileSpeed()));
        sb.setItem(plugin.items().baseStack(w.iaId(), w.fallback()));
        sb.setGravity(false);
        sb.getPersistentDataContainer().set(Keys.PROJECTILE, PersistentDataType.STRING, w.key());
        int maxTicks = (int) Math.max(10, w.range() / Math.max(0.5, w.projectileSpeed()));
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!sb.isValid() || sb.isDead()) {
                    cancel();
                    return;
                }
                sb.getWorld().spawnParticle(Particle.CLOUD, sb.getLocation(), 2, 0.05, 0.05, 0.05, 0.0);
                if (++ticks > maxTicks) {
                    sb.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    public void handleProjectileHit(ProjectileHitEvent e) {
        Projectile pr = e.getEntity();
        String key = pr.getPersistentDataContainer().get(Keys.PROJECTILE, PersistentDataType.STRING);
        if (key == null) return;
        WeaponDef w = plugin.items().weapon(key);
        pr.remove();
        if (w == null || !(pr.getShooter() instanceof Player shooter)) return;
        Location at = e.getHitEntity() != null ? e.getHitEntity().getLocation().add(0, 1, 0) : pr.getLocation();
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        world.spawnParticle(Particle.EXPLOSION, at, 20, w.splashRadius() / 3, w.splashRadius() / 3, w.splashRadius() / 3, 0.1);
        world.playSound(at, "entity.generic.explode", SoundCategory.PLAYERS, 3f, 0.9f);
        double radius = Math.max(1.0, w.splashRadius());
        for (LivingEntity le : world.getNearbyLivingEntities(at, radius)) {
            boolean self = le.equals(shooter);
            if (!self && !validTarget(shooter, le)) continue;
            double dist = le.getLocation().add(0, 1, 0).distance(at);
            double factor = Math.max(0.2, 1.0 - dist / radius);
            double dmg = w.damage() * factor * (self ? 0.5 : 1.0);
            if (self) {
                if (plugin.match().isParticipant(shooter) || plugin.islands().isPlayWorld(shooter.getWorld())) {
                    le.setNoDamageTicks(0);
                    le.damage(dmg);
                }
            } else {
                damage(shooter, le, dmg, false, w.name());
            }
        }
    }

    // ---------------------------------------------------------------- przeladowanie

    public boolean startReload(Player p, WeaponDef w) {
        UUID id = p.getUniqueId();
        if (reloading.containsKey(id)) return true;
        ItemStack hand = p.getInventory().getItemInMainHand();
        int mag = plugin.items().mag(hand);
        if (mag >= w.magazine()) return false;
        if (countAmmo(p, w.ammo()) <= 0) return false;
        int slot = p.getInventory().getHeldItemSlot();
        p.getWorld().playSound(p.getLocation(), "block.iron_door.open", SoundCategory.PLAYERS, 0.8f, 1.6f);
        BukkitTask task = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                Player pl = Bukkit.getPlayer(id);
                if (pl == null || !pl.isOnline() || pl.isDead() || pl.getInventory().getHeldItemSlot() != slot) {
                    cancelReload(id);
                    return;
                }
                elapsed += 2;
                pl.sendActionBar(plugin.messages().bare("combat-reloading").append(Text.c(" " + bar(elapsed, w.reloadTicks()))));
                if (elapsed < w.reloadTicks()) return;
                ItemStack cur = pl.getInventory().getItem(slot);
                if (cur != null && w.key().equals(plugin.items().keyOf(cur))) {
                    int have = plugin.items().mag(cur);
                    int taken = removeAmmo(pl, w.ammo(), w.magazine() - have);
                    plugin.items().setMag(cur, have + taken);
                    pl.getInventory().setItem(slot, cur);
                    pl.playSound(pl.getLocation(), "block.iron_door.close", SoundCategory.PLAYERS, 0.8f, 1.8f);
                }
                cancelReload(id);
                showWeaponBar(pl);
            }
        }.runTaskTimer(plugin, 2L, 2L);
        reloading.put(id, task);
        return true;
    }

    public void cancelReload(UUID id) {
        BukkitTask t = reloading.remove(id);
        if (t != null) t.cancel();
    }

    private static String bar(int cur, int max) {
        int total = 12;
        int filled = Math.min(total, (int) Math.round(total * (cur / (double) Math.max(1, max))));
        return "&a" + "|".repeat(filled) + "&8" + "|".repeat(total - filled);
    }

    // ---------------------------------------------------------------- leczenie

    public void startHeal(Player p, HealDef h) {
        UUID id = p.getUniqueId();
        if (healing.containsKey(id)) return;
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance ma = p.getAttribute(Attribute.MAX_ABSORPTION);
        double maxHp = mh == null ? 20 : mh.getValue();
        double maxSh = ma == null ? 0 : ma.getValue();
        boolean needHp = h.heal() > 0 && p.getHealth() < Math.min(h.healCap(), maxHp);
        boolean needSh = h.shield() > 0 && p.getAbsorptionAmount() < Math.min(h.shieldCap(), maxSh);
        if (!needHp && !needSh) {
            p.sendActionBar(plugin.messages().bare("heal-full"));
            return;
        }
        int slot = p.getInventory().getHeldItemSlot();
        cancelReload(id);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, h.useTicks() + 10, 0, false, false, false));
        BukkitTask task = new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                Player pl = Bukkit.getPlayer(id);
                if (pl == null || !pl.isOnline() || pl.isDead() || pl.getInventory().getHeldItemSlot() != slot
                        || !h.key().equals(plugin.items().keyOf(pl.getInventory().getItem(slot)))) {
                    cancelHeal(id);
                    return;
                }
                elapsed += 2;
                pl.sendActionBar(Text.c(h.rarity().legacy() + h.name() + " ").append(Text.c(bar(elapsed, h.useTicks()))));
                if (elapsed % 10 == 0) pl.playSound(pl.getLocation(), "entity.generic.drink", SoundCategory.PLAYERS, 0.4f, 1.2f);
                if (elapsed < h.useTicks()) return;
                ItemStack cur = pl.getInventory().getItem(slot);
                if (cur != null) {
                    if (cur.getAmount() <= 1) pl.getInventory().setItem(slot, null);
                    else cur.setAmount(cur.getAmount() - 1);
                }
                AttributeInstance a1 = pl.getAttribute(Attribute.MAX_HEALTH);
                AttributeInstance a2 = pl.getAttribute(Attribute.MAX_ABSORPTION);
                double mxHp = a1 == null ? 20 : a1.getValue();
                double mxSh = a2 == null ? 0 : a2.getValue();
                if (h.heal() > 0) {
                    double target = Math.min(h.healCap(), pl.getHealth() + h.heal());
                    pl.setHealth(Math.min(mxHp, Math.max(pl.getHealth(), target)));
                }
                if (h.shield() > 0) {
                    double target = Math.min(h.shieldCap(), pl.getAbsorptionAmount() + h.shield());
                    pl.setAbsorptionAmount(Math.min(mxSh, Math.max(pl.getAbsorptionAmount(), target)));
                }
                pl.playSound(pl.getLocation(), "entity.player.levelup", SoundCategory.PLAYERS, 0.6f, 1.6f);
                pl.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, pl.getLocation().add(0, 1, 0), 12, 0.4, 0.6, 0.4, 0);
                cancelHeal(id);
            }
        }.runTaskTimer(plugin, 2L, 2L);
        healing.put(id, task);
    }

    public void cancelHeal(UUID id) {
        BukkitTask t = healing.remove(id);
        if (t != null) {
            t.cancel();
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    public boolean isHealing(UUID id) {
        return healing.containsKey(id);
    }

    public void cancelAll(UUID id) {
        cancelReload(id);
        cancelHeal(id);
    }

    public void purge(UUID id) {
        cancelAll(id);
        nextShot.remove(id);
        lastHit.remove(id);
    }
}
