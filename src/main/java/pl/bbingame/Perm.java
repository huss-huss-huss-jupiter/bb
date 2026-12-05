package pl.bbingame;

import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

/** Sprawdzanie uprawnień gracza / źródła komendy. OP (poziom 3+) i świat jednoosobowy = wszystko. */
public final class Perm {
    private Perm() {}

    public static boolean has(ServerPlayerEntity p, String node) {
        boolean admin = p.hasPermissionLevel(3) || (p.getServer() != null && p.getServer().isSingleplayer());
        return PermStore.has(p.getUuid(), admin, node);
    }

    public static boolean has(ServerCommandSource s, String node) {
        if (s.hasPermissionLevel(3)) return true;
        ServerPlayerEntity p = s.getPlayer();
        if (p == null) return true;
        return has(p, node);
    }
}
