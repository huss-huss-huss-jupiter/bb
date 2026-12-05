package pl.bbingame;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

import java.util.List;

/** Część wspólna: komendy /bbgive, /bbreload i obsługa umiejętności (świat jednoosobowy i serwer Fabric). */
public class BBMain implements ModInitializer {
    @Override
    public void onInitialize() {
        ItemStore.ensure();
        PermStore.ensure();

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            dispatcher.register(CommandManager.literal("bbgive").requires(src -> Perm.has(src, "bb.give"))
                    .then(CommandManager.argument("id", StringArgumentType.word())
                            .suggests((ctx, b) -> CommandSource.suggestMatching(ItemStore.ids(), b))
                            .executes(ctx -> {
                                String id = StringArgumentType.getString(ctx, "id");
                                ItemStore.ItemDef d = ItemStore.find(id);
                                if (d == null) {
                                    ctx.getSource().sendError(Text.literal("Nie ma przedmiotu: " + id));
                                    return 0;
                                }
                                ServerCommandSource src = ctx.getSource();
                                src.getServer().getCommandManager().executeWithPrefix(
                                        src.withLevel(4).withSilent(), ItemStore.giveCmd(d).substring(1));
                                ActivityLog.add(who(src) + " /bbgive " + id);
                                return 1;
                            })));
            dispatcher.register(CommandManager.literal("bbreload").requires(src -> Perm.has(src, "bb.admin")).executes(ctx -> {
                ItemStore.load();
                PermStore.load();
                ActivityLog.add(who(ctx.getSource()) + " /bbreload");
                ctx.getSource().sendFeedback(() -> Text.literal("Przeładowano items.json"), false);
                return 1;
            }));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            // /bblog [ile]
            dispatcher.register(CommandManager.literal("bblog").requires(src -> Perm.has(src, "bb.log"))
                    .executes(ctx -> showLog(ctx, 15))
                    .then(CommandManager.argument("n", IntegerArgumentType.integer(1, 100))
                            .executes(ctx -> showLog(ctx, IntegerArgumentType.getInteger(ctx, "n")))));

            // /bbperm give|deny|remove <gracz> <node>, /bbperm list [gracz], /bbperm default add|remove <node>
            var node = CommandManager.argument("node", StringArgumentType.word())
                    .suggests((ctx, b) -> CommandSource.suggestMatching(List.of("bb.use", "bb.give", "bb.log", "bb.admin", "bb.*", "bb.item.*"), b));
            dispatcher.register(CommandManager.literal("bbperm").requires(src -> Perm.has(src, "bb.admin"))
                    .then(CommandManager.literal("give").then(CommandManager.argument("player", EntityArgumentType.player())
                            .then(CommandManager.argument("node", StringArgumentType.word()).executes(ctx -> {
                                ServerPlayerEntity t = EntityArgumentType.getPlayer(ctx, "player");
                                String n = StringArgumentType.getString(ctx, "node");
                                PermStore.allow(t.getUuid(), t.getName().getString(), n);
                                return done(ctx, "Dano " + n + " dla " + t.getName().getString());
                            }))))
                    .then(CommandManager.literal("deny").then(CommandManager.argument("player", EntityArgumentType.player())
                            .then(CommandManager.argument("node", StringArgumentType.word()).executes(ctx -> {
                                ServerPlayerEntity t = EntityArgumentType.getPlayer(ctx, "player");
                                String n = StringArgumentType.getString(ctx, "node");
                                PermStore.deny(t.getUuid(), t.getName().getString(), n);
                                return done(ctx, "Zablokowano " + n + " dla " + t.getName().getString());
                            }))))
                    .then(CommandManager.literal("remove").then(CommandManager.argument("player", EntityArgumentType.player())
                            .then(CommandManager.argument("node", StringArgumentType.word()).executes(ctx -> {
                                ServerPlayerEntity t = EntityArgumentType.getPlayer(ctx, "player");
                                String n = StringArgumentType.getString(ctx, "node");
                                PermStore.remove(t.getUuid(), t.getName().getString(), n);
                                return done(ctx, "Usunięto wpis " + n + " dla " + t.getName().getString());
                            }))))
                    .then(CommandManager.literal("list")
                            .executes(ctx -> {
                                for (String l : List.of("Domyślne: " + PermStore.defaults()))
                                    ctx.getSource().sendFeedback(() -> Text.literal(l), false);
                                return 1;
                            })
                            .then(CommandManager.argument("player", EntityArgumentType.player()).executes(ctx -> {
                                ServerPlayerEntity t = EntityArgumentType.getPlayer(ctx, "player");
                                for (String l : PermStore.describe(t.getUuid()))
                                    ctx.getSource().sendFeedback(() -> Text.literal(l), false);
                                return 1;
                            })))
                    .then(CommandManager.literal("default")
                            .then(CommandManager.literal("add").then(node.executes(ctx -> {
                                String n = StringArgumentType.getString(ctx, "node");
                                PermStore.defaultAdd(n);
                                return done(ctx, "Domyślnie dla wszystkich: +" + n);
                            })))
                            .then(CommandManager.literal("remove").then(CommandManager.argument("node", StringArgumentType.word()).executes(ctx -> {
                                String n = StringArgumentType.getString(ctx, "node");
                                PermStore.defaultRemove(n);
                                return done(ctx, "Domyślnie dla wszystkich: -" + n);
                            })))));
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity sp) {
                AbilityRuntime.trigger(sp, player.getStackInHand(hand), sp.isSneaking() ? 1 : 0, null);
            }
            return ActionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity sp) {
                ItemStack st = player.getStackInHand(hand);
                LivingEntity victim = entity instanceof LivingEntity le ? le : null;
                AbilityRuntime.trigger(sp, st, 2, victim);
                AbilityRuntime.trigger(sp, st, 3, victim);
            }
            return ActionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity sp) {
                AbilityRuntime.trigger(sp, player.getStackInHand(hand), 2, null);
            }
            return ActionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(AbilityRuntime::tick);
    }

    static String who(ServerCommandSource s) {
        ServerPlayerEntity p = s.getPlayer();
        return p == null ? "konsola" : p.getName().getString();
    }

    static int done(CommandContext<ServerCommandSource> ctx, String msg) {
        ctx.getSource().sendFeedback(() -> Text.literal(msg), false);
        ActivityLog.add(who(ctx.getSource()) + ": " + msg);
        return 1;
    }

    static int showLog(CommandContext<ServerCommandSource> ctx, int n) {
        List<String> l = ActivityLog.last(n);
        if (l.isEmpty()) ctx.getSource().sendFeedback(() -> Text.literal("Dziennik jest pusty."), false);
        for (String line : l) ctx.getSource().sendFeedback(() -> Text.literal(line), false);
        return 1;
    }
}
