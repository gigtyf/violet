package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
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
}
