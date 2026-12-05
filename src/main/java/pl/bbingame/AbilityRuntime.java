package pl.bbingame;

import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import pl.bbingame.ItemStore.Ability;
import pl.bbingame.ItemStore.ItemDef;

import java.util.*;

/** Logika umiejętności przedmiotów (świat jednoosobowy / serwer Fabric). */
public final class AbilityRuntime {
    private AbilityRuntime() {}

    static final class Proj {
        ServerWorld w;
        Vec3d pos, vel;
        ServerPlayerEntity owner;
        Ability ab;
        double dist;
        int life;
    }

    static final class Zone {
        ServerWorld w;
        Vec3d pos;
        ServerPlayerEntity owner;
        Ability ab;
        int life, max;
        double radius;
    }

    static final List<Proj> projs = new ArrayList<>();
    static final List<Zone> zones = new ArrayList<>();
    static final Map<UUID, Map<String, Integer>> cds = new HashMap<>();

    // ===================== wyzwalanie =====================

    public static String itemId(ItemStack st) {
        if (st == null || st.isEmpty()) return null;
        NbtComponent c = st.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return null;
        NbtCompound n = c.copyNbt();
        return n.contains("bbitem") ? n.getString("bbitem") : null;
    }

    /** trig: 0 PPM, 1 Shift+PPM, 2 LPM, 3 trafienie wroga, 4 pasywnie */
    public static void trigger(ServerPlayerEntity p, ItemStack st, int trig, LivingEntity victim) {
        String id = itemId(st);
        if (id == null) return;
        ItemDef d = ItemStore.find(id);
        if (d == null) return;
        MinecraftServer srv = p.getServer();
        if (srv == null) return;
        int now = srv.getTicks();
        boolean hasAbilityForTrigger = false;
        for (Ability x : d.abilities) if (x.trigger == trig) hasAbilityForTrigger = true;
        if (!hasAbilityForTrigger) return;
        if (!Perm.has(p, "bb.use") || (d.perm != null && !d.perm.isBlank() && !Perm.has(p, d.perm))) {
            if (trig != 4) {
                p.sendMessage(Text.literal("§cNie masz uprawnień do tego przedmiotu."), true);
                ActivityLog.add(p.getName().getString() + " - BRAK UPRAWNIEŃ do " + id);
            }
            return;
        }
        for (int i = 0; i < d.abilities.size(); i++) {
            Ability a = d.abilities.get(i);
            if (a.trigger != trig) continue;
            Map<String, Integer> m = cds.computeIfAbsent(p.getUuid(), k -> new HashMap<>());
            String key = id + "#" + i;
            Integer until = m.get(key);
            if (until != null && until > now) {
                if (trig != 4)
                    p.sendMessage(Text.literal("§7" + a.name.replace('&', '§') + "§7: odnowienie "
                            + String.format(Locale.ROOT, "%.1f", (until - now) / 20.0) + " s"), true);
                continue;
            }
            if (run(p, a, victim)) {
                if (trig != 4) ActivityLog.add(p.getName().getString() + " użył \"" + strip(a.name) + "\" (" + id + ")");
                m.put(key, now + (int) Math.round(a.cooldown * 20));
                if (a.hunger > 0) p.addExhaustion((float) a.hunger);
                if (a.consume) st.decrement(1);
            }
        }
    }

    static String strip(String s) {
        return s == null ? "" : s.replaceAll("&.", "");
    }

