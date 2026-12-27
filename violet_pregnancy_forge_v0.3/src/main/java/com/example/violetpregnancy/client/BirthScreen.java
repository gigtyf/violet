package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class BirthScreen extends Screen {
    private final int targetEntityId;
    private double marker = 0.0;
    private double direction = 1.0;
    private double zoneStart = 0.3;
    private final double zoneWidth = 0.22;
    private int successes = 0;
    private int fails = 0;
    private boolean resolved = false;
    private String message = "Тужься, когда маркер в зелёной зоне! Нужно 5 успешных схваток.";

    public BirthScreen(int targetEntityId) {
        super(Component.literal("Ритуал родов"));
        this.targetEntityId = targetEntityId;
        randomizeZone();
    }

    private void randomizeZone() {
        zoneStart = 0.08 + Math.random() * (0.92 - zoneWidth - 0.08);
    }

    @Override
    protected void init() {
        // Lie down while the ritual is running (the server sets the pose and syncs it back).
        Packets.sendToServer(new Packets.BirthPosePacket(targetEntityId, true));
        int w = 220;
        addRenderableWidget(Button.builder(Component.literal("ТУЖИТЬСЯ!"), button -> attempt())
                .bounds(width / 2 - w / 2, height / 2 + 58, w, 26).build());
        addRenderableWidget(Button.builder(Component.literal("Встать / отмена"), button -> onClose())
                .bounds(width / 2 - w / 2, height / 2 + 90, w, 20).build());
    }

    @Override
    public void removed() {
        if (!resolved) {
            Packets.sendToServer(new Packets.BirthPosePacket(targetEntityId, false));
        }
        super.removed();
    }

    @Override
    public void tick() {
        marker += direction * 0.014;
        if (marker >= 1.0) { marker = 1.0; direction = -1.0; }
        if (marker <= 0.0) { marker = 0.0; direction = 1.0; }
    }

    private void attempt() {
        if (marker >= zoneStart && marker <= zoneStart + zoneWidth) {
            successes++;
            message = "Схватка прошла! Успешно: " + successes + " / 5";
            if (successes >= 5) {
                resolved = true;
                playSound(SoundEvents.CHICKEN_EGG, 0.9F, 0.7F);
                Packets.sendToServer(new Packets.BirthResultPacket(targetEntityId, true));
                onClose();
                return;
            }
            playSound(SoundEvents.PLAYER_HURT, 0.4F, 0.75F);
            randomizeZone();
        } else {
            fails++;
            playSound(SoundEvents.SLIME_SQUISH, 0.5F, 0.6F);
            message = "Мимо! Ребёнка толкнуло обратно... Промахов: " + fails + " / 3";
            if (fails >= 3) {
                resolved = true;
                Packets.sendToServer(new Packets.BirthResultPacket(targetEntityId, false));
                onClose();
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            attempt();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void playSound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(sound, volume, pitch);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            attempt();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 34, 0xFFBBCC);
        graphics.drawCenteredString(font, "Ты лёг на кровать/пол. Дыши и тужься в такт схваткам!", width / 2, 52, 0xFFFFFF);
        int barW = 320;
        int x = width / 2 - barW / 2;
        int y = height / 2;
        graphics.fill(x, y, x + barW, y + 20, 0xFF222222);
        int zoneX = x + (int) (zoneStart * barW);
        graphics.fill(zoneX, y + 2, zoneX + (int) (zoneWidth * barW), y + 18, 0xFF22AA44);
        int markerX = x + (int) (marker * barW);
        graphics.fill(markerX - 2, y - 4, markerX + 2, y + 24, 0xFFFFFFFF);
        graphics.drawCenteredString(font, message, width / 2, y + 32, 0xFFDD88);
        graphics.drawCenteredString(font, "Успешно: " + successes + " / 5    •    Промахов: " + fails + " / 3 (3 промаха — откат на стадию 9)",
                width / 2, y + 46, 0xCFCFCF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
