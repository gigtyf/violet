package com.example.violetpregnancy.client;

import com.example.violetpregnancy.ModEntities;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = com.example.violetpregnancy.VioletPregnancyMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}

    @SubscribeEvent
    public static void registerKeys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(ClientEvents.EDITOR_KEY);
        event.register(ClientEvents.BIRTH_KEY);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BodyFeaturesLayer.LAYER, BodyFeatures::define);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.VIOLETTA.get(), ViolettaRenderer::new);
        event.registerEntityRenderer(EntityType.ZOMBIE, CustomZombieRenderer::new);
        event.registerEntityRenderer(EntityType.ENDERMAN, CustomEndermanRenderer::new);
    }

    @SubscribeEvent
    @SuppressWarnings({"deprecation", "unchecked", "rawtypes"})
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        ModelPart root = event.getContext().bakeLayer(BodyFeaturesLayer.LAYER);
        for (String skin : event.getSkins()) {
            Object renderer = event.getSkin(skin);
            addTo(renderer, root);
        }
        Object zombie = event.getRenderer(EntityType.ZOMBIE);
        addTo(zombie, root);
        Object enderman = event.getRenderer(EntityType.ENDERMAN);
        addTo(enderman, root);
        // Replacement renderer used in "раздет" mode (draws the player with the nude skin).
        NudePlayerRenderer.install(new NudePlayerRenderer(event.getContext()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addTo(Object renderer, ModelPart root) {
        if (renderer instanceof LivingEntityRenderer) {
            LivingEntityRenderer living = (LivingEntityRenderer) renderer;
            RenderLayer layer = new BodyFeaturesLayer(living, root);
            living.addLayer(layer);
        }
    }
}
