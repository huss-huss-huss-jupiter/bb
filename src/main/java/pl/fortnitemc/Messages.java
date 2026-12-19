package pl.fortnitemc;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import pl.fortnitemc.util.Text;

public final class Messages {
    private final FortniteMC plugin;

    public Messages(FortniteMC plugin) {
        this.plugin = plugin;
    }

    public String raw(String key, String... kv) {
        String s = plugin.getConfig().getString("messages." + key);
        if (s == null) s = "&c[brak wiadomosci: " + key + "]";
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
        return s;
    }

    public Component bare(String key, String... kv) {
        return Text.c(raw(key, kv));
    }

    public Component comp(String key, String... kv) {
        return Text.c(raw("prefix") + raw(key, kv));
    }

    public void send(CommandSender to, String key, String... kv) {
        to.sendMessage(comp(key, kv));
    }
}
