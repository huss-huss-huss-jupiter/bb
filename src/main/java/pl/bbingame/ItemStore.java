package pl.bbingame;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Biblioteka przedmiotów (nazwa, lore, CustomModelData, model, umiejętności). Zapis: blockbench/items.json */
public final class ItemStore {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final List<ItemDef> defs = new ArrayList<>();
    private static boolean loaded;

    private ItemStore() {}

    public static final class Ability {
        public String name = "Umiejętność";
        /** 0 = PPM, 1 = Shift+PPM, 2 = LPM (uderzenie) */
        public int trigger = 0;
        public double cooldown = 5;
        /** PROJECTILE, DASH, HEAL, POTION, AOE, COMMAND */
        public String type = "PROJECTILE";
        /** PLAYER, WATER, SKY */
        public String origin = "PLAYER";
        /** AIM, ENEMY, SELF */
        public String target = "AIM";
        public String particle = "splash";
        public String sound = "";
        public String effect = "speed";
        public String command = "";
        public double damage = 4, speed = 0.8, range = 25, hitRadius = 0.9, gravity = 0, power = 1.2, amount = 4;
        public int count = 6, seconds = 5, amplifier = 0;
        public double puddleSec = 0, puddleRadius = 2.5, puddleDmg = 2;
    }

    public static final class ItemDef {
        public String id = "item";
        public String name = "&bNowy przedmiot";
        public String base = "minecraft:stick";
        public String model = "";
        public int cmd = 1;
        public List<String> lore = new ArrayList<>();
        public List<Ability> abilities = new ArrayList<>();
    }

    // ===================== zapis / odczyt =====================

    static Path file() {
        return ProjectIO.dir().resolve("items.json");
    }

    public static synchronized void ensure() {
        if (loaded) return;
        loaded = true;
        load();
    }

    public static synchronized void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                ItemDef[] a = GSON.fromJson(Files.readString(f), ItemDef[].class);
                defs.clear();
                if (a != null) Collections.addAll(defs, a);
            }
        } catch (Exception ignored) {
        }
        for (ItemDef d : defs) fix(d);
    }

    static void fix(ItemDef d) {
        if (d.id == null || d.id.isBlank()) d.id = "item";
        if (d.name == null) d.name = "";
        if (d.base == null || d.base.isBlank()) d.base = "minecraft:stick";
        if (d.model == null) d.model = "";
        if (d.lore == null) d.lore = new ArrayList<>();
        if (d.abilities == null) d.abilities = new ArrayList<>();
        d.abilities.removeIf(Objects::isNull);
    }

    public static synchronized void save() {
        try {
            Files.writeString(file(), GSON.toJson(defs));
        } catch (Exception ignored) {
        }
    }

    public static ItemDef find(String id) {
        for (ItemDef d : defs) if (d.id.equals(id)) return d;
        return null;
    }

    public static List<String> ids() {
        List<String> r = new ArrayList<>();
        for (ItemDef d : defs) r.add(d.id);
        return r;
    }

    public static int nextCmd() {
        int m = 0;
        for (ItemDef d : defs) m = Math.max(m, d.cmd);
        return m + 1;
    }

    public static ItemDef copyOf(ItemDef d) {
        return GSON.fromJson(GSON.toJson(d), ItemDef.class);
    }

    // ===================== komendy do skopiowania =====================

    static String legacy(String s) {
        return s.replace('&', '§');
    }

    static String jsonText(String s) {
        return "{\"text\":\"" + legacy(s).replace("\\", "\\\\").replace("\"", "\\\"") + "\",\"italic\":false}";
    }

    static String snbt(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    static String comps(ItemDef d, char sep) {
        StringBuilder sb = new StringBuilder();
        sb.append("custom_name").append(sep).append(snbt(jsonText(d.name)));
        if (!d.lore.isEmpty()) {
            sb.append(",lore").append(sep).append("[");
            for (int i = 0; i < d.lore.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(snbt(jsonText(d.lore.get(i))));
            }
            sb.append("]");
        }
        sb.append(",custom_model_data").append(sep).append("{floats:[").append(d.cmd).append("f]}");
        sb.append(",custom_data").append(sep).append("{bbitem:\"").append(d.id).append("\"}");
        return sb.toString();
    }

    public static String giveCmd(ItemDef d) {
        return "/give @s " + d.base + "[" + comps(d, '=') + "]";
    }

    public static String groundItemCmd(ItemDef d) {
        return "/summon item ~ ~ ~ {Item:{id:\"" + d.base + "\",count:1,components:{" + comps(d, ':') + "}}}";
    }

    public static String displayCmd(ItemDef d) {
        return "/summon item_display ~ ~1 ~ {item:{id:\"" + d.base + "\",count:1,components:{custom_model_data:{floats:["
                + d.cmd + "f]},custom_data:{bbitem:\"" + d.id + "\"}}},item_display:\"fixed\"}";
    }
}
