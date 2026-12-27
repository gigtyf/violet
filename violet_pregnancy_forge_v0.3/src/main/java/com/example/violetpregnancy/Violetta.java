package com.example.violetpregnancy;

import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Violetta extends PathfinderMob {
    private static final String ANCHOR_KEY = "violet_anchor";

    public Violetta(EntityType<? extends Violetta> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setInvulnerable(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    public void setAnchor(UUID id) {
        if (id != null) getPersistentData().putUUID(ANCHOR_KEY, id);
    }

    public UUID getAnchor() {
        return getPersistentData().contains(ANCHOR_KEY) ? getPersistentData().getUUID(ANCHOR_KEY) : null;
    }

    private ServerPlayer findAnchor() {
        if (level().isClientSide()) return null;
        UUID id = getAnchor();
        if (id != null && getServer() != null) {
            ServerPlayer found = getServer().getPlayerList().getPlayer(id);
            if (found != null) return found;
        }
        ServerPlayer nearest = null;
        double best = 64.0 * 64.0;
        for (Player candidate : level().players()) {
            if (!(candidate instanceof ServerPlayer player)) continue;
            double d = distanceToSqr(player);
            if (d < best) { best = d; nearest = player; }
        }
        if (nearest != null) setAnchor(nearest.getUUID());
        return nearest;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FollowAnchorGoal());
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    private class FollowAnchorGoal extends Goal {
        private int teleportCooldown = 0;

        FollowAnchorGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer player = findAnchor();
            if (player == null || !player.isAlive()) return false;
            return distanceToSqr(player) > 9.0 || player.level() != level();
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer player = findAnchor();
            return player != null && player.isAlive() && (distanceToSqr(player) > 6.0 || player.level() != level());
        }

        @Override
        public void tick() {
            ServerPlayer player = findAnchor();
            if (player == null) return;
            if (teleportCooldown > 0) teleportCooldown--;
            double distSq = distanceToSqr(player);
            Vec3 targetPos = player.position().add(0.0, 0.0, 0.0);

            if (player.level() != level() && player.level() instanceof ServerLevel targetLevel && teleportCooldown == 0) {
                teleportCooldown = 100;
                teleportTo(targetLevel, player.getX() + 1.5, player.getY(), player.getZ(),
                        java.util.Collections.emptySet(), player.getYRot(), player.getXRot());
                navigation.stop();
                return;
            }

            if (distSq > 900.0 && teleportCooldown == 0) {
                teleportCooldown = 100;
                double x = player.getX() + (random.nextDouble() - 0.5) * 4.0;
                double z = player.getZ() + (random.nextDouble() - 0.5) * 4.0;
                setPos(x, player.getY() + 0.5, z);
                setYRot(player.getYRot());
                navigation.stop();
                return;
            }

            if (distSq > 9.0) {
                navigation.moveTo(player, 1.05);
            } else {
                navigation.stop();
            }
            lookAt(player, 30.0F, 30.0F);
            targetPos.length();
        }
    }
}
