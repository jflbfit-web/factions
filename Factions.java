package com.example.factions;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Factions.ID)
public class Factions {
    public static final String ID = "factions";
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredHolder<EntityType<?>, EntityType<FactionBot>> BOT =
            ENTITIES.register("bot", () -> EntityType.Builder.of(FactionBot::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).build("bot"));

    public Factions(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) ->
                e.put(BOT.get(), FactionBot.createAttributes().build()));
        if (FMLEnvironment.dist == Dist.CLIENT) FactionsClient.init(modBus);
        NeoForge.EVENT_BUS.addListener(this::commands);
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("settlement")
                .requires(s -> s.hasPermission(2))
                .then(side("villagers", false))
                .then(side("raiders", true)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> side(String name, boolean raider) {
        return Commands.literal(name).executes(ctx -> {
            CommandSourceStack src = ctx.getSource();
            FactionBot.Role[] team = {
                    FactionBot.Role.KING, FactionBot.Role.MERCHANT,
                    FactionBot.Role.WORKER, FactionBot.Role.WORKER,
                    FactionBot.Role.BUILDER, FactionBot.Role.BUILDER,
                    FactionBot.Role.SOLDIER, FactionBot.Role.SOLDIER, FactionBot.Role.SOLDIER};
            BlockPos base = BlockPos.containing(src.getPosition());
            for (int i = 0; i < team.length; i++) {
                FactionBot bot = BOT.get().spawn(src.getLevel(),
                        base.offset(i % 3 + 2, 0, i / 3 + 2), MobSpawnType.COMMAND);
                if (bot != null) bot.setup(raider, team[i]);
            }
            src.sendSuccess(() -> Component.literal("Поселение создано"), false);
            return 1;
        });
    }
}
