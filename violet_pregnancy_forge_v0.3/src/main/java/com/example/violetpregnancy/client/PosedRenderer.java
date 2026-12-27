package com.example.violetpregnancy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Custom rig used while an entity is in a pose (PregnancyData#pose > 0). The vanilla pass is skipped
 * and the humanoid is drawn here:
 * <ul>
 *   <li>the whole body is swung around the hip axis (lean forward / lie on the back);</li>
 *   <li>arms, legs and head are individually counter-rotated so the pose looks like a real body pose:
 *       on all fours, kneeling behind, or on the back with knees up and legs apart;</li>
 *   <li>on a bed the lying body is aligned with the bed and centred on it.</li>
 * </ul>
 * Pose ids and the thrust frequency match {@code Scenes} on the server.
 */
public final class PosedRenderer {
    public static final int POSE_LYING = 1;
    public static final int POSE_BENT = 2;
    public static final int POSE_TOP = 3;
    /** Same value as Scenes.THRUST_SPEED (server-side thrust motion), so lean and movement stay in sync. */
    public static final double THRUST_SPEED = 0.32;

    private PosedRenderer() {}

    public static class Rig {
        public double lean = 0.0;
        public double drop = 0.0;
        public double shift = 0.0;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void render(LivingEntity entity, LivingEntityRenderer renderer, HumanoidModel<?> humanoid, int pose,
                              float partial, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float yaw = Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
        float headYaw = Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot);
        float netHeadYaw = headYaw - yaw;
        float headPitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
        float age = entity.tickCount + partial;
        double time = entity.tickCount + partial;
        float scale = entity instanceof Player ? 0.9375F : 1.0F;
        double hipHeight = 0.751D * scale;

        Rig rig = applyRig(humanoid, pose, time);
        if (pose == POSE_LYING) {
            rig.drop = 0.17D - hipHeight;
            BlockPos below = entity.blockPosition().below();
            BlockState state = mc.level.getBlockState(below);
            if (state.getBlock() instanceof BedBlock) {
                Direction facing = state.getValue(BedBlock.FACING);
                boolean isHead = state.getValue(BedBlock.PART) == BedPart.HEAD;
                BlockPos headPos = isHead ? below : below.relative(facing);
                BlockPos footPos = isHead ? below.relative(facing.getOpposite()) : below;
                yaw = facing.getOpposite().toYRot();
                Vec3 bedCenter = Vec3.atCenterOf(headPos).add(Vec3.atCenterOf(footPos)).scale(0.5D);
                Vec3 fwd = new Vec3(-Math.sin(Math.toRadians(yaw)), 0.0D, Math.cos(Math.toRadians(yaw)));
                // The body centre ends up ~0.15 blocks behind the entity's feet, so compensate for that.
                rig.shift = bedCenter.subtract(entity.position()).dot(fwd) - 0.15D;
            }
        } else if (pose == POSE_BENT) {
            rig.shift = Math.max(0.0D, Math.sin(time * THRUST_SPEED)) * 0.05D;
        } else {
            rig.drop = Math.max(0.0D, Math.sin(time * THRUST_SPEED + 1.2D)) * 0.05D;
        }

        EntityModel model = renderer.getModel();
        model.young = entity.isBaby();
        model.riding = false;
        model.attackTime = 0.0F;
        model.setupAnim(entity, 0.0F, 0.0F, age, netHeadYaw, headPitch);

        Vec3 up = toView(mc, 0.0D, 1.0D, 0.0D);
        double yawRad = Math.toRadians(yaw);
        Vec3 forward = toView(mc, -Math.sin(yawRad), 0.0D, Math.cos(yawRad));
        Vec3 axis = up.cross(forward);
        if (axis.lengthSqr() < 1.0E-5) {
            axis = new Vec3(1.0D, 0.0D, 0.0D);
        }
        axis = axis.normalize();

        poseStack.pushPose();
        // Swing the whole body around the hip height (poseStack origin is at the entity's feet).
        poseStack.translate(up.x * hipHeight, up.y * hipHeight, up.z * hipHeight);
        poseStack.mulPose(new Quaternionf().rotationAxis((float) rig.lean, (float) axis.x, (float) axis.y, (float) axis.z));
        if (rig.drop != 0.0D) {
            poseStack.translate(up.x * rig.drop, up.y * rig.drop, up.z * rig.drop);
        }
        if (rig.shift != 0.0D) {
            poseStack.translate(forward.x * rig.shift, 0.0D, forward.z * rig.shift);
        }
        // Same transform chain as LivingEntityRenderer#render.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        ResourceLocation texture = renderer.getTextureLocation(entity);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        BodyFeatures features = BodyFeatures.getShared();
        if (features != null) {
            features.render(poseStack, buffer, packedLight, entity, 0.0F, 0.0F, age, humanoid.body);
        }
        poseStack.popPose();
    }

    /** Sets per-limb rotations (called after the vanilla setupAnim) and returns the whole-body transform. */
    private static Rig applyRig(HumanoidModel<?> model, int pose, double time) {
        ModelPart head = model.head;
        ModelPart body = model.body;
        ModelPart rArm = model.rightArm;
        ModelPart lArm = model.leftArm;
        ModelPart rLeg = model.rightLeg;
        ModelPart lLeg = model.leftLeg;
        Rig rig = new Rig();
        body.xRot = 0.0F;
        body.yRot = 0.0F;
        body.zRot = 0.0F;
        switch (pose) {
            case POSE_LYING -> {
                // On the back: knees up and apart, arms spread out on the bed, chin towards the belly.
                rig.lean = -1.52D;
                rLeg.xRot = -0.85F;
                lLeg.xRot = -0.85F;
                rLeg.zRot = 0.40F;
                lLeg.zRot = -0.40F;
                rArm.xRot = -0.15F;
                lArm.xRot = -0.15F;
                rArm.zRot = 1.15F;
                lArm.zRot = -1.15F;
                head.xRot = 0.35F;
            }
            case POSE_BENT -> {
                // Bent over: torso horizontal, legs straight down, hands on the floor, head looking ahead.
                float a = 1.38F + (float) Math.sin(time * THRUST_SPEED) * 0.05F;
                rig.lean = a;
                rLeg.xRot = -a + 0.06F;
                lLeg.xRot = -a + 0.06F;
                rLeg.zRot = 0.12F;
                lLeg.zRot = -0.12F;
                rArm.xRot = -a + 0.18F;
                lArm.xRot = -a + 0.18F;
                rArm.zRot = 0.12F;
                lArm.zRot = -0.12F;
                head.xRot = -a * 0.85F;
            }
            default -> {
                // Topping: kneeling behind, leaning in on every thrust, hands reaching for the partner's hips.
                float a = 0.50F + (float) Math.sin(time * THRUST_SPEED + 1.2D) * 0.20F;
                rig.lean = a;
                rLeg.xRot = -a * 0.75F;
                lLeg.xRot = -a * 0.75F;
                rLeg.zRot = 0.22F;
                lLeg.zRot = -0.22F;
                rArm.xRot = -a - 0.95F;
                lArm.xRot = -a - 0.95F;
                rArm.zRot = 0.10F;
                lArm.zRot = -0.10F;
                head.xRot = -a * 0.4F;
            }
        }
        return rig;
    }

    /**
     * Converts a world-space direction into the space of the pose stack at the time of
     * RenderLivingEvent.Pre (camera rotation applied, origin at the entity's feet).
     */
    private static Vec3 toView(Minecraft mc, double x, double y, double z) {
        net.minecraft.client.Camera camera = mc.gameRenderer.getMainCamera();
        double cy = Math.toRadians(camera.getYRot() + 180.0);
        double cp = Math.toRadians(camera.getXRot());
        double x1 = x * Math.cos(cy) + z * Math.sin(cy);
        double z1 = -x * Math.sin(cy) + z * Math.cos(cy);
        double y2 = y * Math.cos(cp) - z1 * Math.sin(cp);
        double z2 = y * Math.sin(cp) + z1 * Math.cos(cp);
        return new Vec3(x1, y2, z2);
    }
}
