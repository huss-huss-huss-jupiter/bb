package pl.fortnitemc.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.fortnitemc.FortniteMC;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Integracja z API SkinsRestorer v15 (przez refleksje). */
public final class SkinsRestorerHook {
    public record SkinTexture(String value, String signature) {
    }

    private final FortniteMC plugin;
    private final Map<String, SkinTexture> cache = new ConcurrentHashMap<>();

    public SkinsRestorerHook(FortniteMC plugin) {
        this.plugin = plugin;
    }

    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer");
    }

    private Object api() throws Exception {
        Class<?> provider = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider");
        return provider.getMethod("get").invoke(null);
    }

    private Object findIdentifier(Object api, String skinName) throws Exception {
        Object storage = Reflect.call(api, "getSkinStorage");
        Object result = Reflect.call(storage, "findOrCreateSkinData", skinName);
        if (result instanceof Optional<?> opt && opt.isPresent()) {
            return Reflect.call(opt.get(), "getIdentifier");
        }
        return null;
    }

    /** Pobiera teksture skina (asynchronicznie); callback na watku glownym, null przy bledzie. */
    public void resolveTexture(String skinName, Consumer<SkinTexture> callback) {
        SkinTexture cached = cache.get(skinName);
        if (cached != null) {
            callback.accept(cached);
            return;
        }
        if (!isAvailable()) {
            callback.accept(null);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            SkinTexture tex = null;
            try {
                Object api = api();
                Object id = findIdentifier(api, skinName);
                if (id != null) {
                    Object storage = Reflect.call(api, "getSkinStorage");
                    Object data = Reflect.call(storage, "getSkinDataByIdentifier", id);
                    if (data instanceof Optional<?> op && op.isPresent()) {
                        Object prop = op.get();
                        String value = (String) Reflect.call(prop, "getValue");
                        String sig = (String) Reflect.call(prop, "getSignature");
                        tex = new SkinTexture(value, sig);
                        cache.put(skinName, tex);
                    }
                }
            } catch (Exception ex) {
                plugin.getLogger().fine("SkinsRestorer: nie udalo sie pobrac skina " + skinName + ": " + ex);
            }
            final SkinTexture result = tex;
            Bukkit.getScheduler().runTask(plugin, () -> callback.accept(result));
        });
    }

    /** Nakada skin na gracza (zapis w SkinsRestorer + natychmiastowe odswiezenie). */
    public void apply(Player player, String skinName, Consumer<Boolean> done) {
        if (!isAvailable()) {
            done.accept(false);
            return;
        }
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Object identifier = null;
            try {
                identifier = findIdentifier(api(), skinName);
            } catch (Exception ex) {
                plugin.getLogger().warning("SkinsRestorer: " + ex);
            }
            final Object id = identifier;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (id == null || !player.isOnline()) {
                    done.accept(false);
                    return;
                }
                try {
                    Object api = api();
                    Object ps = Reflect.call(api, "getPlayerStorage");
                    Reflect.call(ps, "setSkinIdOfPlayer", uuid, id);
                    Object applier = Reflect.call(api, "getSkinApplier", Player.class);
                    Reflect.call(applier, "applySkin", player);
                    done.accept(true);
                } catch (Exception ex) {
                    plugin.getLogger().warning("SkinsRestorer apply: " + ex);
                    done.accept(false);
                }
            });
        });
    }
}
