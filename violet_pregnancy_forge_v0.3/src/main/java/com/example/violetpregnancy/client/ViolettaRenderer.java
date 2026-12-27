package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;

public class ViolettaRenderer extends LivingEntityRenderer<Violetta, HumanoidModel<Violetta>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(VioletPregnancyMod.MODID, "textures/entity/violetta.png");

    public ViolettaRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new BodyFeaturesLayer<>(this, context.bakeLayer(BodyFeaturesLayer.LAYER)));
    }

    @Override
    public void render(Violetta entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        // Violetta always uses the own rigged body (purple nude skin + removable hoodie/pants/panties/bra).
        HumanoidModel<Violetta> m = this.getModel();
        boolean[] saved = PosedRenderer.hideBodyParts(m, true);
        boolean[] savedHead = PosedRenderer.hideHeadParts(m, true);
        try {
            super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        } finally {
            PosedRenderer.restoreBodyParts(m, saved);
            PosedRenderer.restoreHeadParts(m, savedHead);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(Violetta entity) {
        return TEXTURE;
    }
}
