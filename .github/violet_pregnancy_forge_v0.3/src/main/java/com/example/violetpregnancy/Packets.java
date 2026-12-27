package com.example.violetpregnancy;

import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

public final class Packets {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(VioletPregnancyMod.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Packets() {}

    public static void register(FMLCommonSetupEvent event) {
        int id = 0;
        INSTANCE.registerMessage(id++, SyncDataPacket.class, SyncDataPacket::encode, SyncDataPacket::new, SyncDataPacket::handle);
        INSTANCE.registerMessage(id++, OpenEditorPacket.class, OpenEditorPacket::encode, OpenEditorPacket::new, OpenEditorPacket::handle);
        INSTANCE.registerMessage(id++, SaveBodyPacket.class, SaveBodyPacket::encode, SaveBodyPacket::new, SaveBodyPacket::handle);
        INSTANCE.registerMessage(id++, OpenViolettaPacket.class, OpenViolettaPacket::encode, OpenViolettaPacket::new, OpenViolettaPacket::handle);
        INSTANCE.registerMessage(id++, OpenBirthPacket.class, OpenBirthPacket::encode, OpenBirthPacket::new, OpenBirthPacket::handle);
        INSTANCE.registerMessage(id++, CloseScreenPacket.class, CloseScreenPacket::encode, CloseScreenPacket::new, CloseScreenPacket::handle);
        INSTANCE.registerMessage(id++, ViolettaActionPacket.class, ViolettaActionPacket::encode, ViolettaActionPacket::new, ViolettaActionPacket::handle);
        INSTANCE.registerMessage(id++, EscapePacket.class, EscapePacket::encode, EscapePacket::new, EscapePacket::handle);
        INSTANCE.registerMessage(id++, OpenStrugglePacket.class, OpenStrugglePacket::encode, OpenStrugglePacket::new, OpenStrugglePacket::handle);
        INSTANCE.registerMessage(id++, BirthResultPacket.class, BirthResultPacket::encode, BirthResultPacket::new, BirthResultPacket::handle);
        INSTANCE.registerMessage(id++, BirthPosePacket.class, BirthPosePacket::encode, BirthPosePacket::new, BirthPosePacket::handle);
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        INSTANCE.sendToServer(packet);
    }

    public static void sendSync(ServerPlayer observer, LivingEntity target) {
        if (observer == null || target == null) return;
        PregnancyCapability.get(target).ifPresent(data ->
                sendToPlayer(observer, new SyncDataPacket(target.getId(), data.serializeNBT())));
    }

    /** Sends the full data (pose included) of an entity to every player in 64 blocks of it. */
    public static void broadcastSync(LivingEntity target) {
        if (target == null) return;
        if (!(target.level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(target) < 64.0 * 64.0) sendSync(player, target);
        }
    }

    private static boolean isClient(NetworkEvent.Context ctx) {
        return ctx.getDirection() == NetworkDirection.PLAY_TO_CLIENT;
    }

    public static class SyncDataPacket {
        public final int entityId;
        public final CompoundTag tag;
        public SyncDataPacket(int entityId, CompoundTag tag) { this.entityId = entityId; this.tag = tag; }
        public SyncDataPacket(FriendlyByteBuf buf) { this.entityId = buf.readVarInt(); this.tag = buf.readNbt(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(entityId); buf.writeNbt(tag); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.handleSync(this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class OpenEditorPacket {
        public OpenEditorPacket() {}
        public OpenEditorPacket(FriendlyByteBuf buf) {}
        public void encode(FriendlyByteBuf buf) {}
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.openEditor(); });
            ctx.setPacketHandled(true);
        }
    }

    public static class SaveBodyPacket {
        public final boolean hasVagina;
        public final boolean hasPenis;
        public final boolean undressed;
        public final int bust;
        public final int hips;
        public final int penisLength;
        public final int penisGirth;
        public final int balls;
        public final int skinTone;
        public final int hairColor;
        public SaveBodyPacket(boolean hasVagina, boolean hasPenis, boolean undressed, int bust, int hips, int penisLength, int penisGirth, int balls, int skinTone, int hairColor) {
            this.hasVagina = hasVagina; this.hasPenis = hasPenis; this.undressed = undressed;
            this.bust = bust; this.hips = hips; this.penisLength = penisLength; this.penisGirth = penisGirth; this.balls = balls;
            this.skinTone = skinTone; this.hairColor = hairColor;
        }
        public SaveBodyPacket(FriendlyByteBuf buf) {
            this.hasVagina = buf.readBoolean(); this.hasPenis = buf.readBoolean(); this.undressed = buf.readBoolean();
            this.bust = buf.readVarInt(); this.hips = buf.readVarInt(); this.penisLength = buf.readVarInt();
            this.penisGirth = buf.readVarInt(); this.balls = buf.readVarInt();
            this.skinTone = buf.readVarInt(); this.hairColor = buf.readVarInt();
        }
        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(hasVagina); buf.writeBoolean(hasPenis); buf.writeBoolean(undressed);
            buf.writeVarInt(bust); buf.writeVarInt(hips); buf.writeVarInt(penisLength);
            buf.writeVarInt(penisGirth); buf.writeVarInt(balls);
            buf.writeVarInt(skinTone); buf.writeVarInt(hairColor);
        }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { ServerPlayer sender = ctx.getSender(); if (sender != null) ServerPacketHandlers.handleSaveBody(sender, this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class OpenViolettaPacket {
        public final int entityId;
        public final int herStage;
        public final boolean herLactating;
        public OpenViolettaPacket(int entityId, int herStage, boolean herLactating) {
            this.entityId = entityId; this.herStage = herStage; this.herLactating = herLactating;
        }
        public OpenViolettaPacket(FriendlyByteBuf buf) {
            this.entityId = buf.readVarInt(); this.herStage = buf.readVarInt(); this.herLactating = buf.readBoolean();
        }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(entityId); buf.writeVarInt(herStage); buf.writeBoolean(herLactating); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.openVioletta(this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class OpenBirthPacket {
        public final int targetEntityId;
        public OpenBirthPacket(int targetEntityId) { this.targetEntityId = targetEntityId; }
        public OpenBirthPacket(FriendlyByteBuf buf) { this.targetEntityId = buf.readVarInt(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(targetEntityId); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.openBirth(this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class CloseScreenPacket {
        public CloseScreenPacket() {}
        public CloseScreenPacket(FriendlyByteBuf buf) {}
        public void encode(FriendlyByteBuf buf) {}
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.closeScreen(); });
            ctx.setPacketHandled(true);
        }
    }

    public static class ViolettaActionPacket {
        public final int entityId;
        public final int action;
        public ViolettaActionPacket(int entityId, int action) { this.entityId = entityId; this.action = action; }
        public ViolettaActionPacket(FriendlyByteBuf buf) { this.entityId = buf.readVarInt(); this.action = buf.readVarInt(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(entityId); buf.writeVarInt(action); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { ServerPlayer sender = ctx.getSender(); if (sender != null) ServerPacketHandlers.handleViolettaAction(sender, this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class EscapePacket {
        public EscapePacket() {}
        public EscapePacket(FriendlyByteBuf buf) {}
        public void encode(FriendlyByteBuf buf) {}
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { ServerPlayer sender = ctx.getSender(); if (sender != null) Scenes.escape(sender); });
            ctx.setPacketHandled(true);
        }
    }

    public static class OpenStrugglePacket {
        public final int durationTicks;
        public OpenStrugglePacket(int durationTicks) { this.durationTicks = durationTicks; }
        public OpenStrugglePacket(FriendlyByteBuf buf) { this.durationTicks = buf.readVarInt(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(durationTicks); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { if (isClient(ctx)) ClientPackets.openStruggle(this); });
            ctx.setPacketHandled(true);
        }
    }

    public static class BirthResultPacket {
        public final int targetEntityId;
        public final boolean success;
        public BirthResultPacket(int targetEntityId, boolean success) { this.targetEntityId = targetEntityId; this.success = success; }
        public BirthResultPacket(FriendlyByteBuf buf) { this.targetEntityId = buf.readVarInt(); this.success = buf.readBoolean(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(targetEntityId); buf.writeBoolean(success); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { ServerPlayer sender = ctx.getSender(); if (sender != null) ServerPacketHandlers.handleBirthResult(sender, this); });
            ctx.setPacketHandled(true);
        }
    }

    /** Client -> server: player started/finished the birth ritual, so the target should lie down (or get up). */
    public static class BirthPosePacket {
        public final int targetEntityId;
        public final boolean active;
        public BirthPosePacket(int targetEntityId, boolean active) { this.targetEntityId = targetEntityId; this.active = active; }
        public BirthPosePacket(FriendlyByteBuf buf) { this.targetEntityId = buf.readVarInt(); this.active = buf.readBoolean(); }
        public void encode(FriendlyByteBuf buf) { buf.writeVarInt(targetEntityId); buf.writeBoolean(active); }
        public void handle(Supplier<NetworkEvent.Context> ctxSupplier) {
            NetworkEvent.Context ctx = ctxSupplier.get();
            ctx.enqueueWork(() -> { ServerPlayer sender = ctx.getSender(); if (sender != null) ServerPacketHandlers.handleBirthPose(sender, this); });
            ctx.setPacketHandled(true);
        }
    }
}
