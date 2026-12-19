package pl.fortnitemc.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.FortniteMC;

import java.lang.reflect.Method;

/** Integracja z API ItemsAdder (CustomStack, FontImageWrapper) przez refleksje. */
public final class ItemsAdderHook {
    private final FortniteMC plugin;
    private Method getInstance;
    private Method getItemStack;
    private Method replaceWithPlayer;
    private Method replaceNoPlayer;
    private boolean ready;

    public ItemsAdderHook(FortniteMC plugin) {
        this.plugin = plugin;
        if (!Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")) {
            plugin.getLogger().info("ItemsAdder nie znaleziony - uzywam materialow zastepczych.");
            return;
        }
        try {
            Class<?> stack = Class.forName("dev.lone.itemsadder.api.CustomStack");
            getInstance = stack.getMethod("getInstance", String.class);
            getItemStack = stack.getMethod("getItemStack");
            ready = true;
            plugin.getLogger().info("Polaczono z ItemsAdder.");
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("Nie udalo sie zaladowac API ItemsAdder: " + ex.getMessage());
        }
        try {
            Class<?> wrapper = Class.forName("dev.lone.itemsadder.api.FontImages.FontImageWrapper");
            try {
                replaceWithPlayer = wrapper.getMethod("replaceFontImages", Player.class, String.class);
            } catch (NoSuchMethodException ignored) {
                // brak wariantu z graczem
            }
            try {
                replaceNoPlayer = wrapper.getMethod("replaceFontImages", String.class);
            } catch (NoSuchMethodException ignored) {
                // brak wariantu bez gracza
            }
        } catch (ClassNotFoundException ignored) {
            // brak FontImages
        }
    }

    public boolean isReady() {
        return ready;
    }

    /** Zwraca kopie przedmiotu ItemsAdder lub null. */
    public ItemStack stack(String id) {
        if (!ready || id == null || id.isBlank()) return null;
        try {
            Object cs = getInstance.invoke(null, id);
            if (cs == null) return null;
            ItemStack is = (ItemStack) getItemStack.invoke(cs);
            return is == null ? null : is.clone();
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    public boolean canReplaceFonts() {
        return replaceWithPlayer != null || replaceNoPlayer != null;
    }

    public String replaceFonts(Player p, String text) {
        try {
            Object r = null;
            if (replaceWithPlayer != null) r = replaceWithPlayer.invoke(null, p, text);
            else if (replaceNoPlayer != null) r = replaceNoPlayer.invoke(null, text);
            return r instanceof String s ? s : text;
        } catch (ReflectiveOperationException ex) {
            return text;
        }
    }
}
