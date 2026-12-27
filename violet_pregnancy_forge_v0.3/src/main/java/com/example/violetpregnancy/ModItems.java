package com.example.violetpregnancy;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, VioletPregnancyMod.MODID);

    public enum Kind { TEST, BANDAGE, CURE, EDITOR }

    public static final RegistryObject<Item> PREGNANCY_TEST = ITEMS.register("pregnancy_test",
            () -> new UseItem(new Item.Properties().stacksTo(16), Kind.TEST));
    public static final RegistryObject<Item> BELLY_BANDAGE = ITEMS.register("belly_bandage",
            () -> new UseItem(new Item.Properties().stacksTo(16), Kind.BANDAGE));
    public static final RegistryObject<Item> ANTI_PARASITE_TONIC = ITEMS.register("anti_parasite_tonic",
            () -> new UseItem(new Item.Properties().stacksTo(16), Kind.CURE));
    public static final RegistryObject<Item> BODY_EDITOR_CARD = ITEMS.register("body_editor_card",
            () -> new UseItem(new Item.Properties().stacksTo(16), Kind.EDITOR));

    public static final RegistryObject<Item> BABY_HUMAN = ITEMS.register("baby_human",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BABY_ZOMBIE = ITEMS.register("baby_zombie",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BABY_ENDER = ITEMS.register("baby_ender",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> VIOLETTA_CORPSE = ITEMS.register("violetta_corpse",
            () -> new Item(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> VIOLETTA_SPAWN_EGG = ITEMS.register("violetta_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.VIOLETTA, 0x8B5CF6, 0x3B0764,
                    new Item.Properties().stacksTo(64)));

    public static class UseItem extends Item {
        private final Kind kind;

        public UseItem(Properties properties, Kind kind) {
            super(properties);
            this.kind = kind;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide()) {
                return InteractionResultHolder.sidedSuccess(stack, true);
            }
            if (!(player instanceof ServerPlayer serverPlayer) || !(player instanceof LivingEntity living)) {
                return InteractionResultHolder.pass(stack);
            }
            PregnancyCapability.get(living).ifPresent(data -> {
                switch (kind) {
                    case TEST -> {
                        if (data.getStage() == 0) {
                            msg(serverPlayer, "Тест отрицательный. Беременности нет" + volumeText(data), ChatFormatting.GREEN);
                        } else {
                            msg(serverPlayer, "Тест положительный! Стадия: " + data.getStage() +
                                    ", отец: " + data.fatherName() + ", спермы внутри: " +
                                    Math.round(data.cumInside) + " / вместимость " + Math.round(data.getCapacity()) +
                                    ". Шкала плодовитости: " + Math.round(data.cumInside / data.getCapacity() * 100.0) + "%", ChatFormatting.RED);
                        }
                    }
                    case BANDAGE -> {
                        if (!data.fertilized) {
                            msg(serverPlayer, "Бандаж не нужен: беременности нет.", ChatFormatting.YELLOW);
                        } else {
                            data.frozenTicks = 20000;
                            consume(player, stack);
                            msg(serverPlayer, "Бандаж затянут. Рост живота заморожен на 16 минут (в демке).", ChatFormatting.GREEN);
                        }
                    }
                    case CURE -> {
                        if (!data.fertilized) {
                            msg(serverPlayer, "Лечить нечего: беременности нет.", ChatFormatting.YELLOW);
                        } else {
                            double before = data.progress;
                            data.progress = Math.max(0.0, data.progress - 250.0);
                            data.cumInside *= 0.5;
                            data.inflation *= 0.5;
                            consume(player, stack);
                            msg(serverPlayer, "Противо-паразитарное зелье сработало: рост откатился с " +
                                    Math.round(before) + " до " + Math.round(data.progress) + ".", ChatFormatting.GREEN);
                        }
                    }
                    case EDITOR -> {
                        Packets.sendToPlayer(serverPlayer, new Packets.OpenEditorPacket());
                        msg(serverPlayer, "Виолетта открывает редактор тела...", ChatFormatting.AQUA);
                    }
                }
            });
            return InteractionResultHolder.sidedSuccess(stack, false);
        }

        private static String volumeText(PregnancyData data) {
            return " (спермы внутри: " + Math.round(data.cumInside) + ")";
        }

        private static void consume(Player player, ItemStack stack) {
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }

        private static void msg(ServerPlayer player, String text, ChatFormatting color) {
            player.displayClientMessage(Component.literal(text).withStyle(color), false);
        }
    }
}
