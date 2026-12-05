package pl.bbingame;

import pl.bbingame.ItemStore.Ability;
import pl.bbingame.ItemStore.ItemDef;

import java.util.List;
import java.util.Random;

/**
 * Generator przedmiotów (bez limitu): z opisu tekstowego i poziomu mocy składa nazwę, lore, statystyki
 * i umiejętności z elementów dostępnych w modzie. Działa lokalnie (bez internetu), każdy wynik jest inny.
 */
public final class ItemGenerator {
    private ItemGenerator() {}

    public static final String[] STYLES = {"auto", "ogień", "woda", "lód", "piorun", "ciemność", "światło", "natura", "krew"};
    static final String[][] STEMS = {
            {}, {"ogni", "płom", "lawa", "magm", "żar", "pożar", "ognist"}, {"wod", "mor", "fal", "ocean", "deszcz"},
            {"lod", "lód", "mróz", "mroz", "śnie", "snie", "zim", "szron"}, {"pioru", "burz", "elektr", "grzm", "błysk"},
            {"ciem", "cień", "cien", "mrok", "noc", "pust", "czarn"}, {"świat", "swiat", "słoń", "slon", "złot", "zlot", "jasn"},
            {"natur", "las", "rośl", "rosl", "leśn", "lesn", "drzew", "trucizn"}, {"krew", "krw", "wamp", "życi", "zyci"}};
    static final String[][] PREFIX = {
            {}, {"Płomienny", "Żarzący", "Piekielny", "Ognisty"}, {"Zalany", "Przypływowy", "Głębinowy", "Rwący"},
            {"Mroźny", "Szronowy", "Lodowy", "Zimowy"}, {"Burzowy", "Grzmiący", "Naładowany", "Błyskawiczny"},
            {"Mroczny", "Cienisty", "Pusty", "Zmierzchowy"}, {"Promienny", "Świetlisty", "Złoty", "Jasny"},
            {"Leśny", "Zielony", "Pradawny", "Kolczasty"}, {"Krwawy", "Szkarłatny", "Wampiryczny", "Żywotny"}};
    static final String[] SUFFIX = {"Feniksa", "Smoka", "Pustki", "Strażnika", "Burzy", "Przodków", "Zmierzchu", "Gwiazd", "Tytana", "Legendy"};
    static final String[] COLORS = {"", "&6", "&9", "&b", "&e", "&5", "&f", "&a", "&c"};

    static int styleFrom(String prompt, String style, Random r) {
        for (int i = 1; i < STYLES.length; i++) if (STYLES[i].equals(style)) return i;
        String p = prompt.toLowerCase();
        for (int i = 1; i < STEMS.length; i++) for (String s : STEMS[i]) if (p.contains(s)) return i;
        return 1 + r.nextInt(STYLES.length - 1);
    }

    static String pick(String[] a, Random r) {
        return a[r.nextInt(a.length)];
    }

