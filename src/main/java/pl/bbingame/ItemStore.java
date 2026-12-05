package pl.bbingame;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Biblioteka przedmiotów (nazwa, lore, CustomModelData, model, statystyki, umiejętności). Zapis: blockbench/items.json */
public final class ItemStore {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final List<ItemDef> defs = new ArrayList<>();
    private static boolean loaded;

    private ItemStore() {}

    public static final class Ability {
        public String name = "Umiejętność";
        /** 0 PPM, 1 Shift+PPM, 2 LPM (uderzenie), 3 trafienie wroga, 4 pasywnie w ręce (co 0,5 s) */
        public int trigger = 0;
        public double cooldown = 5;
        /** PROJECTILE, DASH, TELEPORT, HEAL, POTION, AOE, IGNITE, LAUNCH, LIFESTEAL, LIGHTNING, SUMMON, MESSAGE, COMMAND */
        public String type = "PROJECTILE";
        /** PLAYER, WATER, SKY */
        public String origin = "PLAYER";
        /** AIM, ENEMY, SELF */
        public String target = "AIM";
        public String particle = "splash";
        public String sound = "";
        public String effect = "speed";
        public String command = "";
        public String text = "&bUmiejętność!";
        public String entity = "minecraft:zombie";
        public double damage = 4, speed = 0.8, range = 25, hitRadius = 0.9, gravity = 0, power = 1.2, amount = 4;
        public int count = 6, seconds = 5, amplifier = 0;
        public int shots = 1;
        public double spread = 0, explosion = 0;
        public String hitEffect = "";
        public int hitEffectSec = 4, hitFire = 0;
        public double puddleSec = 0, puddleRadius = 2.5, puddleDmg = 2;
        public double hunger = 0;
        public boolean consume = false;
    }

    public static final class ItemDef {
        public String id = "item";
        public String name = "&bNowy przedmiot";
        public String base = "minecraft:stick";
        public String model = "";
        /** Opcjonalna permisja potrzebna do użycia umiejętności (np. "vip.gumgum"). Pusta = tylko bb.use */
        public String perm = "";
        public int cmd = 1;
        public List<String> lore = new ArrayList<>();
        public String rarity = "common";
        public boolean glint = false;
        public int maxStack = 0;
        public int durability = 0;
        public boolean unbreakable = false;
        public boolean fireproof = false;
        public double attackDamage = 0, attackSpeed = 0, moveSpeed = 0, maxHealth = 0, armor = 0;
        public boolean food = false, alwaysEat = false;
        public int nutrition = 4;
        public double saturation = 2.4, eatSeconds = 1.6;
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
        if (d.perm == null) d.perm = "";
        if (d.rarity == null) d.rarity = "common";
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

    static String fnum(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    static void attr(List<String> l, String idPart, String attr, double v, String op) {
        if (Math.abs(v) < 1e-9) return;
        l.add("{type:\"minecraft:" + attr + "\",id:\"bb:" + idPart + "\",amount:" + fnum(v) + "d,operation:\"" + op
                + "\",slot:\"mainhand\"}");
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
        if (d.rarity != null && !d.rarity.isEmpty() && !d.rarity.equals("common"))
            sb.append(",rarity").append(sep).append("\"").append(d.rarity).append("\"");
        if (d.glint) sb.append(",enchantment_glint_override").append(sep).append("true");
        int stack = d.durability > 0 ? 1 : d.maxStack;
        if (stack > 0) sb.append(",max_stack_size").append(sep).append(stack);
        if (d.durability > 0) sb.append(",max_damage").append(sep).append(d.durability);
        if (d.unbreakable) sb.append(",unbreakable").append(sep).append("{}");
        if (d.fireproof) sb.append(",damage_resistant").append(sep).append("{types:\"#minecraft:is_fire\"}");
        List<String> at = new ArrayList<>();
        attr(at, "atk", "attack_damage", d.attackDamage, "add_value");
        attr(at, "spd", "attack_speed", d.attackSpeed, "add_value");
        attr(at, "move", "movement_speed", d.moveSpeed / 100.0, "add_multiplied_base");
        attr(at, "hp", "max_health", d.maxHealth, "add_value");
        attr(at, "arm", "armor", d.armor, "add_value");
        if (!at.isEmpty())
            sb.append(",attribute_modifiers").append(sep).append("{modifiers:[").append(String.join(",", at)).append("]}");
        if (d.food) {
            sb.append(",food").append(sep).append("{nutrition:").append(d.nutrition).append(",saturation:")
                    .append(fnum(d.saturation)).append("f,can_always_eat:").append(d.alwaysEat).append("}");
            sb.append(",consumable").append(sep).append("{consume_seconds:").append(fnum(d.eatSeconds)).append("f}");
        }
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
