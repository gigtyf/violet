package com.example.violetpregnancy;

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
    }
}
