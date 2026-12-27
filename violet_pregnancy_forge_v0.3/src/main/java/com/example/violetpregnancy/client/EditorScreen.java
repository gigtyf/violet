package com.example.violetpregnancy.client;

import com.example.violetpregnancy.Packets;
import com.example.violetpregnancy.PregnancyCapability;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Character body editor with a live 2D preview (paper-doll) that reacts to every widget:
 * bust, hips/ass, penis length/girth, balls, vagina/penis toggles, "раздет", skin tone and hair colour.
 */
public class EditorScreen extends Screen {
    private static final String[] SKIN_NAMES = {"1 (рыжая)", "2 (блондинка)", "3 (шатенка)"};
    private static final int[] SKIN_LIGHT = {0xFFFFE1C2, 0xFFF7CBAE, 0xFFCE8E63};
    private static final int[] SKIN_MID = {0xFFFFBD94, 0xFFE8A87C, 0xFFA66A45};
    private static final int[] HAIR_MID = {0xFFE15F01, 0xFFF6D67C, 0xFF46301F};
    private static final int CLOTH_COLOR = 0xCC7C3AED;

    private boolean hasVagina = true;
    private boolean hasPenis = false;
    private boolean undressed = false;
    private int bust = 2;
    private int hips = 2;
    private int penisLength = 2;
    private int penisGirth = 2;
    private int balls = 2;
    private int skinTone = 0;
    private int hairColor = 0;

    // Read-only snapshot of the pregnancy state, only used to draw the belly in the preview.
    private int previewStage = 0;
    private double previewInflation = 0.0;
    private double previewCum = 0.0;

    private int previewX = 8;
    private int previewY = 30;
    private int previewW = 120;
    private int previewH = 160;
    private final List<IntSlider> sliders = new ArrayList<>();

    public EditorScreen() {
        super(Component.literal("Редактор персонажа"));
    }

    private class IntSlider extends AbstractSliderButton {
        private final String label;
        private final IntConsumer setter;
        private final IntSupplier getter;

        IntSlider(int x, int y, int width, int height, String label, IntSupplier getter, IntConsumer setter) {
            super(x, y, width, height, Component.literal(label), getter.getAsInt() / 5.0);
            this.label = label;
            this.getter = getter;
            this.setter = setter;
            this.updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (label == null || getter == null) return;
            setMessage(Component.literal(label + ": " + getter.getAsInt() + "/5"));
        }

        @Override
        protected void applyValue() {
            if (setter == null) return;
            setter.accept((int) Math.round(this.value * 5.0));
            updateMessage();
        }

        /** Public bridge so the outer screen can refresh the caption after a toggle. */
        void refresh() {
            updateMessage();
        }
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PregnancyCapability.get(mc.player).ifPresent(data -> {
                hasVagina = data.hasVagina;
                hasPenis = data.hasPenis;
                undressed = data.undressed;
                bust = data.bust;
                hips = data.hips;
                penisLength = data.penisLength;
                penisGirth = data.penisGirth;
                balls = data.balls;
                skinTone = Math.floorMod(data.skinTone, SKIN_NAMES.length);
                hairColor = 0;
                previewStage = data.getStage();
                previewInflation = data.inflation;
                previewCum = data.cumInside;
            });
        }

        int margin = 8;
        previewX = margin;
        previewY = 30;
        previewW = Math.max(96, Math.min(150, width / 3));
        previewH = Math.max(90, height - previewY - 12);

        int ctrlX = previewX + previewW + 10;
        int gap = 4;
        int colW = Math.max(90, (width - ctrlX - margin - gap) / 2);
        int rowH = 21;
        int y = 30;

