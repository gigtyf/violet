package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Render layer that adds {@link BodyFeatures} (breasts, belly, penis, ...) to any humanoid renderer.
 * Entities that are currently in a pose (PregnancyData#pose > 0) are drawn by {@link PosedRenderer}
 * instead, which renders the body features itself - so they are skipped here.
 */
public class BodyFeaturesLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    public static final ModelLayerLocation LAYER = BodyFeatures.LAYER;

    public BodyFeaturesLayer(LivingEntityRenderer<T, M> renderer, ModelPart root) {
        super(renderer);
        BodyFeatures.install(root);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data == null || data.pose > 0) return;
        BodyFeatures features = BodyFeatures.getShared();
        if (features == null) return;
        M parent = getParentModel();
        if (parent instanceof HumanoidModel<?> humanoid) {
            features.renderAll(poseStack, buffers, packedLight, entity, limbSwing, limbSwingAmount, ageInTicks, humanoid, partialTicks);
            return;
        }
        ModelPart body = findBodyPart(parent);
        if (body == null) return;
        features.render(poseStack, buffers, packedLight, entity, limbSwing, limbSwingAmount, ageInTicks, body);
    }

    private ModelPart findBodyPart(M model) {
        if (model instanceof HumanoidModel<?> humanoid) {
            return humanoid.body;
        }
        Class<?> clazz = model.getClass();
        while (clazz != null) {
            for (Field field : clazz.getDeclaredFields()) {
                if (field.getName().equals("body") && ModelPart.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        return (ModelPart) field.get(model);
                    } catch (Exception ignored) {
                        return null;
                    }
                }
            }
            clazz = clazz.getSuperclass();
        }
        return null;
    }
}
