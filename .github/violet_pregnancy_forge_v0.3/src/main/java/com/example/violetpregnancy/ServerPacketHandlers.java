package com.example.violetpregnancy;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ServerPacketHandlers {
    private ServerPacketHandlers() {}

    public static void handleSaveBody(ServerPlayer player, Packets.SaveBodyPacket packet) {
        PregnancyCapability.get(player).ifPresent(data -> {
            data.hasVagina = packet.hasVagina;
            data.hasPenis = packet.hasPenis;
            data.undressed = packet.undressed;
            data.bust = clamp5(packet.bust);
            data.hips = clamp5(packet.hips);
            data.penisLength = clamp5(packet.penisLength);
            data.penisGirth = clamp5(packet.penisGirth);
            data.balls = clamp5(packet.balls);
            data.skinTone = Math.max(0, Math.min(2, packet.skinTone));
            data.hairColor = Math.max(0, Math.min(3, packet.hairColor));
            data.editorDone = true;
            Packets.sendSync(player, player);
            msg(player, "Тело сохранено. Объём спермы за раз: ~" + Math.round(8.0 * data.getSpermMultiplier()) +
                    ", вместимость тела: " + Math.round(data.getCapacity()), ChatFormatting.GREEN);
        });
    }

    public static void handleViolettaAction(ServerPlayer player, Packets.ViolettaActionPacket packet) {
        Entity entity = player.level().getEntity(packet.entityId);
        if (!(entity instanceof Violetta violetta)) return;
        if (player.distanceToSqr(violetta) > 36.0) return;
        PregnancyCapability.get(player).ifPresent(playerData ->
                PregnancyCapability.get(violetta).ifPresent(herData ->
                        doAction(player, violetta, playerData, herData, packet.action)));
    }

    private static void doAction(ServerPlayer player, Violetta violetta, PregnancyData playerData, PregnancyData herData, int action) {
        switch (action) {
            case 0 -> tellStory(player, violetta, playerData, herData);
            case 1 -> giveGift(player, violetta, playerData);
            case 2 -> {
                playerData.affection = clamp100(playerData.affection + 2);
                hearts(violetta);
                msg(player, "Виолетта: М-мм... Обнимашки — это по-нашему.", ChatFormatting.LIGHT_PURPLE);
                sync(player, violetta);
            }
            case 3 -> {
                if (herData.hasPenis && playerData.hasVagina) {
                    if (Scenes.startScene(violetta, player, false, player)) {
                        Packets.sendToPlayer(player, new Packets.CloseScreenPacket());
                    }
                } else {
                    msg(player, "Виолетта: Для этого нужна анатомия: у тебя вагина, у меня член.", ChatFormatting.YELLOW);
                }
            }
            case 4 -> {
                if (playerData.hasPenis && herData.hasVagina) {
                    if (Scenes.startScene(player, violetta, false, player)) {
                        Packets.sendToPlayer(player, new Packets.CloseScreenPacket());
                    }
                } else {
                    msg(player, "Виолетта: Для этого нужен твой член и моя вагина.", ChatFormatting.YELLOW);
                }
            }
            case 5 -> {
                if (playerData.lactating && playerData.milk >= 15.0) {
                    playerData.milk -= 20.0;
                    playerData.trust = clamp100(playerData.trust + 6);
                    playerData.affection = clamp100(playerData.affection + 6);
                    hearts(violetta);
                    msg(player, "Виолетта пьёт твоё молоко. Доверие и симпатия выросли!", ChatFormatting.GREEN);
                    sync(player, violetta);
                } else {
                    msg(player, "Виолетта: У тебя пока нет молока. Оно появляется после родов.", ChatFormatting.YELLOW);
                }
            }
            case 6 -> {
                if (herData.lactating && herData.milk >= 15.0) {
                    herData.milk -= 20.0;
                    playerData.trust = clamp100(playerData.trust + 3);
                    player.heal(3.0F);
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true, true));
                    msg(player, "Ты пьёшь молоко Виолетты. Вкусно, и здоровье восстановилось.", ChatFormatting.GREEN);
                    sync(player, violetta);
                } else {
                    msg(player, "Виолетта: У меня ещё нет молока.", ChatFormatting.YELLOW);
                }
            }
            case 7 -> {
                if (herData.getStage() == 10) {
                    Packets.sendToPlayer(player, new Packets.OpenBirthPacket(violetta.getId()));
                } else {
                    msg(player, "Виолетта: Роды ещё не скоро. Сейчас стадия " + herData.getStage() + ".", ChatFormatting.YELLOW);
                }
            }
            case 8 -> {
                herData.undressed = !herData.undressed;
                sync(player, violetta);
                Packets.broadcastSync(violetta);
                msg(player, herData.undressed ? "Виолетта сбрасывает одежду..." : "Виолетта одевается.", ChatFormatting.LIGHT_PURPLE);
            }
            default -> {}
        }
    }

    private static void tellStory(ServerPlayer player, Violetta violetta, PregnancyData playerData, PregnancyData herData) {
        long now = player.level().getGameTime();
        long last = player.getPersistentData().getLong("violet_last_story");
        boolean reward = now - last >= 200;
        if (reward) {
            player.getPersistentData().putLong("violet_last_story", now);
            playerData.trust = clamp100(playerData.trust + 1);
            playerData.affection = clamp100(playerData.affection + 1);
        }
        String text;
        if (herData.getStage() >= 7) {
            text = "Виолетта (гладит свой огромный живот): Чувствую, как внутри кто-то толкается... Если переполнюсь спермой — будет беда, помнишь? Стадия 11 — это смерть.";
        } else if (playerData.getStage() >= 7) {
            text = "Виолетта: Твой живот уже огромный, а выпуклости так и ползают. На стадии 10 ложись на кровать или на пол и проходи ритуал родов — не проворонь схватки!";
        } else if (playerData.bust >= 4 || playerData.hips >= 4) {
            text = "Виолетта: С твоими формами в этом мире тесно... Интересно, сколько спермы ты выдержишь, прежде чем живот начнёт перехватывать дыхание?";
        } else {
            String[] stories = {
                    "Виолетта: В одном мире я трахнула героя, и через неделю у него живот вымахал больше, чем у дракона крылья. Он всё думал, что это просто наелся...",
                    "Виолетта: Зомби-сперма — самая мерзкая: эти червяки ползают под кожей и толкаются, пока носитель сам не станет зомби. Эндерменская, наоборот, фиолетовая и надувает живот как шар.",
                    "Виолетта: Хочешь совет по крафту? Бумага и палка — тест на беременность. Верёвка и кожа — бандаж. А гнилая плоть с эндер-перлом варит противо-паразитарное зелье.",
                    "Виолетта: Знаешь, что самое смешное? Чем больше яйца у того, кто кончает, тем больше объём. У меня параметры максимальные — я тебя одним разом могу надуть прилично.",
                    "Виолетта: Если я умру на стадии 11... подбери мой труп, кинь его в воду и брось туда же тотем бессмертия. Вода — это почти родные воды, я вернусь."
            };
            text = stories[player.getRandom().nextInt(stories.length)];
        }
        msg(player, text, ChatFormatting.LIGHT_PURPLE);
        sync(player, violetta);
    }

    private static void giveGift(ServerPlayer player, Violetta violetta, PregnancyData playerData) {
        Item[] loved = {Items.CAKE, Items.SWEET_BERRIES, Items.POPPY, Items.DANDELION, Items.SUNFLOWER, Items.GOLDEN_CARROT};
        for (Item item : loved) {
            if (consumeItem(player, item)) {
                playerData.affection = clamp100(playerData.affection + 5);
                playerData.trust = clamp100(playerData.trust + 3);
                hearts(violetta);
                msg(player, "Виолетта: Ой, подарок! Обожаю. Симпатия выросла.", ChatFormatting.GREEN);
                sync(player, violetta);
                return;
            }
        }
        msg(player, "Виолетта: Для подарка подойдёт торт, ягоды, цветы или золотая морковь.", ChatFormatting.YELLOW);
    }

    private static boolean consumeItem(ServerPlayer player, Item item) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    private static void hearts(Violetta violetta) {
        if (violetta.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HEART, violetta.getX(), violetta.getY() + 2.0, violetta.getZ(), 6, 0.3, 0.4, 0.3, 0.02);
        }
    }

    private static void sync(ServerPlayer player, Violetta violetta) {
        Packets.sendSync(player, player);
        Packets.sendSync(player, violetta);
    }

    public static void handleBirthResult(ServerPlayer player, Packets.BirthResultPacket packet) {
        LivingEntity target;
        if (packet.targetEntityId == 0) {
            target = player;
        } else {
            Entity entity = player.level().getEntity(packet.targetEntityId);
            if (!(entity instanceof LivingEntity living)) return;
            target = living;
            if (player.distanceToSqr(target) > 36.0) return;
        }
        PregnancyCapability.get(target).ifPresent(data -> {
            data.pose = 0;
            Packets.broadcastSync(target);
            if (data.getStage() != 10) return;
            if (player.level() instanceof ServerLevel level) {
                if (packet.success) {
                    level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 0.9F, 0.7F);
                    level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 0.9F, 0.85F);
                } else {
                    level.playSound(null, target.getX(), target.getY() + 1.0, target.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.7F, 0.6F);
                }
            }
            if (packet.success) {
                Item baby = data.fatherType == 2 ? ModItems.BABY_ZOMBIE.get()
                        : data.fatherType == 3 ? ModItems.BABY_ENDER.get()
                        : ModItems.BABY_HUMAN.get();
                ItemStack stack = new ItemStack(baby);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
                data.afterBirth();
                msg(player, (target == player ? "Ты родил" : "Виолетта родила") + " ребёнка! Предмет получен. Началась лактация.",
                        ChatFormatting.GREEN);
                if (target != player) {
                    PregnancyCapability.get(player).ifPresent(playerData -> playerData.trust = clamp100(playerData.trust + 10));
                }
            } else {
                data.progress = Math.max(800.0, data.progress - 150.0);
                msg(player, "Схватка сорвалась — ребёнка запихнуло обратно! Стадия откатилась к 9-й. Попробуй ещё раз, когда снова вырастет до 10-й.",
                        ChatFormatting.RED);
            }
            Packets.sendSync(player, target);
            Packets.sendSync(player, player);
        });
    }

    /** Player opened (or closed) the birth screen: the target lies on its back while the ritual is running. */
    public static void handleBirthPose(ServerPlayer player, Packets.BirthPosePacket packet) {
        LivingEntity target;
        if (packet.targetEntityId == 0) {
            target = player;
        } else {
            Entity entity = player.level().getEntity(packet.targetEntityId);
            if (!(entity instanceof LivingEntity living)) return;
            target = living;
            if (player.distanceToSqr(target) > 64.0) return;
        }
        PregnancyCapability.get(target).ifPresent(data -> {
            data.pose = packet.active ? 1 : 0;
            Packets.broadcastSync(target);
        });
    }

    private static int clamp5(int value) { return Math.max(0, Math.min(5, value)); }
    private static int clamp100(int value) { return Math.max(0, Math.min(100, value)); }

    private static void msg(ServerPlayer player, String text, ChatFormatting color) {
        player.displayClientMessage(Component.literal(text).withStyle(color), false);
    }
}
