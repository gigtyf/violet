package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Zombie;

/**
 * Zombie renderer with the zombie-girl skin for female-variant mobs (variant 1).
 * Everything else (model, pose, layers) stays vanilla; the own smooth body is drawn by
 * {@link BodyFeaturesLayer} and the vanilla cubes are hidden around the pass in PoseRenderer.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public class CustomZombieRenderer extends ZombieRenderer {
    private static final ResourceLocation ZOMBIE_GIRL = new ResourceLocation(VioletPregnancyMod.MODID, "textures/entity/zombie_girl.png");

    public CustomZombieRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(Zombie entity) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data != null && data.editorDone && data.variant == 1) return ZOMBIE_GIRL;
        return super.getTextureLocation(entity);
    }
}
