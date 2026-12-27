package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Replacement renderer for the player in "раздет" mode: the same player model, but drawn with a nude
 * skin instead of the player's own skin, so the clothes really come off. The skin tone (0-2) and hair
 * colour (0-3) are chosen in the body editor and come from PregnancyData.
 */
public class NudePlayerRenderer extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Three fixed nude skins (skin + hair baked together), chosen in the body editor. */
    private static final int SKINS = 3;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[SKINS];

    static {
        for (int t = 0; t < SKINS; t++) {
            TEXTURES[t] = new ResourceLocation(VioletPregnancyMod.MODID, "textures/entity/nude_" + t + ".png");
        }
    }

    private static NudePlayerRenderer instance;
    private static boolean rendering = false;

    public NudePlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.addLayer(new BodyFeaturesLayer<>(this, context.bakeLayer(BodyFeaturesLayer.LAYER)));
    }

    public static void install(NudePlayerRenderer renderer) {
        instance = renderer;
    }

    /** True while the nude renderer itself is drawing (guards against infinite recursion). */
    public static boolean isActive() {
        return rendering;
    }

    public static boolean shouldReplace(AbstractClientPlayer player) {
        if (instance == null) return false;
        return PregnancyCapability.get(player).map(data -> data.undressed).orElse(false);
    }

    public static void renderNude(AbstractClientPlayer player, float partialTick, PoseStack poseStack,
                                  MultiBufferSource buffer, int packedLight) {
        if (instance == null) return;
        rendering = true;
        try {
            instance.render(player, player.getYRot(), partialTick, poseStack, buffer, packedLight);
        } finally {
            rendering = false;
        }
    }

    public static ResourceLocation textureFor(PregnancyData data) {
        return TEXTURES[Math.floorMod(data.skinTone, SKINS)];
    }

    @Override
    public void render(AbstractClientPlayer entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        // Own rigged body is drawn by BodyFeaturesLayer, so hide the vanilla body cubes (head/hat stay).
        PlayerModel<AbstractClientPlayer> m = this.getModel();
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
    public ResourceLocation getTextureLocation(AbstractClientPlayer entity) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        return data == null ? TEXTURES[0] : textureFor(data);
    }
}
