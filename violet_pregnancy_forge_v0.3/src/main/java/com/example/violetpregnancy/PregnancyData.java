package com.example.violetpregnancy;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

public class PregnancyData implements INBTSerializable<CompoundTag> {
    public boolean editorDone = false;
    public boolean hasVagina = true;
    public boolean hasPenis = false;
    public boolean undressed = false;
    public boolean fertilized = false;
    public boolean lactating = false;

    public int bust = 2;
    public int hips = 2;
    public int penisLength = 2;
    public int penisGirth = 2;
    public int balls = 2;
    // Look of the nude skin (editor): 0..2 skin tone, 0..3 hair colour.
    public int skinTone = 0;
    public int hairColor = 0;

    // 1 = human / Violetta, 2 = zombie, 3 = enderman
    public int fatherType = 0;
    // Stored sperm volume ("fertility" scale). More sperm = faster growth and more overflow risk.
    public double cumInside = 0.0;
    // 0..999 pregnancy growth. Stage 10 starts at 900.
    public double progress = 0.0;
    // Temporary visible swelling caused by cum volume, even before a real pregnancy.
    public double inflation = 0.0;
    public double milk = 0.0;
    public int frozenTicks = 0;

    // Mob variant: 0 = male, 1 = female, 2 = futa. For the player this is unused.
    public int variant = 0;

    // Relationship with Violetta (stored on the player).
    public int trust = 0;
    public int affection = 0;
    public int lust = 0;

    public boolean overflowDeath = false;

    // Bodypose, driven by the server and rendered client-side (PoseRenderer):
    // 0 = standing/покой, 1 = лежит на спине (ритуал родов), 2 = нагнулась раком (снизу),
    // 3 = сверху, толкается.
    public int pose = 0;

    public int getStage() {
        if (!fertilized) return 0;
        int stage = 1 + (int) (progress / 100.0);
        return Math.max(1, Math.min(10, stage));
    }

    public double getCapacity() {
        return 80.0 + hips * 25.0 + bust * 10.0;
    }

    public double getSpermMultiplier() {
        if (!hasPenis) return 0.0;
        return 0.6 + balls * 0.65 + penisGirth * 0.45 + penisLength * 0.15;
    }

    public void addCum(double amount, int father, boolean canFertilize) {
        if (amount <= 0) return;
        cumInside += amount;
        inflation = Math.min(3.0, inflation + amount / Math.max(1.0, getCapacity()) * 1.6);
        if (canFertilize && amount >= 4.0) {
            fertilized = true;
            fatherType = father;
        }
    }

    public void tickData() {
        if (frozenTicks > 0) frozenTicks--;
        inflation *= 0.9995;
        if (fertilized) {
            if (frozenTicks <= 0) {
                progress += (cumInside / getCapacity()) * 0.035;
                if (progress > 999.0) progress = 999.0;
            }
            if (progress >= 900.0 && cumInside >= getCapacity()) {
                overflowDeath = true;
            }
        } else {
            cumInside *= 0.999;
            if (cumInside < 0.05) cumInside = 0.0;
            if (progress != 0.0) progress = Math.max(0.0, progress - 0.02);
        }
        if (lactating) {
            milk = Math.min(100.0, milk + 0.02);
        }
    }

    public void afterBirth() {
        fertilized = false;
        progress = 0.0;
        cumInside *= 0.1;
        inflation = 0.15;
        lactating = hasVagina;
        milk = 25.0;
    }

    public void applyViolettaPreset() {
        editorDone = true;
        hasVagina = true;
        hasPenis = true;
        bust = 3;
        hips = 4;
        penisLength = 5;
        penisGirth = 4;
        balls = 5;
        undressed = false;
    }

    public void applyMobPreset(int newVariant) {
        variant = newVariant;
        editorDone = true;
        // Finished mobs always show the own smooth body (no vanilla cubes / ellipsoid parts).
        undressed = true;
        if (newVariant == 1) {
            hasVagina = true;
            hasPenis = false;
            penisLength = 0;
            penisGirth = 0;
            balls = 0;
            bust = 3;
            hips = 3;
        } else if (newVariant == 2) {
            hasVagina = true;
            hasPenis = true;
            penisLength = 4;
            penisGirth = 4;
            balls = 4;
            bust = 3;
            hips = 3;
        } else {
            hasVagina = false;
            hasPenis = true;
            penisLength = 3;
            penisGirth = 3;
            balls = 3;
            bust = 0;
            hips = 1;
        }
    }

    public String fatherName() {
        return switch (fatherType) {
            case 2 -> "зомби";
            case 3 -> "эндермен";
            case 1 -> "Виолетта/человек";
            default -> "неизвестно";
        };
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("editorDone", editorDone);
        tag.putBoolean("hasVagina", hasVagina);
        tag.putBoolean("hasPenis", hasPenis);
        tag.putBoolean("undressed", undressed);
        tag.putBoolean("fertilized", fertilized);
        tag.putBoolean("lactating", lactating);
        tag.putInt("bust", bust);
        tag.putInt("hips", hips);
        tag.putInt("penisLength", penisLength);
        tag.putInt("penisGirth", penisGirth);
        tag.putInt("balls", balls);
        tag.putInt("skinTone", skinTone);
        tag.putInt("hairColor", hairColor);
        tag.putInt("fatherType", fatherType);
        tag.putDouble("cumInside", cumInside);
        tag.putDouble("progress", progress);
        tag.putDouble("inflation", inflation);
        tag.putDouble("milk", milk);
        tag.putInt("frozenTicks", frozenTicks);
        tag.putInt("variant", variant);
        tag.putInt("trust", trust);
        tag.putInt("affection", affection);
        tag.putInt("lust", lust);
        tag.putBoolean("overflowDeath", overflowDeath);
        tag.putInt("pose", pose);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) return;
        editorDone = tag.getBoolean("editorDone");
        hasVagina = tag.getBoolean("hasVagina");
        hasPenis = tag.getBoolean("hasPenis");
        undressed = tag.getBoolean("undressed");
        fertilized = tag.getBoolean("fertilized");
        lactating = tag.getBoolean("lactating");
        bust = tag.getInt("bust");
        hips = tag.getInt("hips");
        penisLength = tag.getInt("penisLength");
        penisGirth = tag.getInt("penisGirth");
        balls = tag.getInt("balls");
        skinTone = tag.getInt("skinTone");
        hairColor = tag.getInt("hairColor");
        fatherType = tag.getInt("fatherType");
        cumInside = tag.getDouble("cumInside");
        progress = tag.getDouble("progress");
        inflation = tag.getDouble("inflation");
        milk = tag.getDouble("milk");
        frozenTicks = tag.getInt("frozenTicks");
        variant = tag.getInt("variant");
        trust = tag.getInt("trust");
        affection = tag.getInt("affection");
        lust = tag.getInt("lust");
        overflowDeath = tag.getBoolean("overflowDeath");
        pose = tag.getInt("pose");
    }
}
