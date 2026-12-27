package com.example.violetpregnancy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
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

/**
 * Custom rig used while an entity is in a pose (PregnancyData#pose > 0). The vanilla pass is skipped
 * and the humanoid is drawn here in model space only (no camera math), so the pose is always stable:
 * <ul>
 *   <li>the whole body is pitched around the hip (lean forward, lie on the back);</li>
 *   <li>the limbs are counter-rotated so feet/hands stay on the ground;</li>
 *   <li>on a bed the lying body is aligned with the bed and centred on it;</li>
 *   <li>the body drops to the floor (or the bed) so it never floats or sinks.</li>
 * </ul>
 * Pose ids and the thrust frequency match {@code Scenes} on the server.
 */
public final class PosedRenderer {
    public static final int POSE_LYING = 1;
    public static final int POSE_BENT = 2;
    public static final int POSE_TOP = 3;
    /** Same value as Scenes.THRUST_SPEED (server-side thrust motion), so lean and movement stay in sync. */
    public static final double THRUST_SPEED = 0.32;
    /** Height of the hip joint in model blocks (12 model pixels) above the model origin. */
    private static final double HIP = 0.75D;
    /** Height of the model origin above the ground inside the vanilla transform chain. */
    private static final double GROUND = 1.501D;
    /** Bed surface height (height of the bed collision shape). */
    private static final double BED_TOP = 0.5625D;

    private PosedRenderer() {}

    public static class Rig {
        public double lean = 0.0D;
        public double bob = 0.0D;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void render(LivingEntity entity, LivingEntityRenderer renderer, HumanoidModel<?> humanoid, int pose,
                              float partial, PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                              ResourceLocation texture) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float yaw = Mth.rotLerp(partial, entity.yRotO, entity.getYRot());
        float headYaw = Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot);
        float netHeadYaw = Mth.clamp(headYaw - yaw, -40.0F, 40.0F);
        float headPitch = Mth.lerp(partial, entity.xRotO, entity.getXRot());
        float age = entity.tickCount + partial;
        double time = entity.tickCount + partial;
        float scale = entity instanceof Player ? 0.9375F : 1.0F;

        // Where the body lies (floor or bed) and how far it has to move to sit on it.
        double surfaceY = 0.0D;
        double shift = 0.0D;
        if (pose == POSE_LYING) {
            BlockPos below = entity.blockPosition().below();
            BlockState state = mc.level.getBlockState(below);
            if (state.getBlock() instanceof BedBlock) {
                Direction facing = state.getValue(BedBlock.FACING);
                boolean isHead = state.getValue(BedBlock.PART) == BedPart.HEAD;
                BlockPos headPos = isHead ? below : below.relative(facing);
                BlockPos footPos = isHead ? below.relative(facing.getOpposite()) : below;
                yaw = facing.getOpposite().toYRot();
                Vec3 bedCenter = Vec3.atCenterOf(headPos).add(Vec3.atCenterOf(footPos)).scale(0.5D);
                Vec3 fwd = Vec3.directionFromRotation(0.0F, yaw);
                shift = bedCenter.subtract(entity.position()).dot(fwd) - 0.15D;
                surfaceY = BED_TOP;
            }
        }

        EntityModel model = renderer.getModel();
        model.young = entity.isBaby();
        model.riding = false;
        model.attackTime = 0.0F;
        model.setupAnim(entity, 0.0F, 0.0F, age, netHeadYaw, headPitch);

        Rig rig = applyRig(humanoid, pose, time);
        copyOverlayParts(humanoid);

        // Hip world height = scale * (GROUND - HIP - drop). Choose drop so the body rests on the surface.
        double drop;
        if (pose == POSE_LYING) {
            // Lying: the body centre (half thickness ~0.14) rests on the surface.
            drop = GROUND - HIP - (surfaceY + 0.14D) / scale;
        } else if (pose == POSE_TOP) {
            // Kneeling: hips just above the ground, lifted so the hips line up with the bent partner.
            drop = GROUND - HIP - 0.58D / scale;
        } else {
            // Bent over: legs are vertical, the hips stay at their normal height.
            drop = 0.0D;
        }

