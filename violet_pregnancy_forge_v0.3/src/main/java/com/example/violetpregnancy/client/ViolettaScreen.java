package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Packets;
import com.example.violetpregnancy.PregnancyCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ViolettaScreen extends Screen {
    private final int entityId;
    private final int herStage;
    private final boolean herLactating;
    private boolean playerHasVagina;
    private boolean playerHasPenis;
    private boolean playerLactating;
    private int trust;
    private int affection;
    private int lust;

    public ViolettaScreen(int entityId, int herStage, boolean herLactating) {
        super(Component.literal("Виолетта"));
        this.entityId = entityId;
        this.herStage = herStage;
        this.herLactating = herLactating;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PregnancyCapability.get(mc.player).ifPresent(data -> {
                playerHasVagina = data.hasVagina;
                playerHasPenis = data.hasPenis;
                playerLactating = data.lactating;
                trust = data.trust;
                affection = data.affection;
                lust = data.lust;
            });
        }
        int x = width / 2 - 120;
        int w = 240;
        int y = 70;
        addAction(x, y, w, "Рассказать историю", 0); y += 24;
        addAction(x, y, w, "Дать подарок (торт / ягоды / цветы)", 1); y += 24;
        addAction(x, y, w, "Обнять", 2); y += 24;
        if (playerHasVagina) { addAction(x, y, w, "Она трахнет тебя", 3); y += 24; }
        if (playerHasPenis) { addAction(x, y, w, "Трахнуть Виолетту", 4); y += 24; }
        if (playerLactating) { addAction(x, y, w, "Покормить её своим молоком", 5); y += 24; }
        if (herLactating) { addAction(x, y, w, "Выпить её молоко", 6); y += 24; }
        if (herStage == 10) {
            addRenderableWidget(Button.builder(Component.literal("Принять у Виолетты роды (ритуал)"), button ->
                    Minecraft.getInstance().setScreen(new BirthScreen(entityId)))
                    .bounds(x, y, w, 20).build());
            y += 24;
        }
        addAction(x, y, w, "Раздеть / одеть Виолетту", 8); y += 24;
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), button -> onClose()).bounds(x, y, w, 20).build());
    }

    private void addAction(int x, int y, int w, String label, int action) {
        addRenderableWidget(Button.builder(Component.literal(label), button -> {
            Packets.sendToServer(new Packets.ViolettaActionPacket(entityId, action));
            if (action != 0 && action != 1 && action != 2 && action != 8) onClose();
        }).bounds(x, y, w, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 16, 0xD8B4FE);
        graphics.drawCenteredString(font, "Виолетта — фута с большими яйцами: объём спермы за раз у неё максимальный.", width / 2, 30, 0xCFCFCF);
        graphics.drawCenteredString(font, "Её стадия беременности: " + herStage + (herLactating ? "  •  у неё лактация" : ""),
                width / 2, 44, 0xFFBBCC);
        graphics.drawCenteredString(font, "Доверие: " + trust + "   Симпатия: " + affection + "   Похоть: " + lust,
                width / 2, 56, 0xFFDD88);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
