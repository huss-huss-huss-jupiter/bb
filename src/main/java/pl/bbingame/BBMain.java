package pl.bbingame;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

/** Część wspólna: komendy /bbgive, /bbreload i obsługa umiejętności (świat jednoosobowy i serwer Fabric). */
public class BBMain implements ModInitializer {
    @Override
    public void onInitialize() {
        ItemStore.ensure();

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> {
            dispatcher.register(CommandManager.literal("bbgive")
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
                                return 1;
                            })));
            dispatcher.register(CommandManager.literal("bbreload").executes(ctx -> {
                ItemStore.load();
                ctx.getSource().sendFeedback(() -> Text.literal("Przeładowano items.json"), false);
                return 1;
            }));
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
}
