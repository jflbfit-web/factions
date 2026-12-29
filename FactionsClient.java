package com.example.factions;

import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

final class FactionsClient {
    static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(Factions.BOT.get(), Renderer::new));
    }

    private static class Renderer extends MobRenderer<FactionBot, VillagerModel<FactionBot>> {
        private static final ResourceLocation VILLAGER =
                ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
        private static final ResourceLocation RAIDER =
                ResourceLocation.withDefaultNamespace("textures/entity/illager/pillager.png");

        Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, new VillagerModel<>(ctx.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(FactionBot bot) {
            return bot.isRaider() ? RAIDER : VILLAGER;
        }
    }
}
