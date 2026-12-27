package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;

public class ViolettaRenderer extends LivingEntityRenderer<Violetta, HumanoidModel<Violetta>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(VioletPregnancyMod.MODID, "textures/entity/violetta.png");

    public ViolettaRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(Violetta entity) {
        return TEXTURE;
    }
}
