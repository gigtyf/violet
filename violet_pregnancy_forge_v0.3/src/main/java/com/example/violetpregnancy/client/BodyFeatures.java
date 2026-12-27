package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.Violetta;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;

/**
 * Extra "soft" body parts drawn on top of the vanilla humanoid model: breasts, nipples, belly, navel,
 * wormy bulges, ass, penis (shaft + glans + balls) and a clothed bulge when the character is dressed.
 *
 * <p>This class owns the baked model parts and can be used from two places: the {@link BodyFeaturesLayer}
 * (normal rendering) and {@link PosedRenderer} (the custom rig used while an entity is in a pose, where
 * the vanilla render pass is skipped).</p>
 *
 * <p>Coordinate convention of the humanoid model: +Y goes DOWN (feet at y = 24), the character FACES
 * towards -Z, so every part that belongs to the front of the body must have a NEGATIVE z offset.</p>
 */
public class BodyFeatures {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            new ResourceLocation(VioletPregnancyMod.MODID, "body_features"), "main");

    /**
     * One neutral (grey) shading texture for every soft body part. The actual skin colour comes from the
     * vertex tint, so the parts always match the skin of the character (three player skins, zombie,
     * enderman, Violetta) instead of using a fixed colour that clashes with it.
     */
    private static final ResourceLocation SHADE_TEX = new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/shade.png");
    private static final ResourceLocation BULGE_ZOMBIE_TEX = new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/bulge_zombie.png");
    private static final ResourceLocation BULGE_ENDER_TEX = new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/bulge_ender.png");

    /** Skin colour of the three selectable nude skins (matches average body colour of nude_0..2.png). */
    private static final float[][] PLAYER_TINTS = {
            {1.00F, 0.83F, 0.71F},
            {0.97F, 0.74F, 0.59F},
            {0.81F, 0.55F, 0.40F}
    };

    private static BodyFeatures shared;
    private static boolean sharedSet = false;

    private final ModelPart breastLeft;
    private final ModelPart breastRight;
    private final ModelPart nippleLeft;
    private final ModelPart nippleRight;
    private final ModelPart belly;
    private final ModelPart navel;
    private final ModelPart bulge1;
    private final ModelPart bulge2;
    private final ModelPart bulge3;
    private final ModelPart assLeft;
    private final ModelPart assRight;
    private final ModelPart shaft;
    private final ModelPart glans;
    private final ModelPart ballLeft;
    private final ModelPart ballRight;
    private final ModelPart clothBulge;

    /** Remembers the first baked root so posed rendering (which has no layer instance) can use it too. */
    public static void install(ModelPart root) {
        if (sharedSet) return;
        sharedSet = true;
        shared = new BodyFeatures(root);
    }

    public static BodyFeatures getShared() {
        return shared;
    }

    private BodyFeatures(ModelPart root) {
        breastLeft = root.getChild("breast_left");
        breastRight = root.getChild("breast_right");
        nippleLeft = root.getChild("nipple_left");
        nippleRight = root.getChild("nipple_right");
        belly = root.getChild("belly");
        navel = root.getChild("navel");
        bulge1 = root.getChild("bulge1");
        bulge2 = root.getChild("bulge2");
        bulge3 = root.getChild("bulge3");
        assLeft = root.getChild("ass_left");
        assRight = root.getChild("ass_right");
        shaft = root.getChild("shaft");
        glans = root.getChild("glans");
        ballLeft = root.getChild("ball_left");
        ballRight = root.getChild("ball_right");
        clothBulge = root.getChild("cloth_bulge");
    }

    public static LayerDefinition define() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // Breasts: pivot on the front of the chest, the cube hangs off it towards -Z.
        root.addOrReplaceChild("breast_left",
                CubeListBuilder.create().addBox(-1.75F, -1.5F, -1.5F, 3.5F, 3.0F, 3.0F),
                PartPose.offset(-2.2F, 4.6F, -2.0F));
        root.addOrReplaceChild("breast_right",
                CubeListBuilder.create().addBox(-1.75F, -1.5F, -1.5F, 3.5F, 3.0F, 3.0F),
                PartPose.offset(2.2F, 4.6F, -2.0F));
        root.addOrReplaceChild("nipple_left",
                CubeListBuilder.create().addBox(-0.4F, -0.4F, -0.4F, 0.8F, 0.8F, 0.8F),
                PartPose.offset(-2.2F, 4.6F, -3.5F));
        root.addOrReplaceChild("nipple_right",
                CubeListBuilder.create().addBox(-0.4F, -0.4F, -0.4F, 0.8F, 0.8F, 0.8F),
                PartPose.offset(2.2F, 4.6F, -3.5F));
        root.addOrReplaceChild("belly",
                CubeListBuilder.create().addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offset(0.0F, 9.8F, -2.2F));
        root.addOrReplaceChild("navel",
                CubeListBuilder.create().addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(0.0F, 10.4F, -5.2F));
        // Flat "worms" crawling under the belly skin.
        CubeListBuilder bulgeCube = CubeListBuilder.create().addBox(-0.8F, -0.8F, -0.45F, 1.6F, 1.6F, 0.9F);
        root.addOrReplaceChild("bulge1", bulgeCube, PartPose.offset(0.0F, 9.8F, -5.2F));
        root.addOrReplaceChild("bulge2", bulgeCube, PartPose.offset(1.0F, 10.2F, -5.2F));
        root.addOrReplaceChild("bulge3", bulgeCube, PartPose.offset(-1.0F, 9.4F, -5.2F));
        // Ass: pivot at the back of the pelvis, cube grows towards +Z.
        root.addOrReplaceChild("ass_left",
                CubeListBuilder.create().addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(-2.1F, 10.8F, 2.1F));
        root.addOrReplaceChild("ass_right",
                CubeListBuilder.create().addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(2.1F, 10.8F, 2.1F));
        // Shaft: grows along +Y from its pivot, rotated forward by -1.3 rad (xRot) so it points to -Z.
        root.addOrReplaceChild("shaft",
                CubeListBuilder.create().addBox(-0.8F, 0.0F, -0.8F, 1.6F, 4.6F, 1.6F),
                PartPose.offsetAndRotation(0.0F, 11.6F, -2.4F, -1.30F, 0.0F, 0.0F));
        // Glans: its own cube so it can use a different (rosier) texture; position is computed in render().
        root.addOrReplaceChild("glans",
                CubeListBuilder.create().addBox(-1.0F, -1.2F, -1.0F, 2.0F, 2.4F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 11.6F, -2.4F, -1.30F, 0.0F, 0.0F));
        root.addOrReplaceChild("ball_left",
                CubeListBuilder.create().addBox(-1.2F, -1.2F, -1.2F, 2.4F, 2.4F, 2.4F),
                PartPose.offset(-1.15F, 13.4F, -1.7F));
        root.addOrReplaceChild("ball_right",
                CubeListBuilder.create().addBox(-1.2F, -1.2F, -1.2F, 2.4F, 2.4F, 2.4F),
                PartPose.offset(1.15F, 13.4F, -1.7F));
        // Bulge in the trousers for the dressed state (cloth texture).
        root.addOrReplaceChild("cloth_bulge",
                CubeListBuilder.create().addBox(-1.3F, -1.2F, -2.2F, 2.6F, 2.4F, 2.2F),
                PartPose.offset(0.0F, 11.9F, -2.0F));
        return LayerDefinition.create(mesh, 16, 16);
    }

    /** Draws all extra parts, transformed to follow the vanilla "body" part of the parent model. */
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, LivingEntity entity,
                       float limbSwing, float limbSwingAmount, float ageInTicks, ModelPart body) {
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data == null || body == null) return;

        int stage = data.getStage();
        boolean naked = data.undressed;

        // ---- Breasts (jiggle while walking) ----
        float breastScale = data.bust <= 0 ? 0.0F : 0.5F + data.bust * 0.30F + stage * 0.06F + (data.lactating ? 0.08F : 0.0F);
        float bounce = (float) Math.sin(ageInTicks * 0.35F) * 0.12F * (0.35F + limbSwingAmount);
        float breastX = 1.1F + breastScale * 0.95F;
        float breastYLeft = 4.6F + bounce * breastScale;
        float breastYRight = 4.6F - bounce * breastScale;
        setPart(breastLeft, -breastX, breastYLeft, -2.0F, breastScale, breastScale, breastScale, data.bust > 0);
        setPart(breastRight, breastX, breastYRight, -2.0F, breastScale, breastScale, breastScale, data.bust > 0);

        float nippleScale = 0.8F + data.bust * 0.12F;
        float nippleZ = -2.0F - 1.5F * breastScale - 0.3F;
        setPart(nippleLeft, -breastX, breastYLeft, nippleZ, nippleScale, nippleScale, nippleScale, naked && data.bust > 0);
        setPart(nippleRight, breastX, breastYRight, nippleZ, nippleScale, nippleScale, nippleScale, naked && data.bust > 0);

        // ---- Belly ----
        boolean bellyVisible = stage > 0 || data.inflation > 0.15 || data.cumInside > 5.0;
        float bellyScale = bellyVisible ? Math.min(3.8F, 0.40F + stage * 0.27F + (float) Math.min(data.inflation, 2.0) * 0.35F) : 0.0F;
        float bellyPivotZ = -2.2F;
        float bellyFrontZ = bellyPivotZ - 3.0F * bellyScale;
        setPart(belly, 0.0F, 9.8F, bellyPivotZ, bellyScale, bellyScale * 0.97F, bellyScale, bellyVisible);

        // ---- Navel: pops out from stage 4 and pulses from stage 7 ----
        float navelPop = stage >= 4 ? (stage - 3) * 0.35F + (stage >= 7 ? (float) Math.sin(ageInTicks * 0.18F) * 0.18F : 0.0F) : 0.0F;
        float navelScale = stage >= 4 ? 0.7F + stage * 0.13F : 0.0F;
        setPart(navel, 0.0F, 10.4F, bellyFrontZ - 0.25F - navelPop, navelScale, navelScale, 0.7F + stage * 0.08F, bellyVisible && stage >= 4);

        // ---- Ass / hips (wiggle while walking) ----
        float assScale = data.hips <= 0 ? 0.0F : 0.5F + data.hips * 0.30F;
        float assWiggle = 1.0F + (float) Math.sin(limbSwing * 2.0F) * 0.07F * (0.5F + limbSwingAmount);
        float assBob = (float) Math.sin(ageInTicks * 0.30F) * 0.10F * limbSwingAmount;
        float ass = assScale * assWiggle;
        setPart(assLeft, -2.1F, 10.8F + assBob, 2.1F, ass, ass, ass, data.hips > 0);
        setPart(assRight, 2.1F, 10.8F - assBob, 2.1F, ass, ass, ass, data.hips > 0);

        // ---- Penis: shaft + glans + balls when naked, bulge in the clothes when dressed ----
        boolean maleParts = data.hasPenis && (data.penisLength > 0 || data.penisGirth > 0 || data.balls > 0);
        boolean exposed = maleParts && naked;
        float girthScale = 0.55F + data.penisGirth * 0.33F;
        float lengthScale = 0.55F + data.penisLength * 0.42F;
        float ballScale = 0.5F + data.balls * 0.33F;
        float sway = (float) Math.sin(limbSwing * 2.0F) * 0.10F * (0.4F + limbSwingAmount);
        float shaftRot = -1.28F + sway - (bellyVisible ? bellyScale * 0.05F : 0.0F);
        float shaftY = 11.6F;
        float shaftZ = -2.4F;
        setPartRot(shaft, 0.0F, shaftY, shaftZ, girthScale, lengthScale, girthScale, shaftRot, exposed);
        // Tip of the (scaled) shaft, so the glans sits exactly on the end of it.
        float shaftLen = 4.6F * lengthScale;
        float glansY = shaftY + shaftLen * (float) Math.cos(shaftRot);
        float glansZ = shaftZ + shaftLen * (float) Math.sin(shaftRot);
        setPartRot(glans, 0.0F, glansY, glansZ, girthScale * 1.12F, 1.0F, girthScale * 1.12F, shaftRot, exposed);
        float ballsBob = (float) Math.sin(limbSwing * 2.0F + 1.3F) * 0.10F * ballScale * limbSwingAmount;
        float ballsX = 0.35F + ballScale * 0.72F;
        float ballsY = 13.3F + ballScale * 0.3F;
        setPart(ballLeft, -ballsX, ballsY + ballsBob, -1.7F, ballScale, ballScale, ballScale, exposed && data.balls > 0);
        setPart(ballRight, ballsX, ballsY - ballsBob, -1.7F, ballScale, ballScale, ballScale, exposed && data.balls > 0);

        boolean clothedBulge = maleParts && !naked;
        float bulgeDepth = 0.75F + data.penisLength * 0.13F + data.penisGirth * 0.10F;
        setPart(clothBulge, 0.0F, 11.9F, -2.0F, 0.8F + data.penisGirth * 0.13F, 0.8F + data.penisLength * 0.08F,
                bulgeDepth, clothedBulge);

        // ---- Worms / ender pearls under the skin of the belly ----
        boolean zombieBulges = data.fatherType == 2 && stage >= 3;
        boolean enderBulges = data.fatherType == 3 && stage >= 5;
        boolean bulgesVisible = (zombieBulges || enderBulges) && bellyVisible;
        float phase = entity.getId() * 1.7F;
        float t1 = ageInTicks * 0.10F + phase;
        float t2 = ageInTicks * 0.07F + phase + 2.1F;
        float t3 = ageInTicks * 0.13F + phase + 4.4F;
        float bulgeZ = bellyFrontZ - 0.15F;
        float bulgeR = 3.0F * bellyScale * 0.78F;
        setBulge(bulge1, (float) Math.sin(t1) * bulgeR, 9.8F + (float) Math.cos(t1) * bulgeR, bulgeZ, bulgesVisible);
        setBulge(bulge2, (float) Math.sin(t2) * bulgeR, 9.8F + (float) Math.cos(t2) * bulgeR, bulgeZ, bulgesVisible);
        setBulge(bulge3, (float) Math.sin(t3) * bulgeR, 9.8F + (float) Math.cos(t3) * bulgeR, bulgeZ,
                bulgesVisible && zombieBulges);

        // One texture + per-part vertex tint: every part gets the skin colour of this entity.
        float[] skin = skinTint(entity, data);
        float sr = skin[0], sg = skin[1], sb = skin[2];
        float[] nippleTint = {sr * 0.95F, sg * 0.60F, sb * 0.64F};
        float[] tipTint = {sr * 0.97F, sg * 0.56F, sb * 0.60F};
        float[] clothTint = {0.42F, 0.24F, 0.74F};
        VertexConsumer bodyBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(SHADE_TEX));
        ResourceLocation bulgeTex = data.fatherType == 3 ? BULGE_ENDER_TEX : BULGE_ZOMBIE_TEX;
        VertexConsumer bulgeBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(bulgeTex));

        poseStack.pushPose();
        poseStack.translate(body.x / 16.0F, body.y / 16.0F, body.z / 16.0F);
        poseStack.mulPose(new Quaternionf().rotationXYZ(body.xRot, body.yRot, body.zRot));
        poseStack.scale(body.xScale, body.yScale, body.zScale);

        float[] neutral = {1.0F, 1.0F, 1.0F};
        renderPart(breastLeft, poseStack, bodyBuf, packedLight, sr, sg, sb);
        renderPart(breastRight, poseStack, bodyBuf, packedLight, sr, sg, sb);
        renderPart(belly, poseStack, bodyBuf, packedLight, sr, sg, sb);
        renderPart(assLeft, poseStack, bodyBuf, packedLight, sr, sg, sb);
        renderPart(assRight, poseStack, bodyBuf, packedLight, sr, sg, sb);
        renderPart(clothBulge, poseStack, bodyBuf, packedLight, clothTint[0], clothTint[1], clothTint[2]);
        renderPart(shaft, poseStack, bodyBuf, packedLight, sr * 0.96F, sg * 0.88F, sb * 0.85F);
        renderPart(glans, poseStack, bodyBuf, packedLight, tipTint[0], tipTint[1], tipTint[2]);
        renderPart(ballLeft, poseStack, bodyBuf, packedLight, sr * 0.94F, sg * 0.84F, sb * 0.80F);
        renderPart(ballRight, poseStack, bodyBuf, packedLight, sr * 0.94F, sg * 0.84F, sb * 0.80F);
        renderPart(nippleLeft, poseStack, bodyBuf, packedLight, nippleTint[0], nippleTint[1], nippleTint[2]);
        renderPart(nippleRight, poseStack, bodyBuf, packedLight, nippleTint[0], nippleTint[1], nippleTint[2]);
        renderPart(navel, poseStack, bodyBuf, packedLight, nippleTint[0], nippleTint[1], nippleTint[2]);
        renderPart(bulge1, poseStack, bulgeBuf, packedLight, neutral[0], neutral[1], neutral[2]);
        renderPart(bulge2, poseStack, bulgeBuf, packedLight, neutral[0], neutral[1], neutral[2]);
        renderPart(bulge3, poseStack, bulgeBuf, packedLight, neutral[0], neutral[1], neutral[2]);

        poseStack.popPose();
    }

    private static void setBulge(ModelPart part, float x, float y, float z, boolean visible) {
        setPart(part, x, y, z, 1.0F, 1.0F, 1.0F, visible);
    }

    private static void setPart(ModelPart part, float x, float y, float z, float sx, float sy, float sz, boolean visible) {
        part.x = x;
        part.y = y;
        part.z = z;
        part.xScale = sx;
        part.yScale = sy;
        part.zScale = sz;
        part.visible = visible && sx > 0.01F && sy > 0.01F && sz > 0.01F;
    }

    private static void setPartRot(ModelPart part, float x, float y, float z, float sx, float sy, float sz,
                                   float xRot, boolean visible) {
        part.x = x;
        part.y = y;
        part.z = z;
        part.xRot = xRot;
        part.xScale = sx;
        part.yScale = sy;
        part.zScale = sz;
        part.visible = visible && sx > 0.01F && sy > 0.01F && sz > 0.01F;
    }

    /** Skin colour (r, g, b in 0..1) used to tint the body parts so they match the character's skin. */
    public static float[] skinTint(LivingEntity entity, PregnancyData data) {
        if (entity instanceof Player) {
            int tone = Math.floorMod(data.skinTone, PLAYER_TINTS.length);
            return PLAYER_TINTS[tone].clone();
        }
        if (entity instanceof Zombie) return new float[]{0.46F, 0.64F, 0.42F};
        if (entity instanceof EnderMan) return new float[]{0.13F, 0.11F, 0.17F};
        if (entity instanceof Violetta) return new float[]{0.83F, 0.76F, 0.98F};
        return new float[]{0.93F, 0.74F, 0.62F};
    }

    private static void renderPart(ModelPart part, PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                   float red, float green, float blue) {
        if (part.visible) {
            part.render(poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1.0F);
        }
    }
}
