package pl.fortnitemc.locker;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.MemoryNPCDataStore;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import net.citizensnpcs.api.trait.trait.Equipment;
import net.citizensnpcs.trait.SkinTrait;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import pl.fortnitemc.hook.SkinsRestorerHook;

/** NPC gracza oparty na Citizens API (nietrwaly rejestr - znika przy restarcie). */
public final class CitizensLockerNpc implements LockerNpc {
    private static NPCRegistry registry;

    private final NPC npc;
    private Location base;

    private static synchronized NPCRegistry registry() {
        if (registry == null) {
            registry = CitizensAPI.createNamedNPCRegistry("fortnitemc", new MemoryNPCDataStore());
        }
        return registry;
    }

    public CitizensLockerNpc(String name) {
        this.npc = registry().createNPC(EntityType.PLAYER, name);
        this.npc.data().setPersistent(NPC.Metadata.NAMEPLATE_VISIBLE, false);
        this.npc.setProtected(true);
    }

    @Override
    public void spawn(Location loc) {
        base = loc.clone();
        npc.spawn(loc);
    }

    @Override
    public void setSkin(String skinId, String skinName, SkinsRestorerHook.SkinTexture tex) {
        SkinTrait st = npc.getOrAddTrait(SkinTrait.class);
        if (tex != null && tex.value() != null && tex.signature() != null && !tex.signature().isBlank()) {
            st.setSkinPersistent("fnmc_" + skinId, tex.signature(), tex.value());
        } else {
            st.setSkinName(skinName);
        }
    }

    @Override
    public void setHand(ItemStack item) {
        npc.getOrAddTrait(Equipment.class).set(Equipment.EquipmentSlot.HAND, item);
    }

    @Override
    public void setHead(ItemStack item) {
        npc.getOrAddTrait(Equipment.class).set(Equipment.EquipmentSlot.HELMET, item);
    }

    @Override
    public void rotate(float yaw) {
        if (!npc.isSpawned() || base == null) return;
        Location l = base.clone();
        l.setYaw(yaw);
        l.setPitch(0f);
        npc.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    @Override
    public Entity entity() {
        return npc.getEntity();
    }

    @Override
    public void destroy() {
        try {
            npc.destroy();
        } catch (RuntimeException ignored) {
            // juz usuniety
        }
    }
}