        sliders.clear();
        addSlider(new IntSlider(ctrlX, y, colW, 18, "Грудь", () -> bust, v -> bust = v));
        addSlider(new IntSlider(ctrlX + colW + gap, y, colW, 18, "Попа/бёдра", () -> hips, v -> hips = v));
        y += rowH;
        addSlider(new IntSlider(ctrlX, y, colW, 18, "Длина", () -> penisLength, v -> penisLength = v));
        addSlider(new IntSlider(ctrlX + colW + gap, y, colW, 18, "Толщина", () -> penisGirth, v -> penisGirth = v));
        y += rowH;
        addSlider(new IntSlider(ctrlX, y, colW, 18, "Яйца", () -> balls, v -> balls = v));

        hasVagina = addToggle(ctrlX + colW + gap, y, colW, 18, "Вагина", () -> hasVagina, () -> hasVagina = !hasVagina);
        y += rowH;
        hasPenis = addToggle(ctrlX, y, colW, 18, "Член", () -> hasPenis, () -> {
            hasPenis = !hasPenis;
            for (IntSlider slider : sliders) slider.refresh();
        });
        undressed = addToggle(ctrlX + colW + gap, y, colW, 18, "Раздет", () -> undressed, () -> undressed = !undressed);
        y += rowH;
        addCycleButton(ctrlX, y, colW, 18, "Скин", SKIN_NAMES, () -> skinTone, v -> skinTone = v);
        y += rowH;