        poseStack.pushPose();
        // Same transform chain as LivingEntityRenderer#render: model space (x right, y down, -z front).
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0.0F, -GROUND, 0.0F);
        // Pitch the whole body around the hip joint.
        poseStack.translate(0.0D, HIP, 0.0D);
        poseStack.mulPose(Axis.XP.rotation((float) rig.lean));
        poseStack.translate(0.0D, -HIP, 0.0D);
        if (drop != 0.0D) poseStack.translate(0.0D, drop, 0.0D);
        if (shift != 0.0D) poseStack.translate(0.0D, 0.0D, -shift);
        if (rig.bob != 0.0D) poseStack.translate(0.0D, -rig.bob, 0.0D);

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        boolean ownBody = data != null && BodyFeatures.useOwnBody(entity, data);
        boolean[] saved = hideBodyParts(humanoid, ownBody);
        boolean[] savedHead = hideHeadParts(humanoid, ownBody);
        try {
            model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            if (ownBody) {
                RiggedBody.render(poseStack, buffer, packedLight, entity, data, humanoid, partial, rig.lean);
            } else {
                BodyFeatures features = BodyFeatures.getShared();
                if (features != null) {
                    features.render(poseStack, buffer, packedLight, entity, 0.0F, 0.0F, age, humanoid.body);
                }
            }
        } finally {
            restoreBodyParts(humanoid, saved);
            restoreHeadParts(humanoid, savedHead);
        }
        poseStack.popPose();
    }

    /** Hides the vanilla body cubes when our own rigged body is drawn instead. */
    public static boolean[] hideBodyParts(HumanoidModel<?> model, boolean hide) {
        boolean[] saved = {
                model.body.visible, model.rightArm.visible, model.leftArm.visible,
                model.rightLeg.visible, model.leftLeg.visible
        };
        if (hide) {
            model.body.visible = false;
            model.rightArm.visible = false;
            model.leftArm.visible = false;
            model.rightLeg.visible = false;
            model.leftLeg.visible = false;
            if (model instanceof PlayerModel<?> player) {
                player.jacket.visible = false;
                player.rightSleeve.visible = false;
                player.leftSleeve.visible = false;
                player.rightPants.visible = false;
                player.leftPants.visible = false;
            }
        }
        return saved;
    }

    /** Hides the vanilla cube head (and the player hat layer) when our smooth head is drawn instead. */
    public static boolean[] hideHeadParts(HumanoidModel<?> model, boolean hide) {
        boolean hatVisible = model instanceof PlayerModel<?> player && player.hat.visible;
        boolean[] saved = {model.head.visible, hatVisible};
        if (hide) {
            model.head.visible = false;
            if (model instanceof PlayerModel<?> player) player.hat.visible = false;
        }
        return saved;
    }

    public static void restoreHeadParts(HumanoidModel<?> model, boolean[] saved) {
        if (saved == null || saved.length < 2) return;
        model.head.visible = saved[0];
        if (model instanceof PlayerModel<?> player) player.hat.visible = saved[1];
    }

    public static void restoreBodyParts(HumanoidModel<?> model, boolean[] saved) {
        if (saved == null || saved.length < 5) return;
        model.body.visible = saved[0];
        model.rightArm.visible = saved[1];
        model.leftArm.visible = saved[2];
        model.rightLeg.visible = saved[3];
        model.leftLeg.visible = saved[4];
        if (model instanceof PlayerModel<?> player) {
            player.jacket.visible = true;
            player.rightSleeve.visible = true;
            player.leftSleeve.visible = true;
            player.rightPants.visible = true;
            player.leftPants.visible = true;
        }
    }

    /**
     * Sets the local limb rotations. All rotations are around the model X axis (pitch), so they simply add
     * up: total pitch of a limb = rig.lean + limb.xRot. 0 = pointing straight down, negative = forward,
     * positive = backward.
     */
    private static Rig applyRig(HumanoidModel<?> model, int pose, double time) {
        ModelPart head = model.head;
        ModelPart body = model.body;
        ModelPart rArm = model.rightArm;
        ModelPart lArm = model.leftArm;
        ModelPart rLeg = model.rightLeg;
        ModelPart lLeg = model.leftLeg;
        Rig rig = new Rig();
        setRot(head, 0.0F, 0.0F, 0.0F);
        setRot(body, 0.0F, 0.0F, 0.0F);
        setRot(rArm, 0.0F, 0.0F, 0.0F);
        setRot(lArm, 0.0F, 0.0F, 0.0F);
        setRot(rLeg, 0.0F, 0.0F, 0.0F);
        setRot(lLeg, 0.0F, 0.0F, 0.0F);
        switch (pose) {
            case POSE_LYING -> {
                // On the back: chest up, head on the pillow, knees slightly up and apart, arms along the body.
                rig.lean = -1.50D;
                rLeg.xRot = -0.45F;
                lLeg.xRot = -0.45F;
                rLeg.zRot = 0.26F;
                lLeg.zRot = -0.26F;
                rArm.xRot = 0.10F;
                lArm.xRot = 0.10F;
                rArm.zRot = 0.22F;
                lArm.zRot = -0.22F;
                head.xRot = 0.10F;
                rig.bob = Math.sin(time * 0.08D) * 0.008D;
            }
            case POSE_BENT -> {
                // Bent over: torso horizontal, legs straight down (feet planted), hands on the floor, head up.
                double thrust = Math.sin(time * THRUST_SPEED);
                rig.lean = 1.32D + thrust * 0.05D;
                float lean = (float) rig.lean;
                rLeg.xRot = -lean + 0.04F;
                lLeg.xRot = -lean + 0.04F;
                rLeg.zRot = 0.10F;
                lLeg.zRot = -0.10F;
                rArm.xRot = -lean - 0.05F;
                lArm.xRot = -lean - 0.05F;
                rArm.zRot = 0.12F;
                lArm.zRot = -0.12F;
                head.xRot = -lean + 0.15F;
            }
            default -> {
                // Topping: kneeling behind the partner, hips pushing in on every thrust, hands on the hips.
                double thrust = Math.sin(time * THRUST_SPEED);
                rig.lean = 0.46D + thrust * 0.14D;
                float lean = (float) rig.lean;
                rLeg.xRot = 0.80F - lean;
                lLeg.xRot = 0.80F - lean;
                rLeg.zRot = 0.20F;
                lLeg.zRot = -0.20F;
                rArm.xRot = -1.05F - lean;
                lArm.xRot = -1.05F - lean;
                rArm.zRot = 0.10F;
                lArm.zRot = -0.10F;
                head.xRot = -0.15F - lean;
            }
        }
        return rig;
    }

    private static void setRot(ModelPart part, float xRot, float yRot, float zRot) {
        if (part == null) return;
        part.xRot = xRot;
        part.yRot = yRot;
        part.zRot = zRot;
    }

    /** PlayerModel draws extra overlay boxes (sleeves, pants, jacket, hat) that copy the limb poses in setupAnim. */
    private static void copyOverlayParts(HumanoidModel<?> model) {
        if (!(model instanceof PlayerModel<?> player)) return;
        player.hat.copyFrom(player.head);
        player.jacket.copyFrom(player.body);
        player.leftSleeve.copyFrom(player.leftArm);
        player.rightSleeve.copyFrom(player.rightArm);
        player.leftPants.copyFrom(player.leftLeg);
        player.rightPants.copyFrom(player.rightLeg);
    }
}
