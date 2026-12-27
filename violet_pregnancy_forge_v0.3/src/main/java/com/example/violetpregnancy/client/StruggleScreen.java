package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Packets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class StruggleScreen extends Screen {
    private int ticksLeft;
    private int clicks = 0;

    public StruggleScreen(int durationTicks) {
        super(Component.literal("ВЫРВАТЬСЯ!"));
        this.ticksLeft = Math.max(20, durationTicks);
    }

    @Override
    public void tick() {
        ticksLeft--;
        if (ticksLeft <= 0) onClose();
    }

    private void registerClick() {
        clicks++;
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.PLAYER_ATTACK_WEAK, 0.35F, 1.1F + Math.min(clicks, 20) * 0.02F);
        }
        Packets.sendToServer(new Packets.EscapePacket());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        registerClick();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_W) {
            registerClick();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int barWidth = 240;
        int x = width / 2 - barWidth / 2;
        int y = height / 2 + 24;
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 48, 0xFF5555);
        graphics.drawCenteredString(font, "Кликай мышью или жми ПРОБЕЛ, чтобы вырваться!", width / 2, height / 2 - 30, 0xFFFFFF);
        graphics.fill(x, y, x + barWidth, y + 14, 0xFF222222);
        int remain = (int) Math.max(0, Math.min(barWidth, barWidth * (ticksLeft / 240.0)));
        graphics.fill(x + 1, y + 1, x + 1 + remain, y + 13, 0xFFAA2222);
        graphics.drawCenteredString(font, "Толчков: " + clicks, width / 2, y + 22, 0xFFDD88);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
