package pl.bbingame;

import pl.bbingame.ItemStore.Ability;

/** Fabryka gotowych umiejętności (używana przez szablony, One Piece i generator). */
public final class Presets {
    private Presets() {}

    public static Ability proj(String name, String particle, double dmg, double speed, double range, double cd) {
        Ability a = new Ability();
        a.name = name;
        a.type = "PROJECTILE";
        a.particle = particle;
        a.damage = dmg;
        a.speed = speed;
        a.range = range;
        a.cooldown = cd;
        a.count = 6;
        return a;
    }

    public static Ability aoe(String name, String particle, double dmg, double range, double power, double cd, int trigger) {
        Ability a = new Ability();
        a.name = name;
        a.type = "AOE";
        a.particle = particle;
        a.damage = dmg;
        a.range = range;
        a.power = power;
        a.cooldown = cd;
        a.trigger = trigger;
        return a;
    }

    public static Ability simple(String name, String type, int trigger, double cd) {
        Ability a = new Ability();
        a.name = name;
        a.type = type;
        a.trigger = trigger;
        a.cooldown = cd;
        return a;
    }

    public static Ability potionSelf(String name, String effect, int seconds, int amp, double cd, int trigger) {
        Ability a = simple(name, "POTION", trigger, cd);
        a.target = "SELF";
        a.effect = effect;
        a.seconds = seconds;
        a.amplifier = amp;
        return a;
    }

    public static Ability dash(String name, double power, String particle, double cd, int trigger) {
        Ability a = simple(name, "DASH", trigger, cd);
        a.power = power;
        a.particle = particle;
        return a;
    }

    public static Ability teleport(String name, double range, String particle, double cd, int trigger) {
        Ability a = simple(name, "TELEPORT", trigger, cd);
        a.range = range;
        a.particle = particle;
        return a;
    }

    public static Ability lightning(String name, double range, double cd) {
        Ability a = simple(name, "LIGHTNING", 0, cd);
        a.range = range;
        a.target = "AIM";
        return a;
    }

    public static Ability heal(String name, double amount, double cd, int trigger) {
        Ability a = simple(name, "HEAL", trigger, cd);
        a.amount = amount;
        return a;
    }

    public static Ability hitEffect(Ability a, String effect, int sec, int amp) {
        a.hitEffect = effect;
        a.hitEffectSec = sec;
        a.amplifier = amp;
        return a;
    }
}