    public static ItemDef generate(String prompt, int power, String style, List<String> models, Random r) {
        power = Math.max(1, Math.min(5, power));
        String p = prompt == null ? "" : prompt.toLowerCase();
        int st = styleFrom(p, style, r);
        ItemDef d = new ItemDef();

        // typ przedmiotu
        String noun;
        if (p.contains("miecz") || p.contains("ostrz") || p.contains("szabl")) {
            noun = "Miecz";
            d.base = "minecraft:diamond_sword";
        } else if (p.contains("owoc")) {
            noun = "Owoc";
            d.base = "minecraft:amethyst_shard";
        } else if (p.contains("różdż") || p.contains("rozdz") || p.contains("laska") || p.contains("kostur")) {
            noun = pick(new String[]{"Różdżka", "Kostur", "Berło"}, r);
            d.base = "minecraft:blaze_rod";
        } else if (p.contains("amulet") || p.contains("klejnot")) {
            noun = pick(new String[]{"Amulet", "Klejnot"}, r);
            d.base = "minecraft:nether_star";
        } else {
            noun = pick(new String[]{"Miecz", "Różdżka", "Berło", "Kostur", "Amulet", "Pazur"}, r);
            d.base = noun.equals("Miecz") ? "minecraft:iron_sword" : noun.equals("Amulet") ? "minecraft:nether_star" : "minecraft:stick";
        }
        String cname = COLORS[st];
        String pre = pick(PREFIX[st], r);
        d.name = cname + pre + " " + noun + " " + pick(SUFFIX, r);
        d.rarity = power >= 5 ? "epic" : power >= 3 ? "rare" : power >= 2 ? "uncommon" : "common";
        d.glint = power >= 4;
        d.maxStack = 1;
        d.attackDamage = d.base.contains("sword") ? 0 : Math.round(power * 1.5 * 10) / 10.0;
        if (power >= 3) d.attackSpeed = 0.2 * power;
        if (!models.isEmpty()) d.model = models.get(r.nextInt(models.size()));

        d.lore.add("&7" + pre + " " + noun.toLowerCase() + " o mocy &f" + power + "&7.");
        d.lore.add("&8" + pick(new String[]{"Pradawna moc drzemie w środku.", "Zapomniany przez czas.", "Szepcze do właściciela.", "Zrodzony w chaosie.", "Wibruje energią."}, r));
        d.lore.add("&eMoce: &f" + (power >= 3 ? 3 : 2));

        // umiejętności zależne od żywiołu i mocy
        double dmg = 3 + 2 * power, cd = Math.max(2, 9 - power);
        switch (st) {
            case 1: {
                Ability a = Presets.proj("Kula ognia", "flame", dmg, 1.2, 25 + 5 * power, cd);
                a.explosion = 1 + 0.5 * power;
                a.hitFire = 3 + power;
                d.abilities.add(a);
                d.abilities.add(Presets.aoe("Fala ognia", "flame", dmg, 4 + power, 1.5, cd + 3, 1));
                if (power >= 3) d.abilities.add(Presets.potionSelf("Ognista skóra", "fire_resistance", 2, 0, 0.5, 4));
                break;
            }
            case 2: {
                Ability a = Presets.proj("Kula wodna", "splash", dmg, 0.9, 25 + 5 * power, cd);
                a.puddleSec = 3 + power;
                a.puddleRadius = 2 + 0.3 * power;
                a.puddleDmg = 1 + power * 0.5;
                d.abilities.add(a);
                d.abilities.add(Presets.heal("Uzdrawiający strumień", 2 + power, cd + 6, 1));
                if (power >= 3) d.abilities.add(Presets.potionSelf("Oddech morza", "regeneration", 2, 0, 0.5, 4));
                break;
            }
            case 3: {
                d.abilities.add(Presets.hitEffect(Presets.proj("Lodowy pocisk", "snowflake", dmg, 1.2, 25 + 5 * power, cd), "slowness", 3 + power, 1 + power / 2));
                d.abilities.add(Presets.aoe("Lodowa fala", "snowflake", dmg * 0.7, 4 + power, 1, cd + 4, 1));
                break;
            }
            case 4: {
                d.abilities.add(Presets.lightning("Piorun", 25 + 5 * power, cd + 2));
                d.abilities.add(Presets.teleport("Błysk", 8 + 3 * power, "electric_spark", cd, 1));
                if (power >= 3) d.abilities.add(Presets.potionSelf("Naładowanie", "speed", 2, power / 2, 0.5, 4));
                break;
            }
            case 5: {
                d.abilities.add(Presets.hitEffect(Presets.proj("Cień", "smoke", dmg, 1.0, 25, cd), "wither", 3 + power, 1));
                Ability ls = Presets.simple("Pochłonięcie", "LIFESTEAL", 3, 1);
                ls.amount = 1 + power * 0.5;
                d.abilities.add(ls);
                break;
            }
            case 6: {
                d.abilities.add(Presets.proj("Promień światła", "end_rod", dmg, 2.5, 40 + 5 * power, cd));
                d.abilities.add(Presets.heal("Blask", 3 + power, cd + 6, 1));
                if (power >= 4) d.abilities.add(Presets.teleport("Skok światła", 15 + 2 * power, "end_rod", cd, 0));
                break;
            }
            case 7: {
                d.abilities.add(Presets.hitEffect(Presets.proj("Cierń", "happy_villager", dmg, 1.1, 25, cd), "poison", 4 + power, 1));
                d.abilities.add(Presets.heal("Moc natury", 2 + power, cd + 5, 1));
                d.abilities.add(Presets.potionSelf("Dar lasu", "regeneration", 2, 0, 0.5, 4));
                break;
            }
            default: {
                Ability ls = Presets.simple("Wampiryzm", "LIFESTEAL", 3, 1);
                ls.amount = 1 + power * 0.5;
                d.abilities.add(ls);
                d.abilities.add(Presets.dash("Krwawy skok", 1.2 + 0.2 * power, "crit", cd, 1));
                d.abilities.add(Presets.aoe("Krwawa fala", "crit", dmg, 4 + power, 1.5, cd + 3, 0));
                break;
            }
        }
        return d;
    }
}
