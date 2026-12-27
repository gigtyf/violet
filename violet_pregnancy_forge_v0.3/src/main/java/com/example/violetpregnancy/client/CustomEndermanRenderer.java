package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.EnderMan;

/**
 * Enderman renderer with the custom enderman skin for finished (preset) mobs.
 * Everything else stays vanilla; the own smooth body is drawn by {@link BodyFeaturesLayer}
 * and the vanilla cubes are hidden around the pass in PoseRenderer.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public class CustomEndermanRenderer extends EndermanRenderer {
    private static final ResourceLocation ENDER_CUSTOM = new ResourceLocation(VioletPregnancyMod.MODID, "textures/entity/enderman_custom.png");

    public CustomEndermanRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(EnderMan entity) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data != null && data.editorDone) return ENDER_CUSTOM;
        return super.getTextureLocation(entity);
    }
}
