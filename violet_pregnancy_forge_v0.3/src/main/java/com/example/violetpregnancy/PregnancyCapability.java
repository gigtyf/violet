package com.example.violetpregnancy;

import java.util.Optional;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Direction;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VioletPregnancyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PregnancyCapability {
    public static final Capability<PregnancyData> CAPABILITY =
            CapabilityManager.get(new CapabilityToken<>() {});

    public static Optional<PregnancyData> get(LivingEntity entity) {
        if (entity == null) return Optional.empty();
        return entity.getCapability(CAPABILITY).resolve();
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity) {
            event.addCapability(new ResourceLocation(VioletPregnancyMod.MODID, "pregnancy"), new Provider());
        }
    }

    private static class Provider implements ICapabilityProvider, INBTSerializable<CompoundTag> {
        private final PregnancyData data = new PregnancyData();
        private final LazyOptional<PregnancyData> optional = LazyOptional.of(() -> data);

        @Nonnull
        @Override
        public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
            if (cap == CAPABILITY) return optional.cast();
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() { return data.serializeNBT(); }

        @Override
        public void deserializeNBT(CompoundTag nbt) { data.deserializeNBT(nbt); }
    }
}
