package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import net.minecraft.world.phys.Vec3;

/**
 * Own rigged body: a full body built from smooth procedural meshes (torso, hips, butt, breasts,
 * belly with internal liquid, rounded arms/legs, detailed penis with soft/half/erect states, balls)
 * plus removable clothing layers for Violetta (hoodie, pants, panties, bra).
 *
 * <p>The blocky head (face + hair from the skin texture) still comes from the vanilla humanoid model,
 * while the vanilla body/arms/legs are hidden by the renderers. Each body part follows the bone
 * (ModelPart) rotation and is deformed by {@link BodyPhysics}: real spring masses driven by gravity,
 * movement and block collisions, and the belly liquid sloshes inside the belly.</p>
 */
public final class RiggedBody {
    private RiggedBody() {}

    private static final ResourceLocation SOFT = tex("soft");
    private static final ResourceLocation BELLY = tex("belly");
    private static final ResourceLocation SHAFT = tex("shaft");
    private static final ResourceLocation GLANS = tex("glans");
    private static final ResourceLocation AREOLA = tex("areola");
    private static final ResourceLocation CLOTH = tex("cloth");

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/" + name + ".png");
    }

    public static void render(PoseStack pose, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                              PregnancyData data, HumanoidModel<?> model, double partial, double lean) {
        if (model == null) return;
        float[] skin = BodyFeatures.skinTint(entity, data);
        float sr = skin[0], sg = skin[1], sb = skin[2];
        double tsec = (entity.tickCount + partial) / 20.0;
        BodyPhysics.State st = BodyPhysics.simulate(entity, partial, lean, tsec);

        boolean clothed = entity instanceof Violetta && !data.undressed;
        int stage = data.getStage();

        VertexConsumer soft = buffers.getBuffer(RenderType.entityCutoutNoCull(SOFT));
        VertexConsumer bellyBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(BELLY));
        VertexConsumer shaftBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(SHAFT));
        VertexConsumer glansBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(GLANS));
        VertexConsumer areolaBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(AREOLA));
        VertexConsumer clothBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(CLOTH));

        // Violetta outfit colours (cloth.png is greyscale, so tint = colour).
        float hoodR = 0.58F, hoodG = 0.34F, hoodB = 0.88F;   // purple hoodie
        float pantsR = 0.20F, pantsG = 0.19F, pantsB = 0.28F; // dark pants
        float braR = 0.96F, braG = 0.44F, braB = 0.74F;        // pink underwear

        // ================= TORSO =================
        pose.pushPose();
        pushPart(pose, model.body);

        float hipScale = 0.78F + data.hips * 0.11F;

        // core torso shapes
        ell(pose, soft, packedLight, 0.0F, 4.6F, 0.0F, 4.25F, 4.7F, 2.55F, sr, sg, sb, 1.0F);          // chest
        ell(pose, soft, packedLight, 0.0F, 2.5F, 0.0F, 4.95F, 2.15F, 2.35F, sr, sg, sb, 1.0F);          // shoulders
        ell(pose, soft, packedLight, 0.0F, 0.5F, 0.0F, 1.55F, 2.0F, 1.55F, sr, sg, sb, 1.0F);           // neck
        ell(pose, soft, packedLight, 0.0F, 8.8F, 0.15F, 3.85F + data.bust * 0.04F, 2.9F, 2.35F, sr, sg, sb, 1.0F); // waist
        ell(pose, soft, packedLight, 0.0F, 11.4F, 0.35F, 4.35F * hipScale, 3.15F, 2.95F * hipScale, sr, sg, sb, 1.0F); // pelvis
        // shoulders/hips skin blobs under the hoodie if clothed get covered below

        // ---- Breasts (soft physics masses + areola + nipple) ----
        Vec3 bl = st.off[BodyPhysics.BREAST_L];
        Vec3 br = st.off[BodyPhysics.BREAST_R];
        // Body horizontal -> breasts flatten against the chest and spread a little.
        float flat = (float) Math.abs(Math.sin(lean));
        float bs = 0.5F + data.bust * 0.30F + stage * 0.05F + (data.lactating ? 0.08F : 0.0F);
        float brx = 1.75F * bs * (1.0F + flat * 0.16F);
        float bry = 1.80F * bs;
        float brz = 1.95F * bs * (1.0F - flat * 0.12F);
        float bx = 0.95F + 1.20F * bs;
        float by = 5.35F;
        float bz = -2.10F;
        if (data.bust > 0) {
            float lx = -bx + (float) bl.x, ly = by + (float) bl.y, lz = bz + (float) bl.z;
            float rx2 = bx + (float) br.x, ry2 = by + (float) br.y, rz2 = bz + (float) br.z;
            if (clothed) {
                ell(pose, clothBuf, packedLight, lx, ly, lz, brx + 0.22F, bry + 0.22F, brz + 0.20F, hoodR, hoodG, hoodB, 1.0F);
                ell(pose, clothBuf, packedLight, rx2, ry2, rz2, brx + 0.22F, bry + 0.22F, brz + 0.20F, hoodR, hoodG, hoodB, 1.0F);
            } else {
                ell(pose, soft, packedLight, lx, ly, lz, brx, bry, brz, sr, sg, sb, 1.0F);
                ell(pose, soft, packedLight, rx2, ry2, rz2, brx, bry, brz, sr, sg, sb, 1.0F);
                float areolaR = 0.55F + 0.28F * bs;
                float cone = (float) Math.asin(Math.min(0.85F, areolaR / brx));
                float ar = sr * 0.98F, ag = sg * 0.70F, ab = sb * 0.72F;
                cap(pose, areolaBuf, packedLight, lx, ly, lz - 0.03F, brx * 1.02F, bry * 1.02F, brz * 1.02F, cone, ar, ag, ab);
                cap(pose, areolaBuf, packedLight, rx2, ry2, rz2 - 0.03F, brx * 1.02F, bry * 1.02F, brz * 1.02F, cone, ar, ag, ab);
                float nr = 0.34F * bs + 0.06F;
                float tr = sr * 0.94F, tg = sg * 0.56F, tb = sb * 0.60F;
                ell(pose, glansBuf, packedLight, lx, ly, lz - brz * 0.96F, nr, nr, nr * 1.15F, tr, tg, tb, 1.0F);
                ell(pose, glansBuf, packedLight, rx2, ry2, rz2 - brz * 0.96F, nr, nr, nr * 1.15F, tr, tg, tb, 1.0F);
            }
        }

        // ---- Belly: growing volume + internal liquid that sloshes ----
        boolean bellyVisible = stage > 0 || data.inflation > 0.15 || data.cumInside > 1.0;
        float bs2 = bellyVisible
                ? Math.min(4.1F, 0.40F + stage * 0.27F + (float) Math.min(data.inflation, 2.5) * 0.35F
                        + (float) Math.min(1.0, data.cumInside / Math.max(1.0, data.getCapacity())) * 0.55F)
                : 0.0F;
        Vec3 bel = st.off[BodyPhysics.BELLY];
        Vec3 liq = st.off[BodyPhysics.LIQUID];
        float bcx = (float) bel.x * 0.55F + (float) liq.x * 0.45F;
        float bcy = 9.75F + (float) bel.y * 0.5F + (float) liq.y * 0.35F;
        float bcz = -0.35F + (float) bel.z * 0.55F + (float) liq.z * 0.30F;
        float blx = 2.15F * bs2;
        float bly = 2.40F * bs2;
        float blz = 2.65F * bs2 * (1.0F - flat * 0.10F);
        if (bellyVisible) {
            if (clothed) {
                float cr = 0.0F;
                ell(pose, clothBuf, packedLight, bcx, bcy, bcz, blx + 0.42F, bly + 0.42F, blz + 0.40F, hoodR, hoodG, hoodB, 1.0F);
            } else {
                ell(pose, bellyBuf, packedLight, bcx, bcy, bcz, blx, bly, blz, sr, sg, sb, 1.0F);
                // Fluid shifted to one side: a second bulge that visibly moves with the sloshing liquid.
                float lx2 = bcx + (float) liq.x * 0.95F;
                float ly2 = bcy + (float) liq.y * 0.85F;
                float lz2 = bcz + (float) liq.z * 0.75F;
                ell(pose, bellyBuf, packedLight, lx2, ly2, lz2, blx * 0.68F, bly * 0.68F, blz * 0.68F, sr, sg, sb, 1.0F);

                // Navel pops out in late stages, pulses when heavily pregnant.
                float navR = 0.32F + stage * 0.045F;
                float navY = bcy + 0.55F * bs2;
                float fracY = 0.55F / 2.40F;
                float navZ = bcz - blz * (float) Math.sqrt(Math.max(0.05F, 1.0F - fracY * fracY));
                float pop = stage >= 4 ? 0.10F * (stage - 3) + (stage >= 7 ? (float) Math.sin(tsec * 3.5) * 0.06F : 0.0F) : 0.0F;
                ell(pose, glansBuf, packedLight, bcx, navY, navZ - 0.05F - pop,
                        navR, navR, navR * 1.1F, sr * 0.86F, sg * 0.66F, sb * 0.64F, 1.0F);

                // Worms / pearls moving under the belly skin (zombie / enderman fathers).
                boolean zombieBulges = data.fatherType == 2 && stage >= 3;
                boolean enderBulges = data.fatherType == 3 && stage >= 5;
                if (zombieBulges || enderBulges) {
                    float phase = entity.getId() * 1.7F;
                    float wr = zombieBulges ? sr * 0.78F : sr * 0.86F;
                    float wg = zombieBulges ? sg * 0.88F : sg * 0.74F;
                    float wb = zombieBulges ? sb * 0.68F : sb * 0.96F;
                    worm(pose, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, (float) (tsec * 2.0F + phase), wr, wg, wb);
                    worm(pose, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, (float) (tsec * 1.4F + phase + 2.1F), wr, wg, wb);
                    if (zombieBulges) {
                        worm(pose, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, (float) (tsec * 2.6F + phase + 4.4F), wr, wg, wb);
                    }
                }
            }
        }

        // ---- Butt / hips (soft physics masses) ----
        Vec3 btL = st.off[BodyPhysics.BUTT_L];
        Vec3 btR = st.off[BodyPhysics.BUTT_R];
        if (data.hips > 0) {
            float ax = 1.95F + 0.22F * data.hips;
            float arx = 2.35F * hipScale, ary = 2.45F * hipScale, arz = 2.25F * hipScale;
            float lx3 = -ax + (float) btL.x, ly3 = 12.0F + (float) btL.y, lz3 = 2.05F + (float) btL.z;
            float rx3 = ax + (float) btR.x, ry3 = 12.0F + (float) btR.y, rz3 = 2.05F + (float) btR.z;
            if (clothed) {
                ell(pose, clothBuf, packedLight, lx3, ly3, lz3, arx + 0.20F, ary + 0.20F, arz + 0.18F, pantsR, pantsG, pantsB, 1.0F);
                ell(pose, clothBuf, packedLight, rx3, ry3, rz3, arx + 0.20F, ary + 0.20F, arz + 0.18F, pantsR, pantsG, pantsB, 1.0F);
            } else {
                ell(pose, soft, packedLight, lx3, ly3, lz3, arx, ary, arz, sr, sg, sb, 1.0F);
                ell(pose, soft, packedLight, rx3, ry3, rz3, arx, ary, arz, sr, sg, sb, 1.0F);
            }
        }

        // ---- Penis: soft / half / erect driven by arousal, with pendulum physics ----
        boolean maleParts = data.hasPenis && (data.penisLength > 0 || data.penisGirth > 0 || data.balls > 0);
        if (maleParts) {
            float e = arousal(entity, data);
            float g = 0.55F + data.penisGirth * 0.30F;
            float rad = 0.62F * g * (0.86F + 0.20F * e);
            float total = (1.9F + data.penisLength * 0.92F) * (0.80F + 0.24F * e);
            // soft: hangs down-forward; half: 45 deg; erect: points forward.
            float rest = -0.30F - 1.12F * e - (float) Math.max(0.0, -lean) * 0.05F;
            BodyPhysics.setPenisStiffness(st, 26.0 + 320.0 * e * e, 3.5 + 18.0 * e);
            // belly pushes the penis down a bit in late pregnancy
            if (bellyVisible) rest -= Math.min(0.35F, bs2 * 0.07F);
            float ang = rest + (float) st.penisDev;
            float bend = (float) st.bend * (0.35F + 0.65F * (1.0F - e));

            // Balls first (behind/below the shaft).
            if (data.balls > 0 && !clothed) {
                float bsc = 0.5F + data.balls * 0.33F;
                float ballsX = 0.35F + bsc * 0.80F;
                Vec3 bo = st.off[BodyPhysics.BALLS];
                float bY = 13.1F + bsc * 0.28F + (float) bo.y;
                float bZ = 0.55F + (float) bo.z;
                float brr = sr * 0.93F, bgg = sg * 0.82F, bbb = sb * 0.78F;
                ell(pose, soft, packedLight, -ballsX + (float) bo.x, bY, bZ, 1.12F * bsc, 1.22F * bsc, 1.18F * bsc, brr, bgg, bbb, 1.0F);
                ell(pose, soft, packedLight, ballsX + (float) bo.x, bY, bZ, 1.12F * bsc, 1.22F * bsc, 1.18F * bsc, brr, bgg, bbb, 1.0F);
            }

            pose.pushPose();
            pose.translate(0.0F, 11.95F / 16.0F, -1.95F / 16.0F);
            float segLen = total / 3.0F;
            for (int i = 0; i < 3; i++) {
                float segAngle = i == 0 ? ang : bend;
                pose.mulPose(Axis.XP.rotation(segAngle));
                float r = rad * (1.0F - 0.06F * i);
                if (clothed) {
                    // trouser bulge around the shaft (only visible when soft and hanging inside pants)
                    RoundMesh.capsule(pose, clothBuf, packedLight, segLen, r + 0.30F, 3, 10, pantsR, pantsG, pantsB, 1.0F);
                } else {
                    RoundMesh.capsule(pose, shaftBuf, packedLight, segLen, r, 3, 12, sr * 0.97F, sg * 0.86F, sb * 0.84F, 1.0F);
                }
                pose.translate(0.0F, segLen / 16.0F, 0.0F);
            }
            if (!clothed) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotation((float) (Math.PI / 2.0)));
                RoundMesh.ellipsoid(pose, glansBuf, packedLight, rad * 1.08F, rad * 1.08F, rad * 1.32F, 6, 10,
                        sr * 0.98F, sg * 0.62F, sb * 0.64F, 1.0F);
                pose.popPose();
            }
            pose.popPose();
        }

        // ---- Violetta clothes: hoodie torso + panties ----
        if (clothed) {
            ell(pose, clothBuf, packedLight, 0.0F, 4.4F, 0.0F, 4.75F, 5.2F, 3.05F, hoodR, hoodG, hoodB, 1.0F); // hoodie torso
            ell(pose, clothBuf, packedLight, 0.0F, 2.4F, 0.05F, 5.35F, 2.35F, 2.65F, hoodR, hoodG, hoodB, 1.0F); // hoodie shoulders
            ell(pose, clothBuf, packedLight, 0.0F, 0.9F, 1.4F, 3.1F, 2.4F, 2.1F, hoodR, hoodG, hoodB, 1.0F); // hood behind neck
            ell(pose, clothBuf, packedLight, 0.0F, 8.6F, 0.15F, 4.15F + data.bust * 0.04F, 2.9F, 2.6F, hoodR, hoodG, hoodB, 1.0F);
            // pink panties band peeking on the hips
            ell(pose, clothBuf, packedLight, 0.0F, 11.9F, 0.45F, 4.55F * hipScale, 1.5F, 3.1F * hipScale, braR, braG, braB, 1.0F);
        }

        pose.popPose(); // end torso

        // ================= LEGS =================
        renderLeg(pose, soft, clothBuf, packedLight, model.rightLeg, sr, sg, sb, 1.0F, hipScale, clothed, pantsR, pantsG, pantsB);
        renderLeg(pose, soft, clothBuf, packedLight, model.leftLeg, sr, sg, sb, -1.0F, hipScale, clothed, pantsR, pantsG, pantsB);

        // ================= ARMS =================
        renderArm(pose, soft, clothBuf, packedLight, model.rightArm, sr, sg, sb, 1.0F, clothed, hoodR, hoodG, hoodB);
        renderArm(pose, soft, clothBuf, packedLight, model.leftArm, sr, sg, sb, -1.0F, clothed, hoodR, hoodG, hoodB);
    }

    private static void renderLeg(PoseStack pose, VertexConsumer soft, VertexConsumer clothBuf, int light,
                                  ModelPart leg, float sr, float sg, float sb, float side, float hipScale,
                                  boolean clothed, float pantsR, float pantsG, float pantsB) {
        if (leg == null) return;
        pose.pushPose();
        pushPart(pose, leg);
        float k = 0.86F + hipScale * 0.18F;
        if (clothed) {
            ell(pose, clothBuf, light, 0.0F, 4.6F, 0.0F, 2.25F * k + 0.22F, 4.7F, 2.35F * k + 0.22F, pantsR, pantsG, pantsB, 1.0F); // trouser thigh
            ell(pose, clothBuf, light, 0.0F, 9.6F, 0.15F, 1.78F + 0.22F, 4.3F, 1.88F + 0.22F, pantsR, pantsG, pantsB, 1.0F);        // trouser calf
        } else {
            ell(pose, soft, light, 0.0F, 4.6F, 0.0F, 2.25F * k, 4.7F, 2.35F * k, sr, sg, sb, 1.0F); // thigh
            ell(pose, soft, light, 0.0F, 9.6F, 0.15F, 1.78F, 4.3F, 1.88F, sr, sg, sb, 1.0F);         // calf
        }
        ell(pose, soft, light, 0.0F, 11.55F, -0.85F, 1.92F, 1.32F, 2.75F, sr, sg, sb, 1.0F);          // foot
        pose.popPose();
    }

    private static void renderArm(PoseStack pose, VertexConsumer soft, VertexConsumer clothBuf, int light,
                                  ModelPart arm, float sr, float sg, float sb, float side,
                                  boolean clothed, float hoodR, float hoodG, float hoodB) {
        if (arm == null) return;
        pose.pushPose();
        pushPart(pose, arm);
        if (clothed) {
            ell(pose, clothBuf, light, 0.0F, 0.9F, 0.0F, 2.45F, 2.5F, 2.45F, hoodR, hoodG, hoodB, 1.0F);   // sleeve shoulder
            ell(pose, clothBuf, light, 0.0F, 3.6F, 0.0F, 2.12F, 3.75F, 2.2F, hoodR, hoodG, hoodB, 1.0F);  // sleeve upper
            ell(pose, clothBuf, light, 0.0F, 8.1F, 0.0F, 1.92F, 3.45F, 2.0F, hoodR, hoodG, hoodB, 1.0F);  // sleeve forearm
            ell(pose, soft, light, 0.0F, 11.8F, 0.0F, 1.55F, 1.75F, 1.65F, sr, sg, sb, 1.0F);              // hand
        } else {
            ell(pose, soft, light, 0.0F, 0.9F, 0.0F, 2.15F, 2.25F, 2.2F, sr, sg, sb, 1.0F);   // shoulder
            ell(pose, soft, light, 0.0F, 3.6F, 0.0F, 1.85F, 3.6F, 1.95F, sr, sg, sb, 1.0F);   // upper arm
            ell(pose, soft, light, 0.0F, 8.1F, 0.0F, 1.65F, 3.3F, 1.75F, sr, sg, sb, 1.0F);   // forearm
            ell(pose, soft, light, 0.0F, 11.8F, 0.0F, 1.55F, 1.75F, 1.65F, sr, sg, sb, 1.0F); // hand
        }
        pose.popPose();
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

    private static void worm(PoseStack poseStack, VertexConsumer buf, int light,
                             float cx, float cy, float cz, float rx, float ry, float rz,
                             float angle, float red, float green, float blue) {
        float fx = (float) Math.cos(angle) * 0.55F;
        float fy = (float) Math.sin(angle) * 0.55F;
        float z = cz - rz * (float) Math.sqrt(Math.max(0.05F, 1.0F - fx * fx - fy * fy)) - 0.02F;
        ell(poseStack, buf, light, cx + fx * rx, cy + fy * ry, z, 1.35F, 1.0F, 0.85F, red, green, blue, 1.0F);
    }

    private static void ell(PoseStack poseStack, VertexConsumer buf, int light,
                            float cx, float cy, float cz, float rx, float ry, float rz,
                            float red, float green, float blue, float alpha) {
        poseStack.pushPose();
        poseStack.translate(cx / 16.0F, cy / 16.0F, cz / 16.0F);
        RoundMesh.ellipsoid(poseStack, buf, light, rx, ry, rz, 7, 12, red, green, blue, alpha);
        poseStack.popPose();
    }

    private static void cap(PoseStack poseStack, VertexConsumer buf, int light,
                            float cx, float cy, float cz, float rx, float ry, float rz, float cone,
                            float red, float green, float blue) {
        poseStack.pushPose();
        poseStack.translate(cx / 16.0F, cy / 16.0F, cz / 16.0F);
        RoundMesh.cap(poseStack, buf, light, rx, ry, rz, cone, 3, 14, red, green, blue, 1.0F);
        poseStack.popPose();
    }
}
