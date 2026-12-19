package pl.fortnitemc.locker;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.hook.SkinsRestorerHook;

/** Abstrakcja osobistego NPC na piedestale (implementacja: Citizens). */
public interface LockerNpc {
    void spawn(Location loc);

    void setSkin(String skinId, String skinName, SkinsRestorerHook.SkinTexture texture);

    void setHand(ItemStack item);

    void setHead(ItemStack item);

    void rotate(float yaw);

    Entity entity();

    void destroy();
}
