package com.example.violetpregnancy;

import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(VioletPregnancyMod.MODID)
public class VioletPregnancyMod {
    public static final String MODID = "violet_pregnancy";

    public VioletPregnancyMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITY_TYPES.register(modBus);
        modBus.addListener(Packets::register);
        modBus.addListener(VioletPregnancyMod::onAttributeCreation);
    }

    /** Registers Violetta's attributes (health, speed, follow range). Without this the game throws
     *  "Entity ... has no attributes registered" as soon as the entity is created - which happened
     *  right on player login and kicked the player out with "Invalid player data". */
    private static void onAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(ModEntities.VIOLETTA.get(), Violetta.createAttributes().build());
    }
}
