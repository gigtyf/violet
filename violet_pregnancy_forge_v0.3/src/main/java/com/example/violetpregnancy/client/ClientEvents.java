package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = com.example.violetpregnancy.VioletPregnancyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEvents {
    public static final net.minecraft.client.KeyMapping EDITOR_KEY = new net.minecraft.client.KeyMapping(
            "key.violetpregnancy.editor", com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, "key.categories.violetpregnancy");
    public static final net.minecraft.client.KeyMapping BIRTH_KEY = new net.minecraft.client.KeyMapping(
            "key.violetpregnancy.birth", com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.violetpregnancy");

    private ClientEvents() {}

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        if (EDITOR_KEY.consumeClick()) {
            mc.setScreen(new EditorScreen());
            return;
        }
        if (BIRTH_KEY.consumeClick()) {
            PregnancyCapability.get(mc.player).ifPresent(data -> {
                if (data.getStage() != 10) {
                    mc.player.displayClientMessage(Component.literal("Ритуал родов доступен только на стадии 10 (сейчас: " + data.getStage() + ").")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return;
                }
                boolean onBed = mc.level != null && mc.level.getBlockState(mc.player.blockPosition().below()).is(Blocks.RED_BED);
                boolean onFloor = mc.level != null && !mc.level.getBlockState(mc.player.blockPosition().below()).isAir();
                if (!onBed && !onFloor) {
                    mc.player.displayClientMessage(Component.literal("Для родов нужно лечь на кровать или на пол!")
                            .withStyle(ChatFormatting.RED), true);
                    return;
                }
                mc.setScreen(new BirthScreen(0));
            });
        }
    }

    private static final ResourceLocation FP_SKIN = new ResourceLocation(VioletPregnancyMod.MODID, "textures/body/skin.png");
    private static final BodyMesh.Pose FP_POSE = new BodyMesh.Pose();

    /**
     * Smooth first-person arm for the undressed player: the same rigged body mesh, but only the
     * arm+hand vertices, swung forward into the vanilla first-person hand position. Only replaces
     * the vanilla arm when that hand is empty (otherwise the held item must stay visible).
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        PregnancyData data = PregnancyCapability.get(mc.player).orElse(null);
        if (data == null || !data.undressed) return;
        boolean right = !"LEFT".equals(event.getHand().name());
        if (right && !mc.player.getMainHandItem().isEmpty()) return;
        if (!right && !mc.player.getOffhandItem().isEmpty()) return;

        float[] skin = BodyFeatures.skinTint(mc.player, data);
        float[] hair = BodyFeatures.hairTint(mc.player, data);
        BodyMesh.Mesh mesh = BodyMesh.get(data.bust, data.hips, data.lactating,
                RiggedBody.bellySize(data, data.getStage()), false,
                data.hasPenis, data.penisLength, data.penisGirth, data.balls, skin[0], skin[1], skin[2],
                hair[0], hair[1], hair[2], 0);
        if (mesh == null) return;
        BodyMesh.deformAll(mesh, FP_POSE);

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (!right) pose.scale(-1.0F, 1.0F, 1.0F);
        pose.translate(0.56F, -0.52F, -0.72F);
        pose.mulPose(Axis.XP.rotation(-1.15F));
        pose.mulPose(Axis.ZP.rotation(0.12F));
        PoseStack.Pose ps = pose.last();
        Matrix4f mat = ps.pose();
        Matrix3f nmat = ps.normal();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(FP_SKIN));
        int light = event.getPackedLight();
        float inv = 1.0F / 16.0F;
        int[] q = mesh.quads;
        for (int i = 0; i < mesh.qcount; i++) {
            int a = q[i * 4], b = q[i * 4 + 1], c = q[i * 4 + 2], d = q[i * 4 + 3];
            if (!isArmVert(mesh, a) || !isArmVert(mesh, b) || !isArmVert(mesh, c) || !isArmVert(mesh, d)) continue;
            emitFpVert(vc, mat, nmat, mesh, a, light, inv);
            emitFpVert(vc, mat, nmat, mesh, b, light, inv);
            emitFpVert(vc, mat, nmat, mesh, c, light, inv);
            emitFpVert(vc, mat, nmat, mesh, d, light, inv);
        }
        pose.popPose();
        event.setCanceled(true);
    }

    private static boolean isArmVert(BodyMesh.Mesh mesh, int v) {
        return mesh.px[v] > 2.0F && mesh.wArm[v] > 0.35F;
    }

    private static void emitFpVert(VertexConsumer vc, Matrix4f mat, Matrix3f nmat, BodyMesh.Mesh mesh,
                                   int v, int light, float inv) {
        vc.vertex(mat, (mesh.fx[v] - mesh.armPX) * inv, (mesh.fy[v] - mesh.armPY) * inv, mesh.fz[v] * inv)
                .color(mesh.cr[v], mesh.cg[v], mesh.cb[v], 1.0F)
                .uv(0.5F, 0.5F)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(nmat, mesh.nx[v], mesh.ny[v], mesh.nz[v])
                .endVertex();
    }
}
