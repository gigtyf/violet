package com.example.violetpregnancy;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, VioletPregnancyMod.MODID);

    public static final RegistryObject<EntityType<Violetta>> VIOLETTA = ENTITY_TYPES.register("violetta",
            () -> EntityType.Builder.of(Violetta::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("violetta"));
}
