package com.example.violetpregnancy;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VioletPregnancyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GameplayEvents {
    private static Violetta currentVioletta;
    private static boolean awaitingRevival = false;

    private GameplayEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        if (entity instanceof Violetta violetta) {
            currentVioletta = violetta;
            if (!violetta.getPersistentData().getBoolean("violet_preset_set")) {
                violetta.getPersistentData().putBoolean("violet_preset_set", true);
                PregnancyCapability.get(violetta).ifPresent(PregnancyData::applyViolettaPreset);
            }
        } else if (entity instanceof Zombie || entity instanceof EnderMan) {
            if (!entity.getPersistentData().getBoolean("violet_mob_preset_set")) {
                entity.getPersistentData().putBoolean("violet_mob_preset_set", true);
                int roll = entity.level().getRandom().nextInt(100);
                int variant = roll < 45 ? 0 : roll < 80 ? 1 : 2;
                if (entity instanceof LivingEntity living) {
                    int variantCopy = variant;
                    PregnancyCapability.get(living).ifPresent(data -> data.applyMobPreset(variantCopy));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        // A scene / birth ritual can be interrupted by a logout - make sure nobody stays bent over.
        PregnancyCapability.get(player).ifPresent(data -> {
            if (data.pose != 0) {
                data.pose = 0;
                Packets.sendSync(player, player);
            }
        });
        Violetta existing = findVioletta(level.getServer());
        if (existing != null) {
            currentVioletta = existing;
            existing.setAnchor(player.getUUID());
            Packets.sendSync(player, existing);
            Packets.sendSync(player, player);
            return;
        }
        if (!awaitingRevival) {
            spawnVioletta(level, player.position().add(player.getLookAngle().scale(3.0)).add(0.0, 0.5, 0.0), player.getUUID());
        }
        Packets.sendSync(player, player);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity target) {
            Packets.sendSync(player, target);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Scenes.onLogout(player);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel serverLevel)) return;
        Scenes.tick(serverLevel);
        if (serverLevel.getGameTime() % 20 != 0) return;
        checkRevival(serverLevel);
    }

    private static void checkRevival(ServerLevel level) {
        if (!awaitingRevival) return;
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof ItemEntity corpse)) continue;
            if (!corpse.getItem().is(ModItems.VIOLETTA_CORPSE.get())) continue;
            if (!corpse.isInWater()) continue;
            List<ItemEntity> totems = level.getEntitiesOfClass(ItemEntity.class,
                    corpse.getBoundingBox().inflate(3.0),
                    item -> item.getItem().is(Items.TOTEM_OF_UNDYING) && item.isInWater());
            if (totems.isEmpty()) continue;
            Vec3 pos = corpse.position();
            corpse.discard();
            totems.get(0).discard();
            awaitingRevival = false;
            ServerPlayer nearest = null;
            double best = Double.MAX_VALUE;
            for (ServerPlayer player : level.players()) {
                double d = player.distanceToSqr(pos.x, pos.y, pos.z);
                if (d < best) { best = d; nearest = player; }
            }
            Violetta revived = spawnVioletta(level, pos, nearest == null ? null : nearest.getUUID());
            if (revived != null) {
                revived.setHealth(revived.getMaxHealth());
                level.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.5, pos.z, 30, 0.6, 0.8, 0.6, 0.05);
                for (ServerPlayer player : level.players()) {
                    if (player.distanceToSqr(pos.x, pos.y, pos.z) < 400.0) {
                        player.displayClientMessage(Component.literal("Виолетта воскресла! Вода и тотем сработали.")
                                .withStyle(ChatFormatting.GREEN), false);
                    }
                }
            }
            return;
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;

        PregnancyCapability.get(entity).ifPresent(data -> {
            if (!data.editorDone) {
                if (entity instanceof ServerPlayer player && player.tickCount == 30) {
                    Packets.sendToPlayer(player, new Packets.OpenEditorPacket());
                }
                return;
            }
            data.tickData();

            if (entity instanceof ServerPlayer player) {
                if (player.tickCount % 20 == 0) {
                    Packets.sendSync(player, player);
                    if (currentVioletta != null && currentVioletta.isAlive() && currentVioletta.level() == player.level()
                            && player.distanceToSqr(currentVioletta) < 4096.0) {
                        Packets.sendSync(player, currentVioletta);
                    }
                }
                applyPlayerStageEffects(player, data);
                if (data.overflowDeath) {
                    data.overflowDeath = false;
                    player.displayClientMessage(Component.literal("СТАДИЯ 11: живот разорвало от переполнения! Ты умер...")
                            .withStyle(ChatFormatting.RED), false);
                    player.kill();
                }
            } else if (entity instanceof Violetta violetta) {
                currentVioletta = violetta;
                if (violetta.tickCount % 20 == 0 && violetta.level() instanceof ServerLevel serverLevel) {
                    for (ServerPlayer player : serverLevel.players()) {
                        if (player.distanceToSqr(violetta) < 4096.0) Packets.sendSync(player, violetta);
                    }
                }
                if (data.overflowDeath) {
                    data.overflowDeath = false;
                    handleViolettaDeath(violetta);
                }
            } else if (entity instanceof Zombie || entity instanceof EnderMan) {
                if (data.overflowDeath) {
                    data.overflowDeath = false;
                    entity.discard();
                } else if (entity.tickCount % 20 == 0) {
                    tryMobCapture(entity, data);
                }
            }
        });
    }

    private static void applyPlayerStageEffects(ServerPlayer player, PregnancyData data) {
        if (player.tickCount % 20 != 0) return;
        int stage = data.getStage();
        if (data.fatherType == 2 && stage >= 9) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 0, false, false, false));
            if (player.tickCount % 1200 == 0) {
                player.displayClientMessage(Component.literal("Виолетта: Ты уже почти зомби... Судя по животу, черви внутри тебя почти созрели.")
                        .withStyle(ChatFormatting.RED), false);
            }
        }
        if (data.fatherType == 3 && stage >= 7 && player.tickCount % 240 == 0 && !Scenes.inScene(player)
                && player.level() instanceof ServerLevel level) {
            double x = player.getX() + (player.getRandom().nextDouble() - 0.5) * 8.0;
            double z = player.getZ() + (player.getRandom().nextDouble() - 0.5) * 8.0;
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.4, 0.8, 0.4, 0.1);
            player.setPos(x, player.getY(), z);
            player.displayClientMessage(Component.literal("Эндер-перлы внутри живота толкнулись — тебя дёрнуло телепортом!")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        }
    }

    private static void tryMobCapture(LivingEntity mob, PregnancyData mobData) {
        if (Scenes.inScene(mob)) return;
        if (!mobData.hasPenis || mobData.variant == 1) return;
        if (mob instanceof Zombie zombie && zombie.isBaby()) return;
        if (!(mob.level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) continue;
            if (player.distanceToSqr(mob) > 4.84) continue;
            boolean[] canTake = {false};
            PregnancyCapability.get(player).ifPresent(playerData ->
                    canTake[0] = playerData.editorDone && playerData.hasVagina);
            if (canTake[0]) {
                Scenes.startScene(mob, player, true, player);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Entity targetEntity = event.getTarget();

        if (targetEntity instanceof Violetta violetta) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            PregnancyCapability.get(violetta).ifPresent(data ->
                    Packets.sendToPlayer(player, new Packets.OpenViolettaPacket(violetta.getId(), data.getStage(), data.lactating)));
        } else if ((targetEntity instanceof Zombie || targetEntity instanceof EnderMan) && targetEntity instanceof LivingEntity livingTarget) {
            if (!player.isShiftKeyDown()) return;
            boolean[] ok = {false};
            PregnancyCapability.get(player).ifPresent(playerData ->
                    PregnancyCapability.get(livingTarget).ifPresent(mobData ->
                            ok[0] = playerData.hasPenis && mobData.hasVagina));
            if (ok[0] && Scenes.startScene(player, livingTarget, false, player)) {
                event.setCanceled(true);
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            }
        }
    }

    private static Violetta findVioletta(net.minecraft.server.MinecraftServer server) {
        if (server == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof Violetta violetta) return violetta;
            }
        }
        return null;
    }

    public static Violetta spawnVioletta(ServerLevel level, Vec3 pos, java.util.UUID anchor) {
        Violetta existing = findVioletta(level.getServer());
        if (existing != null) {
            currentVioletta = existing;
            return existing;
        }
        Violetta violetta = ModEntities.VIOLETTA.get().create(level);
        if (violetta == null) return null;
        BlockPos blockPos = BlockPos.containing(pos.x, pos.y, pos.z);
        int surfaceY = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, blockPos).getY();
        violetta.setPos(pos.x, Math.max(pos.y, surfaceY), pos.z);
        violetta.setYRot(anchor == null ? 0.0F : violetta.getYRot());
        if (anchor != null) violetta.setAnchor(anchor);
        violetta.setCustomName(Component.literal("Виолетта"));
        violetta.setCustomNameVisible(true);
        violetta.setPersistenceRequired();
        violetta.setInvulnerable(true);
        level.addFreshEntity(violetta);
        currentVioletta = violetta;
        PregnancyCapability.get(violetta).ifPresent(PregnancyData::applyViolettaPreset);
        return violetta;
    }

    private static void handleViolettaDeath(Violetta violetta) {
        if (violetta.level() instanceof ServerLevel level) {
            Vec3 pos = violetta.position();
            ItemEntity corpse = new ItemEntity(level, pos.x, pos.y + 0.5, pos.z,
                    new ItemStack(ModItems.VIOLETTA_CORPSE.get()));
            corpse.setDefaultPickUpDelay();
            level.addFreshEntity(corpse);
            level.sendParticles(ParticleTypes.SNEEZE, pos.x, pos.y + 1.2, pos.z, 35, 0.5, 0.7, 0.5, 0.08);
            awaitingRevival = true;
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(violetta) < 2500.0) {
                    player.displayClientMessage(Component.literal("Виолетта умерла на стадии 11! Подбери её труп, кинь его в воду и брось туда же тотем бессмертия.")
                            .withStyle(ChatFormatting.RED), false);
                }
            }
        }
        if (currentVioletta == violetta) currentVioletta = null;
        violetta.remove(Entity.RemovalReason.KILLED);
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("violet")
                .then(Commands.literal("editor").executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        Packets.sendToPlayer(player, new Packets.OpenEditorPacket());
                        return 1;
                    }
                    return 0;
                }))
                .then(Commands.literal("spawnvioletta").executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        spawnVioletta(player.serverLevel(), player.position().add(player.getLookAngle().scale(3.0)).add(0.0, 0.5, 0.0), player.getUUID());
                        return 1;
                    }
                    return 0;
                }))
                .then(Commands.literal("resetpregnancy").executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        PregnancyCapability.get(player).ifPresent(data -> {
                            data.fertilized = false;
                            data.progress = 0.0;
                            data.cumInside = 0.0;
                            data.inflation = 0.0;
                            data.lactating = false;
                            data.milk = 0.0;
                            data.frozenTicks = 0;
                            data.fatherType = 0;
                            data.overflowDeath = false;
                            Packets.sendSync(player, player);
                        });
                        return 1;
                    }
                    return 0;
                }))
                .then(Commands.literal("setstage").then(Commands.argument("stage", IntegerArgumentType.integer(0, 10)).executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        int stage = IntegerArgumentType.getInteger(source, "stage");
                        PregnancyCapability.get(player).ifPresent(data -> {
                            data.fertilized = stage > 0;
                            data.progress = stage == 0 ? 0.0 : (stage - 1) * 100.0 + 50.0;
                            data.cumInside = stage == 0 ? 0.0 : data.getCapacity() * (stage == 10 ? 0.85 : 0.5);
                            data.inflation = stage * 0.2;
                            data.fatherType = stage == 0 ? 0 : Math.max(1, data.fatherType);
                            Packets.sendSync(player, player);
                        });
                        return 1;
                    }
                    return 0;
                })))
                .then(Commands.literal("testzombie").executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        ServerLevel level = player.serverLevel();
                        Zombie zombie = new Zombie(level);
                        Vec3 pos = player.position().add(player.getLookAngle().scale(3.0));
                        zombie.setPos(pos.x, pos.y, pos.z);
                        zombie.setYRot(player.getYRot());
                        level.addFreshEntity(zombie);
                        PregnancyCapability.get(zombie).ifPresent(data -> data.applyMobPreset(2));
                        Packets.sendSync(player, zombie);
                        return 1;
                    }
                    return 0;
                }))
                .then(Commands.literal("testenderman").executes(source -> {
                    if (source.getSource().getEntity() instanceof ServerPlayer player) {
                        ServerLevel level = player.serverLevel();
                        EnderMan enderman = new EnderMan(EntityType.ENDERMAN, level);
                        Vec3 pos = player.position().add(player.getLookAngle().scale(3.0));
                        enderman.setPos(pos.x, pos.y, pos.z);
                        enderman.setYRot(player.getYRot());
                        level.addFreshEntity(enderman);
                        PregnancyCapability.get(enderman).ifPresent(data -> data.applyMobPreset(2));
                        Packets.sendSync(player, enderman);
                        return 1;
                    }
                    return 0;
                }))
        );
    }
}