        addRenderableWidget(Button.builder(Component.literal("Сохранить тело"), button -> {
            Packets.sendToServer(new Packets.SaveBodyPacket(hasVagina, hasPenis, undressed, bust, hips, penisLength,
                    penisGirth, balls, skinTone, hairColor));
            onClose();
        }).bounds(ctrlX, y, colW, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), button -> onClose())
                .bounds(ctrlX + colW + gap, y, colW, 20).build());
    }

    private boolean addToggle(int x, int y, int width, int height, String label, java.util.function.Supplier<Boolean> getter, Runnable flip) {
        Button[] holder = new Button[1];
        Button button = Button.builder(Component.literal(label + ": " + (getter.get() ? "да" : "нет")), pressed -> {
            flip.run();
            holder[0].setMessage(Component.literal(label + ": " + (getter.get() ? "да" : "нет")));
        }).bounds(x, y, width, height).build();
        holder[0] = button;
        addRenderableWidget(button);
        return getter.get();
    }

    private void addCycleButton(int x, int y, int width, int height, String prefix, String[] names, IntSupplier getter, IntConsumer setter) {
        Button[] holder = new Button[1];
        holder[0] = Button.builder(Component.literal(prefix + ": " + names[Math.floorMod(getter.getAsInt(), names.length)]), pressed -> {
            setter.accept(Math.floorMod(getter.getAsInt() + 1, names.length));
            holder[0].setMessage(Component.literal(prefix + ": " + names[Math.floorMod(getter.getAsInt(), names.length)]));
        }).bounds(x, y, width, height).build();
        addRenderableWidget(holder[0]);
    }

    private void addSlider(IntSlider slider) {
        sliders.add(slider);
        addRenderableWidget(slider);
    }

    private double previewSperm() {
        if (!hasPenis) return 0.0;
        return 8.0 * (0.6 + balls * 0.65 + penisGirth * 0.45 + penisLength * 0.15);
    }

    private double previewCapacity() {
        return 80.0 + hips * 25.0 + bust * 10.0;
    }

    private static int r(double v) { return (int) Math.round(v); }

    private static void fillEllipse(GuiGraphics g, double cx, double cy, double rx, double ry, int color) {
        int steps = (int) Math.max(10.0, ry * 2.0);
        for (int i = 0; i < steps; i++) {
            double t = -1.0 + (2.0 * i + 1.0) / steps;
            double halfW = rx * Math.sqrt(Math.max(0.0, 1.0 - t * t));
            int y0 = r(cy + t * ry);
            g.fill(r(cx - halfW), y0, r(cx + halfW), y0 + 1, color);
        }
    }

    /** Live paper-doll preview. */
    private void drawPreview(GuiGraphics graphics) {
        int x = previewX;
        int y = previewY;
        int w = previewW;
        int h = previewH;
        graphics.fill(x, y, x + w, y + h, 0x99101018);
        // Border (four 1px lines) around the preview panel.
        int border = 0xFF7C3AED;
        graphics.fill(x, y, x + w, y + 1, border);
        graphics.fill(x, y + h - 1, x + w, y + h, border);
        graphics.fill(x, y, x + 1, y + h, border);
        graphics.fill(x + w - 1, y, x + w, y + h, border);

        double u = Math.min((h - 34.0) / 24.0, (w - 10.0) / 13.0);
        if (u <= 0.6) return;
        double cx = x + w / 2.0;
        double top = y + 5.0;

        int tone = Math.floorMod(skinTone, SKIN_LIGHT.length);
        int skin = SKIN_LIGHT[tone];
        int skinDark = SKIN_MID[tone];
        int hair = HAIR_MID[tone];
        int nipple = 0xFFE07C90;
        int tip = 0xFFD06B80;
        int shadow = 0x33000000;

        int stage = previewStage;
        double infl = previewInflation;
        boolean bellyVisible = stage > 0 || infl > 0.15 || previewCum > 5.0;

        // legs
        double legW = (1.8 + hips * 0.16) * u;
        double legGap = 0.35 * u;
        double legTop = top + 15.0 * u;
        double legBottom = top + 23.0 * u;
        graphics.fill(r(cx - legGap - legW), r(legTop), r(cx - legGap), r(legBottom), skinDark);
        graphics.fill(r(cx + legGap), r(legTop), r(cx + legGap + legW), r(legBottom), skinDark);

        // hips / ass
        double hipRx = (2.4 + hips * 0.62) * u;
        fillEllipse(graphics, cx, top + 14.6 * u, hipRx, 2.2 * u, skin);

        // torso
        double shoulder = (2.0 + bust * 0.14) * u;
        graphics.fill(r(cx - shoulder), r(top + 6.4 * u), r(cx + shoulder), r(top + 14.8 * u), skin);

        // arms
        double armW = 1.0 * u;
        graphics.fill(r(cx - shoulder - armW), r(top + 6.6 * u), r(cx - shoulder), r(top + 14.2 * u), skinDark);
        graphics.fill(r(cx + shoulder), r(top + 6.6 * u), r(cx + shoulder + armW), r(top + 14.2 * u), skinDark);

        // belly (grows with the pregnancy stage and with the sperm inflation)
        if (bellyVisible) {
            double bellyR = (0.7 + stage * 0.55 + Math.min(infl, 2.0) * 0.85) * u;
            fillEllipse(graphics, cx, top + 11.2 * u, bellyR * 0.96, bellyR, skin);
            fillEllipse(graphics, cx + bellyR * 0.3, top + 11.9 * u, bellyR * 0.5, bellyR * 0.55, skinDark);
            if (stage >= 4) {
                double navel = (0.25 + stage * 0.03) * u;
                fillEllipse(graphics, cx, top + 11.2 * u, navel, navel, skinDark);
            }
        }

        // breasts
        if (bust > 0) {
            double br = (0.7 + bust * 0.42 + stage * 0.05) * u;
            double bx = (1.1 + bust * 0.42) * u;
            double by = top + (7.9 + bust * 0.22) * u;
            fillEllipse(graphics, cx - bx, by, br, br, skin);
            fillEllipse(graphics, cx + bx, by, br, br, skin);
            if (undressed) {
                double nr = (0.24 + bust * 0.05) * u;
                fillEllipse(graphics, cx - bx + br * 0.2, by + br * 0.15, nr, nr, nipple);
                fillEllipse(graphics, cx + bx - br * 0.2, by + br * 0.15, nr, nr, nipple);
            } else {
                graphics.fill(r(cx - bx - br * 0.8), r(by + br * 0.35), r(cx - bx + br * 0.8), r(by + br * 0.6), shadow);
                graphics.fill(r(cx + bx - br * 0.8), r(by + br * 0.35), r(cx + bx + br * 0.8), r(by + br * 0.6), shadow);
            }
        }

        // head + hair
        double headR = 2.3 * u;
        double headY = top + 3.4 * u;
        fillEllipse(graphics, cx, headY - 0.55 * u, headR * 1.14, headR * 1.2, hair);
        graphics.fill(r(cx - headR * 0.95), r(headY), r(cx - headR * 0.62), r(headY + headR * 1.5), hair);
        graphics.fill(r(cx + headR * 0.62), r(headY), r(cx + headR * 0.95), r(headY + headR * 1.5), hair);
        fillEllipse(graphics, cx, headY, headR, headR * 1.06, skin);
        double eyeW = headR * 0.28;
        double eyeH = headR * 0.22;
        graphics.fill(r(cx - headR * 0.55 - eyeW / 2), r(headY - eyeH / 2), r(cx - headR * 0.55 + eyeW / 2), r(headY + eyeH / 2), 0xFF3B1D7A);
        graphics.fill(r(cx + headR * 0.55 - eyeW / 2), r(headY - eyeH / 2), r(cx + headR * 0.55 + eyeW / 2), r(headY + eyeH / 2), 0xFF3B1D7A);
        graphics.fill(r(cx - headR * 0.22), r(headY + headR * 0.45), r(cx + headR * 0.22), r(headY + headR * 0.45 + 1), 0xFFB4506B);

        // penis + balls
        if (hasPenis) {
            double len = (1.0 + penisLength * 0.85) * u;
            double gw = (0.45 + penisGirth * 0.26) * u;
            double px = cx - gw / 2.0 + (1.4 + penisGirth * 0.2) * u;
            double py = top + 15.0 * u;
            int shaftColor = SKIN_MID[tone];
            graphics.fill(r(px), r(py), r(px + gw), r(py + len), shaftColor);
            graphics.fill(r(px), r(py + len - Math.max(0.35 * u, len * 0.22)), r(px + gw), r(py + len), tip);
            if (balls > 0) {
                double brr = (0.4 + balls * 0.24) * u;
                fillEllipse(graphics, px - brr * 0.7, py + brr * 0.4, brr * 0.75, brr, skinDark);
                fillEllipse(graphics, px + gw + brr * 0.7, py + brr * 0.4, brr * 0.75, brr, skinDark);
            }
        }
        if (!undressed) {
            // Dressed: translucent clothes over the skin so the body shape is still visible.
            graphics.fill(r(cx - shoulder), r(top + 6.8 * u), r(cx + shoulder), r(top + 14.7 * u), CLOTH_COLOR);
            graphics.fill(r(cx - shoulder - armW), r(top + 7.0 * u), r(cx - shoulder), r(top + 13.8 * u), CLOTH_COLOR);
            graphics.fill(r(cx + shoulder), r(top + 7.0 * u), r(cx + shoulder + armW), r(top + 13.8 * u), CLOTH_COLOR);
            graphics.fill(r(cx - legGap - legW), r(legTop), r(cx - legGap), r(top + 19.2 * u), CLOTH_COLOR);
            graphics.fill(r(cx + legGap), r(legTop), r(cx + legGap + legW), r(top + 19.2 * u), CLOTH_COLOR);
        }
        if (!hasPenis && !hasVagina) {
            graphics.drawCenteredString(font, "ни вагины, ни члена", x + w / 2, y + h - 34, 0xFF888888);
        }

        graphics.drawCenteredString(font, stage == 0 ? "Стадия: нет" : "Стадия: " + stage + "/10", x + w / 2, y + h - 24, 0xFFDD88);
        graphics.drawCenteredString(font, "Сперма: ~" + Math.round(previewSperm()), x + w / 2, y + h - 12, 0xFFB4C6FF);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        graphics.drawCenteredString(font,
                "Объём спермы: ~" + Math.round(previewSperm()) + " • вместимость тела: " + Math.round(previewCapacity())
                        + " • вагина+член = фута",
                width / 2, 19, 0xFFDD88);
        drawPreview(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font,
                "G — редактор в любой момент • Сохранить → Виолетта рядом в мире",
                width / 2, height - 10, 0xAAAAAA);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
