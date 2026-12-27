package com.example.violetpregnancy;

import com.example.violetpregnancy.client.BirthScreen;
import com.example.violetpregnancy.client.EditorScreen;
import com.example.violetpregnancy.client.StruggleScreen;
import com.example.violetpregnancy.client.ViolettaScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class ClientPackets {
    private ClientPackets() {}

    public static void handleSync(Packets.SyncDataPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(packet.entityId);
        if (entity instanceof LivingEntity living) {
            PregnancyCapability.get(living).ifPresent(data -> data.deserializeNBT(packet.tag));
        }
    }

    public static void openEditor() {
        Minecraft.getInstance().setScreen(new EditorScreen());
    }

    public static void openVioletta(Packets.OpenViolettaPacket packet) {
        Minecraft.getInstance().setScreen(new ViolettaScreen(packet.entityId, packet.herStage, packet.herLactating));
    }

    public static void openBirth(Packets.OpenBirthPacket packet) {
        Minecraft.getInstance().setScreen(new BirthScreen(packet.targetEntityId));
    }

    public static void openStruggle(Packets.OpenStrugglePacket packet) {
        Minecraft.getInstance().setScreen(new StruggleScreen(packet.durationTicks));
    }

    public static void closeScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) mc.setScreen(null);
    }
}
