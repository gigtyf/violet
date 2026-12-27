package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;

/**
 * Extra "soft" body parts drawn on top of the vanilla humanoid model: breasts, nipples, belly, navel,
 * worms under the belly skin, ass, penis (shaft + glans + balls) and a clothed bulge when dressed.
 *
 * <p>All parts are smooth rounded meshes ({@link RoundMesh}) with detail textures (soft skin, belly
 * sheen, veins, areola, cloth) tinted with the skin colour of the character - so nothing is a blocky
 * cube any more and the parts always match the chosen skin (three player skins, zombie, enderman,
 * Violetta).</p>
 *
 * <p>Coordinate convention of the humanoid model: +Y goes DOWN (feet at y = 24), the character FACES
 * towards -Z, so every part that belongs to the front of the body has a NEGATIVE z offset. All the
 * numbers in this class are model pixels (1 px = 1/16 block).</p>
 */
public class BodyFeatures {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            new ResourceLocation(VioletPregnancyMod.MODID, "body_features"), "main");

    private static final ResourceLocation SOFT_TEX = tex("soft");
    private static final ResourceLocation BELLY_TEX = tex("belly");
    private static final ResourceLocation SHAFT_TEX = tex("shaft");
    private static final ResourceLocation GLANS_TEX = tex("glans");
    private static final ResourceLocation AREOLA_TEX = tex("areola");
    private static final ResourceLocation CLOTH_TEX = tex("cloth");

    /** Average skin colour of the three selectable nude skins (nude_0..2.png, measured from the PNGs). */
    private static final float[][] PLAYER_TINTS = {
            {0.929F, 0.792F, 0.686F},
            {0.902F, 0.714F, 0.584F},
            {0.757F, 0.541F, 0.412F}
    };

    private static BodyFeatures shared;
    private static boolean sharedSet = false;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/" + name + ".png");
    }

    public static void install(ModelPart root) {
        if (sharedSet) return;
        sharedSet = true;
        shared = new BodyFeatures();
    }

    public static BodyFeatures getShared() {
        return shared;
    }

    private BodyFeatures() {}

    /** No baked cubes any more - the parts are generated procedurally in {@link #render}. */
    public static LayerDefinition define() {
        return LayerDefinition.create(new MeshDefinition(), 16, 16);
    }

    /** Draws all extra parts, transformed to follow the vanilla "body" part of the parent model. */
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                       float limbSwing, float limbSwingAmount, float ageInTicks, ModelPart body) {
        renderExtra(poseStack, buffers, packedLight, entity, limbSwing, limbSwingAmount, ageInTicks, body);
    }

    /**
     * Full entry point: undressed players and Violetta get the own rigged body ({@link RiggedBody});
     * other mobs/players (dressed) keep the vanilla model plus the extra soft parts.
     */
    public void renderAll(PoseStack poseStack, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                          float limbSwing, float limbSwingAmount, float ageInTicks, HumanoidModel<?> model,
                          float partial) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data == null || model == null) return;
        if (useOwnBody(entity, data)) {
            RiggedBody.render(poseStack, buffers, packedLight, entity, data, model, partial, 0.0D);
            return;
        }
        renderExtra(poseStack, buffers, packedLight, entity, limbSwing, limbSwingAmount, ageInTicks, model.body);
    }

    /** True when the entity is drawn with our own rigged body instead of the vanilla body cubes. */
    public static boolean useOwnBody(LivingEntity entity, PregnancyData data) {
        if (entity instanceof Violetta) return true;
        if (!data.undressed) return false;
        return entity instanceof Player || entity instanceof Zombie || entity instanceof EnderMan;
    }

    /** Draws all extra parts, transformed to follow the vanilla "body" part of the parent model. */
    public void renderExtra(PoseStack poseStack, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                            float limbSwing, float limbSwingAmount, float ageInTicks, ModelPart body) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data == null || body == null) return;

        int stage = data.getStage();
        boolean naked = data.undressed;
        float[] skin = skinTint(entity, data);
        float sr = skin[0], sg = skin[1], sb = skin[2];

        VertexConsumer soft = buffers.getBuffer(RenderType.entityCutoutNoCull(SOFT_TEX));
        VertexConsumer bellyBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(BELLY_TEX));
        VertexConsumer shaftBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(SHAFT_TEX));
        VertexConsumer glansBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(GLANS_TEX));
        VertexConsumer areolaBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(AREOLA_TEX));
        VertexConsumer clothBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(CLOTH_TEX));

        poseStack.pushPose();
        poseStack.translate(body.x / 16.0F, body.y / 16.0F, body.z / 16.0F);
        poseStack.mulPose(new Quaternionf().rotationXYZ(body.xRot, body.yRot, body.zRot));
        poseStack.scale(body.xScale, body.yScale, body.zScale);

        // ---- Breasts (round, gentle jiggle while walking) ----
        if (data.bust > 0) {
            float bs = 0.5F + data.bust * 0.30F + stage * 0.06F + (data.lactating ? 0.08F : 0.0F);
            float bounce = (float) Math.sin(ageInTicks * 0.35F) * 0.10F * (0.35F + limbSwingAmount) * bs;
            float bx = 0.95F + 1.15F * bs;
            float by = 4.9F;
            float bz = -1.85F;
            float brx = 1.65F * bs;
            float bry = 1.70F * bs;
            float brz = 1.85F * bs;
            ellipsoid(poseStack, soft, packedLight, -bx, by + bounce, bz, brx, bry, brz, sr, sg, sb);
            ellipsoid(poseStack, soft, packedLight, bx, by - bounce, bz, brx, bry, brz, sr, sg, sb);

            // Areola (a pink cap hugging the breast) + nipple (tiny round tip).
            float areolaR = 0.55F + 0.28F * bs;
            float cone = (float) Math.asin(Math.min(0.85F, areolaR / brx));
            float ar = sr * 0.98F, ag = sg * 0.70F, ab = sb * 0.72F;
            cap(poseStack, areolaBuf, packedLight, -bx, by + bounce, bz - 0.03F,
                    brx * 1.02F, bry * 1.02F, brz * 1.02F, cone, ar, ag, ab);
            cap(poseStack, areolaBuf, packedLight, bx, by - bounce, bz - 0.03F,
                    brx * 1.02F, bry * 1.02F, brz * 1.02F, cone, ar, ag, ab);
            float nr = 0.34F * bs + 0.06F;
            float tr = sr * 0.94F, tg = sg * 0.56F, tb = sb * 0.60F;
            ellipsoid(poseStack, glansBuf, packedLight, -bx, by + bounce, bz - brz * 0.96F,
                    nr, nr, nr * 1.15F, tr, tg, tb);
            ellipsoid(poseStack, glansBuf, packedLight, bx, by - bounce, bz - brz * 0.96F,
                    nr, nr, nr * 1.15F, tr, tg, tb);
        }

        // ---- Belly (round, grows with the pregnancy) ----
        boolean bellyVisible = stage > 0 || data.inflation > 0.15 || data.cumInside > 5.0;
        float bs2 = bellyVisible
                ? Math.min(3.8F, 0.40F + stage * 0.27F + (float) Math.min(data.inflation, 2.0) * 0.35F)
                : 0.0F;
        float bcx = 0.0F, bcy = 9.9F, bcz = -0.3F;
        float blx = 2.15F * bs2, bly = 2.40F * bs2, blz = 2.60F * bs2;
        if (bellyVisible) {
            ellipsoid(poseStack, bellyBuf, packedLight, bcx, bcy, bcz, blx, bly, blz, sr, sg, sb);

            // Navel: a small darker bump on the front of the belly, pops out in later stages.
            float navR = 0.32F + stage * 0.045F;
            float navY = bcy + 0.55F * bs2;
            float fracY = 0.55F / 2.40F;
            float navZ = bcz - blz * (float) Math.sqrt(Math.max(0.05F, 1.0F - fracY * fracY));
            float pop = stage >= 4 ? 0.10F * (stage - 3) + (stage >= 7 ? (float) Math.sin(ageInTicks * 0.18F) * 0.06F : 0.0F) : 0.0F;
            ellipsoid(poseStack, glansBuf, packedLight, bcx, navY, navZ - 0.05F - pop,
                    navR, navR, navR * 1.1F, sr * 0.86F, sg * 0.66F, sb * 0.64F);
        }

        // ---- Ass / hips (round, wiggles while walking) ----
        if (data.hips > 0) {
            float as = 0.5F + data.hips * 0.30F;
            float wiggle = 1.0F + (float) Math.sin(limbSwing * 2.0F) * 0.06F * (0.5F + limbSwingAmount);
            float assBob = (float) Math.sin(ageInTicks * 0.30F) * 0.08F * limbSwingAmount;
            float a = as * wiggle;
            ellipsoid(poseStack, soft, packedLight, -1.95F, 11.3F + assBob, 1.55F,
                    2.0F * a, 2.1F * a, 1.9F * a, sr, sg, sb);
            ellipsoid(poseStack, soft, packedLight, 1.95F, 11.3F - assBob, 1.55F,
                    2.0F * a, 2.1F * a, 1.9F * a, sr, sg, sb);
        }

        // ---- Penis: round shaft + glans + balls when naked, cloth bulge when dressed ----
        boolean maleParts = data.hasPenis && (data.penisLength > 0 || data.penisGirth > 0 || data.balls > 0);
        if (maleParts && naked) {
            float g = 0.55F + data.penisGirth * 0.33F;
            float ls = 0.55F + data.penisLength * 0.42F;
            float sway = (float) Math.sin(limbSwing * 2.0F) * 0.08F * (0.4F + limbSwingAmount);
            float shaftRot = -1.28F + sway - (bellyVisible ? bs2 * 0.04F : 0.0F);
            float srad = 0.82F * g;
            float clen = 3.2F * ls;

            poseStack.pushPose();
            poseStack.translate(0.0F, 11.6F / 16.0F, -2.4F / 16.0F);
            poseStack.mulPose(Axis.XP.rotation(shaftRot));
            RoundMesh.capsule(poseStack, shaftBuf, packedLight, clen, srad, 4, 12,
                    sr * 0.97F, sg * 0.88F, sb * 0.84F, 1.0F);
            // Glans sits on the tip: its dark pole faces along the shaft.
            poseStack.pushPose();
            poseStack.translate(0.0F, (clen + 0.10F * g) / 16.0F, 0.0F);
            poseStack.mulPose(Axis.XP.rotation((float) (Math.PI / 2.0)));
            RoundMesh.ellipsoid(poseStack, glansBuf, packedLight, 0.98F * g, 0.98F * g, 1.20F * g, 6, 10,
                    sr * 0.98F, sg * 0.62F, sb * 0.64F, 1.0F);
            poseStack.popPose();
            poseStack.popPose();

            if (data.balls > 0) {
                float bsc = 0.5F + data.balls * 0.33F;
                float ballsX = 0.35F + bsc * 0.80F;
                float ballsY = 13.3F + bsc * 0.30F;
                float ballsBob = (float) Math.sin(limbSwing * 2.0F + 1.3F) * 0.08F * bsc * limbSwingAmount;
                float br = sr * 0.93F, bg = sg * 0.82F, bb = sb * 0.78F;
                ellipsoid(poseStack, soft, packedLight, -ballsX, ballsY + ballsBob, -1.65F,
                        1.12F * bsc, 1.22F * bsc, 1.18F * bsc, br, bg, bb);
                ellipsoid(poseStack, soft, packedLight, ballsX, ballsY - ballsBob, -1.65F,
                        1.12F * bsc, 1.22F * bsc, 1.18F * bsc, br, bg, bb);
            }
        }
        if (maleParts && !naked) {
            float bxr = 0.85F + data.penisGirth * 0.16F;
            float byr = 0.95F + data.penisLength * 0.12F;
            float bzr = 0.85F + (data.penisGirth + data.penisLength) * 0.10F;
            ellipsoid(poseStack, clothBuf, packedLight, 0.0F, 11.7F, -1.95F, bxr, byr, bzr,
                    0.50F, 0.32F, 0.84F);
        }

        // ---- Worms / pearls moving under the belly skin (zombie / enderman fathers) ----
        boolean zombieBulges = data.fatherType == 2 && stage >= 3;
        boolean enderBulges = data.fatherType == 3 && stage >= 5;
        if ((zombieBulges || enderBulges) && bellyVisible) {
            float phase = entity.getId() * 1.7F;
            float t1 = ageInTicks * 0.10F + phase;
            float t2 = ageInTicks * 0.07F + phase + 2.1F;
            float t3 = ageInTicks * 0.13F + phase + 4.4F;
            float wr = zombieBulges ? sr * 0.78F : sr * 0.86F;
            float wg = zombieBulges ? sg * 0.88F : sg * 0.74F;
            float wb = zombieBulges ? sb * 0.68F : sb * 0.96F;
            worm(poseStack, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, t1, wr, wg, wb);
            worm(poseStack, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, t2, wr, wg, wb);
            if (zombieBulges) {
                worm(poseStack, soft, packedLight, bcx, bcy, bcz, blx, bly, blz, t3, wr, wg, wb);
            }
        }

        poseStack.popPose();
    }

    private static void worm(PoseStack poseStack, VertexConsumer buf, int light,
                             float cx, float cy, float cz, float rx, float ry, float rz,
                             float angle, float red, float green, float blue) {
        float fx = (float) Math.cos(angle) * 0.55F;
        float fy = (float) Math.sin(angle) * 0.55F;
        float z = cz - rz * (float) Math.sqrt(Math.max(0.05F, 1.0F - fx * fx - fy * fy)) - 0.02F;
        ellipsoid(poseStack, buf, light, cx + fx * rx, cy + fy * ry, z, 1.35F, 1.0F, 0.85F, red, green, blue);
    }

    private static void ellipsoid(PoseStack poseStack, VertexConsumer buf, int light,
                                  float cx, float cy, float cz, float rx, float ry, float rz,
                                  float red, float green, float blue) {
        poseStack.pushPose();
        poseStack.translate(cx / 16.0F, cy / 16.0F, cz / 16.0F);
        RoundMesh.ellipsoid(poseStack, buf, light, rx, ry, rz, 7, 12, red, green, blue, 1.0F);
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

    /** Skin colour (r, g, b in 0..1) used to tint the body parts so they match the character's skin. */
    public static float[] skinTint(LivingEntity entity, PregnancyData data) {
        if (entity instanceof Player) {
            int tone = Math.floorMod(data.skinTone, PLAYER_TINTS.length);
            return PLAYER_TINTS[tone].clone();
        }
        if (entity instanceof Zombie) return new float[]{0.42F, 0.60F, 0.38F};
        if (entity instanceof EnderMan) return new float[]{0.10F, 0.09F, 0.14F};
        if (entity instanceof Violetta) return new float[]{0.64F, 0.58F, 0.80F};
        return new float[]{0.93F, 0.74F, 0.62F};
    }

    /** Hair colour for the smooth head: by player skin tone (redhead/blonde/brown), Violetta pink, mobs dark. */
    public static float[] hairTint(LivingEntity entity, PregnancyData data) {
        if (entity instanceof Player) {
            int tone = Math.floorMod(data.skinTone, PLAYER_TINTS.length);
            if (tone == 0) return new float[]{0.55F, 0.25F, 0.12F};
            if (tone == 1) return new float[]{0.85F, 0.70F, 0.35F};
            return new float[]{0.35F, 0.22F, 0.12F};
        }
        if (entity instanceof Violetta) return new float[]{0.75F, 0.30F, 0.70F};
        if (entity instanceof Zombie) return data != null && data.variant == 1
                ? new float[]{0.15F, 0.12F, 0.10F} : new float[]{0.20F, 0.25F, 0.15F};
        if (entity instanceof EnderMan) return new float[]{0.06F, 0.06F, 0.10F};
        return new float[]{0.40F, 0.25F, 0.15F};
    }
}
