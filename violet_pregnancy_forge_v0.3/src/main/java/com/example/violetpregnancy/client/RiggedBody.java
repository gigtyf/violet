package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Own rigged body: drawn as ONE continuous smooth surface ({@link BodyMesh}) instead of glued-together
 * ellipsoids. Torso, arms, legs, breasts, belly, butt, penis and balls are separate signed-distance
 * primitives that are smooth-blended into a single closed mesh, so the body reads as one whole while
 * each soft part keeps its own weight mask and is deformed locally by {@link BodyPhysics}
 * (breast / butt compression on one side, belly + liquid slosh, balls, penis pendulum + bend,
 * limb swing around the joints).
 *
 * <p>The blocky head (face + hair from the skin texture) still comes from the vanilla humanoid model;
 * the vanilla body/arms/legs are hidden by the renderers. The mesh is cached per body configuration,
 * so per frame only the vertex deformation and the quad emission run.</p>
 */
public final class RiggedBody {
    private RiggedBody() {}

    private static final ResourceLocation SKIN = new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/skin.png");
    private static final BodyMesh.Pose POSE = new BodyMesh.Pose();
    private static final float PX = 1.0F / 16.0F;

    public static void render(PoseStack pose, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                              PregnancyData data, HumanoidModel<?> model, double partial, double lean) {
        if (model == null) return;
        float[] skin = BodyFeatures.skinTint(entity, data);
        float[] hair = BodyFeatures.hairTint(entity, data);
        int expr = (data.pose > 0 || data.lust > 55) ? 1 : (data.lust > 25 ? 2 : 0);
        double tsec = (entity.tickCount + partial) / 20.0;
        BodyPhysics.State st = BodyPhysics.simulate(entity, partial, lean, tsec);

        boolean clothed = entity instanceof Violetta && !data.undressed;
        int stage = data.getStage();
        float bs2 = bellySize(data, stage);
        BodyMesh.Mesh mesh = BodyMesh.get(data.bust, data.hips, data.lactating, bs2, clothed,
                data.hasPenis, data.penisLength, data.penisGirth, data.balls, skin[0], skin[1], skin[2],
                hair[0], hair[1], hair[2], expr);
        if (mesh == null) return;

        // ---- physics + limb pose -> per-vertex deformation ----
        BodyMesh.Pose p = POSE;
        for (int i = 0; i < BodyPhysics.COUNT; i++) {
            Vec3 o = st.off[i];
            p.soft[i * 3] = (float) o.x;
            p.soft[i * 3 + 1] = (float) o.y;
            p.soft[i * 3 + 2] = (float) o.z;
        }
        boolean maleParts = data.hasPenis && (data.penisLength > 0 || data.penisGirth > 0 || data.balls > 0);
        float e = arousal(entity, data);
        // soft: hangs down; half: 45 deg; erect: points forward.
        float rest = -0.30F - 1.12F * e - (float) Math.max(0.0, -lean) * 0.05F;
        if (bs2 > 0.0F) rest -= Math.min(0.35F, bs2 * 0.07F);   // belly pushes the shaft down
        BodyPhysics.setPenisStiffness(st, 26.0 + 320.0 * e * e, 3.5 + 18.0 * e);
        p.penAng = maleParts ? rest + (float) st.penisDev : 0.0F;
        p.penBend = maleParts ? (float) st.bend * (0.35F + 0.65F * (1.0F - e)) : 0.0F;

        ModelPart armR = model.rightArm, armL = model.leftArm;
        ModelPart legR = model.rightLeg, legL = model.leftLeg;
        p.armR = armR != null ? armR.xRot : 0.0F;
        p.armL = armL != null ? armL.xRot : 0.0F;
        p.legR = legR != null ? legR.xRot : 0.0F;
        p.legL = legL != null ? legL.xRot : 0.0F;
        p.armRz = armR != null ? armR.zRot : 0.0F;
        p.armLz = armL != null ? armL.zRot : 0.0F;
        p.legRz = legR != null ? legR.zRot : 0.0F;
        p.legLz = legL != null ? legL.zRot : 0.0F;
        p.headYaw = model.head != null ? -model.head.yRot : 0.0F;
        p.headPitch = model.head != null ? model.head.xRot : 0.0F;

        BodyMesh.deformAll(mesh, p);

        pose.pushPose();
        pushPart(pose, model.body);
        PoseStack.Pose ps = pose.last();
        Matrix4f mat = ps.pose();
        Matrix3f nmat = ps.normal();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int[] q = mesh.quads;
        boolean tallMob = entity instanceof EnderMan;
        for (int i = 0, n = mesh.qcount * 4; i < n; i++) {
            int v = q[i];
            float vy = mesh.fy[v];
            if (tallMob) {
                // Endermen are much taller than humans: stretch the weighted limbs (long legs
                // below the hip, longer arms below the shoulder) instead of scaling the torso.
                vy += mesh.wLeg[v] * Math.max(0.0F, vy - 12.0F) * 1.35F;
                vy += mesh.wArm[v] * Math.max(0.0F, vy - 3.0F) * 1.05F;
            }
            vc.vertex(mat, mesh.fx[v] * PX, vy * PX, mesh.fz[v] * PX)
                    .color(mesh.cr[v], mesh.cg[v], mesh.cb[v], 1.0F)
                    .uv(0.5F, 0.5F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(packedLight)
                    .normal(nmat, mesh.nx[v], mesh.ny[v], mesh.nz[v])
                    .endVertex();
        }
        pose.popPose();
    }

    /** Belly size factor (quantized so the cached mesh is reused for a few ticks while it grows). */
    public static float bellySize(PregnancyData data, int stage) {
        boolean visible = stage > 0 || data.inflation > 0.15 || data.cumInside > 1.0;
        if (!visible) return 0.0F;
        float bs2 = 0.40F + stage * 0.27F + (float) Math.min(data.inflation, 2.5) * 0.35F
                + (float) Math.min(1.0, data.cumInside / Math.max(1.0, data.getCapacity())) * 0.55F;
        if (bs2 > 4.1F) bs2 = 4.1F;
        return Math.round(bs2 * 10.0F) / 10.0F;
    }

    private static float arousal(LivingEntity entity, PregnancyData data) {
        float a = data.lust / 100.0F;
        if (data.pose > 0) a = Math.max(a, 0.88F);
        if (entity instanceof Violetta) a = Math.max(a, 0.38F);
        if (entity instanceof Zombie || entity instanceof EnderMan) a = Math.max(a, 0.15F);
        return Mth.clamp(a, 0.0F, 1.0F);
    }

    private static void pushPart(PoseStack pose, ModelPart part) {
        pose.translate(part.x / 16.0F, part.y / 16.0F, part.z / 16.0F);
        if (part.xRot != 0.0F || part.yRot != 0.0F || part.zRot != 0.0F) {
            pose.mulPose(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot));
        }
        pose.scale(part.xScale, part.yScale, part.zScale);
    }
}
