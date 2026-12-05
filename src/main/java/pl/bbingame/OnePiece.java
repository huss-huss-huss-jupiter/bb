package pl.bbingame;

import pl.bbingame.ItemStore.Ability;
import pl.bbingame.ItemStore.ItemDef;

import java.util.ArrayList;
import java.util.List;

/** Biblioteka One Piece: Owoce Diabła i moce (Haki, Rokushiki). Wszystko edytowalne w zakładce Umiejętności. */
public final class OnePiece {
    private OnePiece() {}

    public static final String[] FRUITS = {
            "Gomu Gomu no Mi (guma)", "Mera Mera no Mi (ogień)", "Hie Hie no Mi (lód)", "Goro Goro no Mi (piorun)",
            "Suna Suna no Mi (piasek)", "Yami Yami no Mi (ciemność)", "Magu Magu no Mi (magma)", "Pika Pika no Mi (światło)",
            "Mero Mero no Mi (urok)", "Nikyu Nikyu no Mi (łapa)"};

    public static final String[] POWERS = {
            "Haki Królewski", "Haki Uzbrojenia", "Haki Obserwacji", "Geppo", "Soru", "Shigan", "Rankyaku", "Tekkai"};

    static ItemDef base(String name, String color, String type, String desc) {
        ItemDef d = new ItemDef();
        d.name = color + name;
        d.base = "minecraft:amethyst_shard";
        d.rarity = "epic";
        d.glint = true;
        d.maxStack = 1;
        d.lore.add("&7Owoc Diabła typu &f" + type);
        d.lore.add("&7" + desc);
        d.lore.add("&8PPM / Shift+PPM: moce");
        return d;
    }

    public static ItemDef fruit(int i) {
        ItemDef d;
        switch (i) {
            case 0:
                d = base("Gomu Gomu no Mi", "&d", "Paramecia", "Ciało z gumy.");
                d.abilities.add(withHit(Presets.proj("Gomu Gomu Pistol", "cloud", 6, 1.6, 9, 2), 1.3));
                d.abilities.add(Presets.dash("Gomu Gomu Rocket", 2.2, "cloud", 4, 1));
                d.abilities.add(Presets.potionSelf("Guma: miękkie lądowanie", "slow_falling", 2, 0, 0.5, 4));
                break;
            case 1: {
                d = base("Mera Mera no Mi", "&6", "Logia", "Władca płomieni.");
                Ability a = Presets.proj("Hiken", "flame", 7, 1.3, 35, 4);
                a.explosion = 2;
                a.hitFire = 6;
                a.sound = "minecraft:entity.blaze.shoot";
                d.abilities.add(a);
                d.abilities.add(Presets.aoe("Fala ognia", "flame", 6, 5, 1.5, 8, 1));
                d.abilities.add(Presets.potionSelf("Ogniste ciało", "fire_resistance", 2, 0, 0.5, 4));
                break;
            }
            case 2: {
                d = base("Hie Hie no Mi", "&b", "Logia", "Władca lodu.");
                d.abilities.add(Presets.hitEffect(Presets.proj("Ice Time", "snowflake", 5, 1.2, 30, 4), "slowness", 5, 2));
                d.abilities.add(Presets.aoe("Ice Age", "snowflake", 4, 6, 1, 10, 1));
                break;
            }
            case 3: {
                d = base("Goro Goro no Mi", "&e", "Logia", "Władca piorunów.");
                Ability a = Presets.lightning("El Thor", 40, 6);
                a.sound = "minecraft:entity.lightning_bolt.thunder";
                d.abilities.add(a);
                d.abilities.add(Presets.teleport("Błyskawiczny skok", 18, "electric_spark", 5, 1));
                d.abilities.add(Presets.potionSelf("Naładowane ciało", "speed", 2, 1, 0.5, 4));
                break;
            }
            case 4: {
                d = base("Suna Suna no Mi", "&6", "Logia", "Władca piasku.");
                d.abilities.add(Presets.hitEffect(Presets.proj("Sables", "smoke", 4, 1.1, 28, 4), "blindness", 3, 0));
                d.abilities.add(Presets.aoe("Burza piaskowa", "smoke", 3, 6, 2, 9, 1));
                break;
            }
            case 5: {
                d = base("Yami Yami no Mi", "&5", "Logia", "Władca ciemności.");
                d.abilities.add(Presets.hitEffect(Presets.proj("Black Hole", "smoke", 6, 0.9, 25, 5), "wither", 5, 1));
                Ability s = Presets.simple("Liberation", "LIFESTEAL", 3, 1);
                s.amount = 2;
                d.abilities.add(s);
                break;
            }
            case 6: {
                d = base("Magu Magu no Mi", "&c", "Logia", "Władca magmy.");
                Ability a = Presets.proj("Dai Funka", "lava", 9, 1.0, 35, 7);
                a.explosion = 3;
                a.hitFire = 8;
                d.abilities.add(a);
                d.abilities.add(Presets.potionSelf("Magmowe ciało", "fire_resistance", 2, 0, 0.5, 4));
                break;
            }
            case 7: {
                d = base("Pika Pika no Mi", "&f", "Logia", "Władca światła.");
                d.abilities.add(Presets.proj("Yata no Kagami", "end_rod", 7, 3.0, 60, 3));
                d.abilities.add(Presets.teleport("Pika Speed", 25, "end_rod", 4, 1));
                break;
            }
            case 8: {
                d = base("Mero Mero no Mi", "&d", "Paramecia", "Urok, który paraliżuje.");
                d.abilities.add(Presets.hitEffect(Presets.proj("Mero Mero Beam", "heart", 2, 1.4, 20, 6), "slowness", 4, 4));
                break;
            }
            default: {
                d = base("Nikyu Nikyu no Mi", "&a", "Paramecia", "Łapy odpychają wszystko.");
                d.abilities.add(Presets.aoe("Pad Ho", "cloud", 2, 4, 3, 5, 0));
                Ability l = Presets.simple("Odrzut", "LAUNCH", 3, 2);
                l.power = 0.8;
                d.abilities.add(l);
                break;
            }
        }
        return d;
    }

    static Ability withHit(Ability a, double radius) {
        a.hitRadius = radius;
        return a;
    }

    public static Ability power(int i) {
        switch (i) {
            case 0: {
                Ability a = Presets.aoe("Haki Królewski", "soul_fire_flame", 4, 8, 2.5, 15, 1);
                a.sound = "minecraft:entity.ender_dragon.growl";
                return a;
            }
            case 1:
                return Presets.potionSelf("Haki Uzbrojenia", "strength", 15, 1, 30, 1);
            case 2:
                return Presets.potionSelf("Haki Obserwacji", "night_vision", 20, 0, 40, 1);
            case 3:
                return Presets.dash("Geppo", 1.4, "cloud", 1.5, 0);
            case 4:
                return Presets.teleport("Soru", 8, "cloud", 2, 1);
            case 5: {
                Ability a = Presets.proj("Shigan", "enchanted_hit", 6, 2.0, 4, 2);
                a.hitRadius = 0.8;
                return a;
            }
            case 6:
                return Presets.proj("Rankyaku", "cloud", 6, 2.2, 30, 3);
            default:
                return Presets.potionSelf("Tekkai", "resistance", 5, 3, 15, 1);
        }
    }

    public static List<ItemDef> allFruits() {
        List<ItemDef> l = new ArrayList<>();
        for (int i = 0; i < FRUITS.length; i++) l.add(fruit(i));
        return l;
    }
}