    static boolean run(ServerPlayerEntity p, Ability a, LivingEntity victim) {
        ServerWorld w = p.getServerWorld();
        boolean ok = true;
        switch (a.type) {
            case "PROJECTILE":
                ok = launch(p, w, a);
                break;
            case "DASH": {
                Vec3d v = p.getRotationVec(1.0f).multiply(a.power);
                p.setVelocity(v.x, v.y * 0.6 + 0.25, v.z);
                p.velocityModified = true;
                p.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(p));
                w.spawnParticles(particle(a.particle), p.getX(), p.getY() + 0.5, p.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
                break;
            }
            case "TELEPORT": {
                Vec3d look = p.getRotationVec(1.0f);
                HitResult hr = p.raycast(Math.max(2, a.range), 1.0f, false);
                Vec3d dest = hr.getPos();
                if (hr.getType() == HitResult.Type.BLOCK) dest = dest.subtract(look.multiply(0.8));
                w.spawnParticles(particle(a.particle), p.getX(), p.getY() + 1, p.getZ(), 20, 0.3, 0.5, 0.3, 0.05);
                ok = exec(p, String.format(Locale.ROOT, "tp @s %.3f %.3f %.3f", dest.x, dest.y - 1.62, dest.z));
                w.spawnParticles(particle(a.particle), dest.x, dest.y - 0.6, dest.z, 20, 0.3, 0.5, 0.3, 0.05);
                break;
            }
            case "HEAL":
                p.heal((float) a.amount);
                w.spawnParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.5, p.getZ(), 6, 0.4, 0.4, 0.4, 0.0);
                break;
            case "POTION": {
                LivingEntity t = target(p, w, a, victim, "SELF");
                if (t == null) {
                    p.sendMessage(Text.literal("§cBrak celu w pobliżu"), true);
                    return false;
                }
                Optional<RegistryEntry.Reference<StatusEffect>> o = effect(a.effect);
                if (o.isEmpty()) {
                    p.sendMessage(Text.literal("§cNieznany efekt: " + a.effect), true);
                    return false;
                }
                t.addStatusEffect(new StatusEffectInstance(o.get(), Math.max(1, a.seconds) * 20, Math.max(0, a.amplifier)));
                break;
            }
            case "AOE":
                aoe(p, w, a);
                break;
            case "IGNITE": {
                LivingEntity t = target(p, w, a, victim, "ENEMY");
                if (t == null) {
                    p.sendMessage(Text.literal("§cBrak celu w pobliżu"), true);
                    return false;
                }
                t.setOnFireFor((float) Math.max(1, a.seconds));
                break;
            }
            case "LAUNCH": {
                LivingEntity t = target(p, w, a, victim, "ENEMY");
                if (t == null) {
                    p.sendMessage(Text.literal("§cBrak celu w pobliżu"), true);
                    return false;
                }
                t.setVelocity(0, Math.max(0.1, a.power), 0);
                t.velocityModified = true;
                if (t instanceof ServerPlayerEntity sp) sp.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(sp));
                break;
            }
            case "LIFESTEAL":
                p.heal((float) a.amount);
                w.spawnParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.5, p.getZ(), 4, 0.4, 0.4, 0.4, 0.0);
                break;
            case "LIGHTNING": {
                Vec3d at;
                LivingEntity t = victim != null ? victim : ("ENEMY".equals(a.target) ? nearestEnemy(w, p, Math.max(4, a.range)) : null);
                if (t != null) at = t.getPos();
                else at = p.raycast(Math.max(2, a.range), 1.0f, false).getPos();
                ok = exec(p, String.format(Locale.ROOT, "summon minecraft:lightning_bolt %.3f %.3f %.3f", at.x, at.y, at.z));
                break;
            }
            case "SUMMON": {
                Vec3d at = p.raycast(Math.max(2, a.range), 1.0f, false).getPos();
                String ent = a.entity == null || a.entity.isBlank() ? "minecraft:zombie" : a.entity;
                for (int i = 0; i < Math.max(1, Math.min(20, a.count)); i++)
                    exec(p, String.format(Locale.ROOT, "summon %s %.3f %.3f %.3f", ent, at.x, at.y, at.z));
                break;
            }
            case "MESSAGE":
                p.sendMessage(Text.literal(a.text.replace('&', '§')), true);
                break;
            case "COMMAND":
                ok = exec(p, a.command == null ? "" : a.command);
                break;
            default:
                ok = false;
        }
        if (ok && a.trigger != 4) sound(w, p.getPos(), a.sound);
        return ok;
    }

    // ===================== cele =====================

    static LivingEntity target(ServerPlayerEntity p, ServerWorld w, Ability a, LivingEntity victim, String def) {
        if (victim != null) return victim;
        String t = a.target == null || a.target.isEmpty() ? def : a.target;
        if ("SELF".equals(t)) return p;
        if ("AIM".equals(t)) {
            LivingEntity e = aimed(w, p, Math.max(4, a.range));
            return e != null ? e : nearestEnemy(w, p, Math.min(6, Math.max(4, a.range)));
        }
        return nearestEnemy(w, p, Math.max(4, a.range));
    }

    static LivingEntity aimed(ServerWorld w, ServerPlayerEntity p, double range) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1.0f);
        List<LivingEntity> es = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(range), e -> e != p && e.isAlive());
        LivingEntity best = null;
        double bd = 0.95;
        for (LivingEntity e : es) {
            Vec3d to = e.getPos().add(0, e.getHeight() / 2, 0).subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 0.01) continue;
            double dot = to.normalize().dotProduct(look);
            if (dot > bd) {
                bd = dot;
                best = e;
            }
        }
        return best;
    }

    static LivingEntity nearestEnemy(ServerWorld w, ServerPlayerEntity p, double r) {
        List<LivingEntity> es = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r), e -> e != p && e.isAlive());
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : es) {
            double d = p.squaredDistanceTo(e);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    // ===================== pociski =====================

    static boolean launch(ServerPlayerEntity p, ServerWorld w, Ability a) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1.0f);
        Vec3d origin;
        if ("WATER".equals(a.origin)) {
            origin = nearestWater(w, p.getBlockPos(), 20);
            if (origin == null) {
                p.sendMessage(Text.literal("§cBrak wody w pobliżu"), true);
                return false;
            }
        } else {
            origin = eye.add(look.multiply(0.8)).add(0, -0.25, 0);
        }
        Vec3d targetPos;
        if ("ENEMY".equals(a.target)) {
            LivingEntity e = nearestEnemy(w, p, Math.max(4, a.range));
            targetPos = e != null ? e.getPos().add(0, e.getHeight() * 0.6, 0) : eye.add(look.multiply(a.range));
        } else if ("SELF".equals(a.target)) {
            targetPos = eye;
        } else {
            targetPos = p.raycast(Math.max(2, a.range), 1.0f, false).getPos();
        }
        if ("SKY".equals(a.origin)) origin = targetPos.add(0, 8, 0);
        Vec3d dir = targetPos.subtract(origin);
        if (dir.lengthSquared() < 1e-4) dir = look;
        dir = dir.normalize();
        int shots = Math.max(1, Math.min(16, a.shots));
        double j = Math.toRadians(Math.max(0, a.spread));
        for (int s = 0; s < shots; s++) {
            Vec3d d = dir;
            if (shots > 1 || j > 0) {
                d = dir.add((Math.random() - 0.5) * 2 * j, (Math.random() - 0.5) * 2 * j, (Math.random() - 0.5) * 2 * j);
                if (d.lengthSquared() < 1e-6) d = dir;
                d = d.normalize();
            }
            Proj pr = new Proj();
            pr.w = w;
            pr.pos = origin;
            pr.vel = d.multiply(Math.max(0.05, a.speed));
            pr.owner = p;
            pr.ab = a;
            projs.add(pr);
        }
        return true;
    }

    static Vec3d nearestWater(ServerWorld w, BlockPos c, int r) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -8; dy <= 8; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos bp = c.add(dx, dy, dz);
                    if (!w.getFluidState(bp).isIn(FluidTags.WATER)) continue;
                    if (!w.getFluidState(bp.up()).isEmpty()) continue;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < bd) {
                        bd = d;
                        best = bp;
                    }
                }
            }
        }
        return best == null ? null : Vec3d.ofCenter(best).add(0, 0.6, 0);
    }

    static void aoe(ServerPlayerEntity p, ServerWorld w, Ability a) {
        double r = Math.max(1, a.range);
        List<LivingEntity> es = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r), e -> e != p && e.isAlive());
        for (LivingEntity e : es) {
            if (e.squaredDistanceTo(p) > r * r) continue;
            e.damage(w, w.getDamageSources().playerAttack(p), (float) a.damage);
            Vec3d d = e.getPos().subtract(p.getPos());
            e.takeKnockback(a.power * 0.5, -d.x, -d.z);
        }
        ParticleEffect pe = particle(a.particle);
        for (int i = 0; i < 24; i++) {
            double ang = i / 24.0 * Math.PI * 2;
            w.spawnParticles(pe, p.getX() + Math.cos(ang) * r * 0.8, p.getY() + 0.3, p.getZ() + Math.sin(ang) * r * 0.8, 2, 0.1, 0.1, 0.1, 0.01);
        }
    }

    static boolean exec(ServerPlayerEntity p, String cmd) {
        cmd = cmd == null ? "" : cmd.trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        if (cmd.isEmpty()) return false;
        MinecraftServer srv = p.getServer();
        if (srv == null) return false;
        srv.getCommandManager().executeWithPrefix(p.getCommandSource().withLevel(4).withSilent(), cmd);
        return true;
    }

    // ===================== cząstki / dźwięk / efekty =====================

    static Optional<RegistryEntry.Reference<StatusEffect>> effect(String id) {
        try {
            return Registries.STATUS_EFFECT.getEntry(Identifier.of(id));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    static ParticleEffect particle(String id) {
        try {
            ParticleType<?> t = Registries.PARTICLE_TYPE.get(Identifier.of(id));
            if (t instanceof ParticleEffect pe) return pe;
        } catch (Exception ignored) {
        }
        return ParticleTypes.SPLASH;
    }

    static void sound(ServerWorld w, Vec3d pos, String id) {
        if (id == null || id.isBlank()) return;
        try {
            SoundEvent s = Registries.SOUND_EVENT.get(Identifier.of(id));
            if (s != null) w.playSound(null, pos.x, pos.y, pos.z, s, SoundCategory.PLAYERS, 1f, 1f);
        } catch (Exception ignored) {
        }
    }

    // ===================== tick =====================

    public static void tick(MinecraftServer server) {
        Iterator<Proj> it = projs.iterator();
        while (it.hasNext()) {
            Proj pr = it.next();
            boolean alive;
            try {
                alive = step(pr);
            } catch (Exception e) {
                alive = false;
            }
            if (!alive) it.remove();
        }
        Iterator<Zone> zi = zones.iterator();
        while (zi.hasNext()) {
            Zone z = zi.next();
            boolean alive;
            try {
                alive = tickZone(z);
            } catch (Exception e) {
                alive = false;
            }
            if (!alive) zi.remove();
        }
        if (server.getTicks() % 10 == 0) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                try {
                    trigger(p, p.getMainHandStack(), 4, null);
                    trigger(p, p.getOffHandStack(), 4, null);
                } catch (Exception ignored) {
                }
            }
        }
    }

    static boolean step(Proj pr) {
        Ability a = pr.ab;
        ServerWorld w = pr.w;
        if (pr.owner == null || pr.owner.isRemoved()) return false;
        int sub = 4;
        Vec3d dv = pr.vel.multiply(1.0 / sub);
        for (int s = 0; s < sub; s++) {
            pr.pos = pr.pos.add(dv);
            BlockPos bp = BlockPos.ofFloored(pr.pos);
            BlockState bs = w.getBlockState(bp);
            if (!bs.getCollisionShape(w, bp).isEmpty()) {
                hit(pr, null);
                return false;
            }
            Box box = new Box(pr.pos, pr.pos).expand(Math.max(0.2, a.hitRadius));
            List<LivingEntity> es = w.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && e != pr.owner);
            if (!es.isEmpty()) {
                hit(pr, es.get(0));
                return false;
            }
        }
        w.spawnParticles(particle(a.particle), pr.pos.x, pr.pos.y, pr.pos.z, Math.max(1, a.count), 0.12, 0.12, 0.12, 0.01);
        pr.vel = pr.vel.add(0, -a.gravity, 0);
        pr.dist += pr.vel.length();
        pr.life++;
        return pr.dist <= a.range && pr.life < 400;
    }

    static void hit(Proj pr, LivingEntity e) {
        Ability a = pr.ab;
        ServerWorld w = pr.w;
        Vec3d at;
        if (e != null) {
            e.damage(w, w.getDamageSources().playerAttack(pr.owner), (float) a.damage);
            if (a.hitFire > 0) e.setOnFireFor((float) a.hitFire);
            if (a.hitEffect != null && !a.hitEffect.isBlank()) {
                Optional<RegistryEntry.Reference<StatusEffect>> o = effect(a.hitEffect);
                if (o.isPresent())
                    e.addStatusEffect(new StatusEffectInstance(o.get(), Math.max(1, a.hitEffectSec) * 20, Math.max(0, a.amplifier)));
            }
            at = e.getPos();
        } else {
            Vec3d back = pr.vel.lengthSquared() > 1e-6 ? pr.vel.normalize().multiply(0.6) : Vec3d.ZERO;
            at = pr.pos.subtract(back);
        }
        w.spawnParticles(particle(a.particle), at.x, at.y + 0.2, at.z, 20, 0.4, 0.2, 0.4, 0.05);
        sound(w, at, a.sound);
        if (a.explosion > 0) w.createExplosion(null, at.x, at.y, at.z, (float) a.explosion, World.ExplosionSourceType.NONE);
        if (a.puddleSec > 0) {
            Zone z = new Zone();
            z.w = w;
            z.pos = at;
            z.owner = pr.owner;
            z.ab = a;
            z.max = Math.max(1, (int) Math.round(a.puddleSec * 20));
            z.life = z.max;
            z.radius = Math.max(0.5, a.puddleRadius);
            zones.add(z);
        }
    }

    static boolean tickZone(Zone z) {
        z.life--;
        if (z.life <= 0) return false;
        double r = z.radius * ((double) z.life / z.max);
        if (r < 0.2) return false;
        ServerWorld w = z.w;
        ParticleEffect pe = particle(z.ab.particle);
        for (int i = 0; i < 3; i++) {
            double ang = Math.random() * Math.PI * 2, rr = Math.sqrt(Math.random()) * r;
            w.spawnParticles(pe, z.pos.x + Math.cos(ang) * rr, z.pos.y + 0.1, z.pos.z + Math.sin(ang) * rr, 1, 0, 0, 0, 0);
        }
        if (z.life % 10 == 0 && z.ab.puddleDmg > 0) {
            Box box = new Box(z.pos.x - r, z.pos.y - 0.5, z.pos.z - r, z.pos.x + r, z.pos.y + 1.8, z.pos.z + r);
            List<LivingEntity> es = w.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && e != z.owner);
            for (LivingEntity e : es) {
                double dx = e.getX() - z.pos.x, dz = e.getZ() - z.pos.z;
                if (dx * dx + dz * dz > r * r) continue;
                e.damage(w, w.getDamageSources().playerAttack(z.owner), (float) (z.ab.puddleDmg / 2.0));
            }
        }
        return true;
    }
}
