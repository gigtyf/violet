package com.example.violetpregnancy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class Scenes {
    private static final Map<UUID, Session> BY_PLAYER = new HashMap<>();

    /** Pose ids shared with the client renderer (see PregnancyData#pose). */
    public static final int POSE_NONE = 0;
    public static final int POSE_LYING = 1;
    public static final int POSE_BENT = 2;
    public static final int POSE_TOP = 3;
    /** Thrust frequency (rad/tick). Mirrored by PosedRenderer.THRUST_SPEED on the client. */
    public static final double THRUST_SPEED = 0.32;

    private Scenes() {}

    public static class Session {
        public final LivingEntity top;
        public final LivingEntity bottom;
        public final ServerPlayer player;
        public final boolean hostile;
        public final int fatherType;
        public final int escapeNeed;
        public final int totalTicks;
        public final boolean topUndressedBefore;
        public final boolean bottomUndressedBefore;
        public int ticksLeft;
        public int escapeProgress = 0;

        Session(LivingEntity top, LivingEntity bottom, ServerPlayer player, boolean hostile, int fatherType, int ticksLeft, int escapeNeed) {
            this.top = top;
            this.bottom = bottom;
            this.player = player;
            this.hostile = hostile;
            this.fatherType = fatherType;
            this.ticksLeft = ticksLeft;
            this.totalTicks = ticksLeft;
            this.escapeNeed = escapeNeed;
            this.topUndressedBefore = PregnancyCapability.get(top).map(d -> d.undressed).orElse(false);
            this.bottomUndressedBefore = PregnancyCapability.get(bottom).map(d -> d.undressed).orElse(false);
        }
    }

    public static boolean inScene(LivingEntity entity) {
        if (entity == null) return false;
        for (Session session : BY_PLAYER.values()) {
            if (session.top == entity || session.bottom == entity) return true;
        }
        return false;
    }

    /** Sets the pose field on an entity (0 = none) and tells everyone nearby. */
    public static void setPose(LivingEntity entity, int pose) {
        if (entity == null) return;
        PregnancyCapability.get(entity).ifPresent(data -> {
            if (data.pose == pose) return;
            data.pose = pose;
            Packets.broadcastSync(entity);
        });
    }

    public static boolean startScene(LivingEntity top, LivingEntity bottom, boolean hostile, ServerPlayer player) {
        if (top == null || bottom == null || !top.isAlive() || !bottom.isAlive()) return false;
        if (inScene(top) || inScene(bottom)) return false;
        if (player == null) return false;

        int father = 1;
        if (top instanceof Zombie) father = 2;
        else if (top instanceof EnderMan) father = 3;

        double multiplier = PregnancyCapability.get(top).map(d -> d.getSpermMultiplier()).orElse(1.0);
        int escapeNeed = (int) Math.min(70, 38 + multiplier * 4.0);
        Session session = new Session(top, bottom, player, hostile, father, hostile ? 240 : 160, escapeNeed);
        BY_PLAYER.put(player.getUUID(), session);

        if (top instanceof Mob mob) { mob.setNoAi(true); mob.setTarget(null); }
        if (bottom instanceof Mob mob) { mob.setNoAi(true); mob.setTarget(null); }

        // Line the couple up: the bottom faces away from the top, both look the same way.
        Vec3 dir = bottom.position().subtract(top.position());
        if (dir.horizontalDistanceSqr() > 0.01) {
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            face(bottom, yaw);
            face(top, yaw);
        }
        positionTop(session);

        if (player == bottom || player == top) {
            lockPlayer(player);
        }
        setPose(bottom, POSE_BENT);
        setPose(top, POSE_TOP);
        // In a scene both partners are naked so the body parts (breasts, penis, ...) are visible.
        setUndressed(top, true);
        setUndressed(bottom, true);

        if (hostile && player == bottom) {
            Packets.sendToPlayer(player, new Packets.OpenStrugglePacket(session.ticksLeft));
        }
        String who = top instanceof Zombie ? "Зомби" : top instanceof EnderMan ? "Эндермен" : top instanceof Violetta ? "Виолетта" : "Партнёр";
        if (player == bottom) {
            msg(player, who + " схватил тебя! Не дай ему кончить внутрь" + (hostile ? " — вырывайся (пробел / клики)!" : "..."), ChatFormatting.RED);
        } else if (player == top) {
            msg(player, "Ты трахаешь " + nameOf(bottom) + "...", ChatFormatting.LIGHT_PURPLE);
        }
        return true;
    }

    private static void face(LivingEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.yRotO = yaw;
        entity.setYBodyRot(yaw);
        entity.yBodyRotO = yaw;
        entity.setYHeadRot(yaw);
        entity.yHeadRotO = yaw;
    }

    private static String nameOf(LivingEntity entity) {
        if (entity instanceof Violetta) return "Виолетту";
        if (entity instanceof Zombie) return "зомби";
        if (entity instanceof EnderMan) return "эндермена";
        if (entity instanceof ServerPlayer p) return p.getGameProfile().getName();
        return "цель";
    }

    public static void escape(ServerPlayer player) {
        Session session = BY_PLAYER.get(player.getUUID());
        if (session == null || !session.hostile) return;
        session.escapeProgress++;
        if (session.escapeProgress >= session.escapeNeed) {
            finish(session, false, true, true);
            msg(player, "Ты вырвался! Моб оглушён на несколько секунд.", ChatFormatting.GREEN);
        }
    }

    public static void tick(ServerLevel level) {
        if (BY_PLAYER.isEmpty()) return;
        for (Session session : new ArrayList<>(BY_PLAYER.values())) {
            if (!session.top.isAlive() || !session.bottom.isAlive()) {
                finish(session, false, false, true);
                continue;
            }
            if (session.player == session.top || session.player == session.bottom) {
                lockPlayer(session.player);
            }
            positionTop(session);
            playSceneSounds(level, session);
            if (session.ticksLeft % 10 == 0) {
                spawnParticles(level, session, 12);
            }
            // Arousal builds up during the scene -> the penis grows from soft to erect automatically.
            if (session.ticksLeft % 20 == 0) {
                PregnancyCapability.get(session.player).ifPresent(d -> d.lust = Math.min(100, d.lust + 2));
                PregnancyCapability.get(session.top).ifPresent(d -> d.lust = Math.min(100, d.lust + 2));
                PregnancyCapability.get(session.bottom).ifPresent(d -> d.lust = Math.min(100, d.lust + 2));
                Packets.sendSync(session.player, session.player);
                if (session.top instanceof Violetta) Packets.sendSync(session.player, session.top);
                if (session.bottom instanceof Violetta) Packets.sendSync(session.player, session.bottom);
            }
            session.ticksLeft--;
            if (session.ticksLeft <= 0) {
                finish(session, true, false, true);
            }
        }
    }

    /**
     * Keeps the top partner right behind the bottom partner's hips and plays the thrusting motion:
     * the top slides forward/back with a sinusoid and leans in on every push (the lean itself is
     * animated client-side by PoseRenderer from the pose id).
     */
    private static void positionTop(Session session) {
        LivingEntity bottom = session.bottom;
        LivingEntity top = session.top;
        float yaw = bottom.getYRot();
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        if (forward.horizontalDistanceSqr() > 0.001) {
            forward = new Vec3(forward.x, 0.0, forward.z).normalize();
        }
        // Phase comes from the entity's own tick counter so the client-side rig leans in the same rhythm.
        double time = top.tickCount * THRUST_SPEED;
        double thrust = Math.sin(time);
        double behind = 0.80 + (bottom instanceof ServerPlayer ? 0.14 : 0.0);
        Vec3 desired = bottom.position().subtract(forward.scale(behind - thrust * 0.34));
        double bob = Math.max(0.0, thrust) * 0.04;
        top.setPos(desired.x, bottom.getY() + bob, desired.z);
        face(top, yaw);
        // The bottom mob (if any) is pushed forward a tiny bit on every thrust; players stay put.
        if (bottom instanceof Mob) {
            Vec3 push = forward.scale(Math.max(0.0, thrust) * 0.05);
            bottom.setPos(bottom.getX() + push.x, bottom.getY(), bottom.getZ() + push.z);
            face(bottom, yaw);
        }
    }

    private static void spawnParticles(ServerLevel level, Session session, int count) {
        Vec3 pos = session.bottom.position().add(0.0, 1.0, 0.0);
        if (session.fatherType == 3) {
            level.sendParticles(new DustParticleOptions(new Vector3f(0.65F, 0.25F, 1.0F), 1.2F),
                    pos.x, pos.y, pos.z, count, 0.3, 0.3, 0.3, 0.05);
        } else if (session.fatherType == 2) {
            level.sendParticles(new DustParticleOptions(new Vector3f(0.35F, 0.85F, 0.35F), 1.2F),
                    pos.x, pos.y, pos.z, count, 0.3, 0.3, 0.3, 0.05);
        } else {
            level.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 0.4, pos.z, 2, 0.3, 0.3, 0.3, 0.02);
        }
        // Splash just behind the bottom partner, where the bodies meet.
        Vec3 forward = Vec3.directionFromRotation(0.0F, session.bottom.getYRot());
        double ix = pos.x - forward.x * 0.45;
        double iz = pos.z - forward.z * 0.45;
        level.sendParticles(ParticleTypes.SPLASH, ix, pos.y - 0.35, iz, 6, 0.12, 0.1, 0.12, 0.05);
    }

    /** Wet thrusting sound on every push and a voice (moan / zombie groaning / enderman vwoop) now and then. */
    private static void playSceneSounds(ServerLevel level, Session session) {
        int tick = session.top.tickCount;
        Vec3 pos = session.bottom.position().add(0.0, 1.1, 0.0);
        if (tick % 20 == 10) {
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS,
                    0.55F, 0.85F + level.random.nextFloat() * 0.3F);
        }
        if (tick % 40 == 5) {
            SoundEvent voice;
            float pitch;
            if (session.top instanceof Zombie) {
                voice = SoundEvents.ZOMBIE_AMBIENT;
                pitch = 0.85F;
            } else if (session.top instanceof EnderMan) {
                voice = SoundEvents.ENDERMAN_AMBIENT;
                pitch = 1.25F;
            } else if (session.top instanceof Violetta || session.bottom instanceof Violetta) {
                voice = SoundEvents.PLAYER_BREATH;
                pitch = 1.35F;
            } else {
                // A low-pitched hurt grunt reads as a moan.
                voice = SoundEvents.PLAYER_HURT;
                pitch = 0.55F;
            }
            level.playSound(null, pos.x, pos.y, pos.z, voice, SoundSource.PLAYERS, 0.7F, pitch);
        }
    }

    private static void lockPlayer(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 20, false, false, false));
    }

    private static void setUndressed(LivingEntity entity, boolean value) {
        PregnancyCapability.get(entity).ifPresent(data -> {
            if (data.undressed != value) {
                data.undressed = value;
                Packets.broadcastSync(entity);
            }
        });
    }

    public static void finish(Session session, boolean climax, boolean escaped, boolean notify) {
        BY_PLAYER.remove(session.player.getUUID());
        if (session.top instanceof Mob mob) {
            mob.setNoAi(false);
            mob.setTarget(null);
        }
        if (session.bottom instanceof Mob mob) {
            mob.setNoAi(false);
            if (!(mob instanceof net.minecraft.world.entity.monster.Monster)) mob.setTarget(null);
        }
        if (session.player != null) {
            session.player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        setPose(session.bottom, POSE_NONE);
        setPose(session.top, POSE_NONE);
        setUndressed(session.top, session.topUndressedBefore);
        setUndressed(session.bottom, session.bottomUndressedBefore);

        if (climax) {
            double multiplier = PregnancyCapability.get(session.top).map(d -> d.getSpermMultiplier()).orElse(0.0);
            double amount = 8.0 * multiplier;
            PregnancyCapability.get(session.bottom).ifPresent(data -> data.addCum(amount, session.fatherType, data.hasVagina));
            if (session.player != null && session.player.level() instanceof ServerLevel serverLevel) {
                spawnParticles(serverLevel, session, 45);
                Vec3 spos = session.bottom.position().add(0.0, 1.1, 0.0);
                serverLevel.playSound(null, spos.x, spos.y, spos.z, SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 1.0F, 0.7F);
                serverLevel.playSound(null, spos.x, spos.y, spos.z, SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.9F, 0.6F);
                if (session.player == session.bottom) {
                    String fluid = session.fatherType == 3 ? "фиолетовая сперма" : session.fatherType == 2 ? "зомби-сперма" : "сперма";
                    msg(session.player, "Внутрь кончили! Объём: ~" + Math.round(amount) +
                            " (" + fluid + "). Живот раздувает, шкала плодовитости растёт...", ChatFormatting.RED);
                } else if (session.player == session.top) {
                    msg(session.player, "Ты кончил внутрь (" + Math.round(amount) + ").", ChatFormatting.LIGHT_PURPLE);
                }
            }
            // Small relationship bonus when Violetta is involved.
            if ((session.top instanceof Violetta || session.bottom instanceof Violetta) && session.player != null) {
                PregnancyCapability.get(session.player).ifPresent(data -> {
                    data.lust = clamp(data.lust + 3);
                    data.affection = clamp(data.affection + 1);
                });
            }
        }

        if (escaped && session.top instanceof Mob mob) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, true, true));
        }

        if (notify && session.player != null && session.hostile) {
            Packets.sendToPlayer(session.player, new Packets.CloseScreenPacket());
        }
        if (session.player != null) {
            Packets.sendSync(session.player, session.player);
            if (session.top instanceof Violetta) Packets.sendSync(session.player, session.top);
            if (session.bottom instanceof Violetta) Packets.sendSync(session.player, session.bottom);
        }
    }

    public static void onLogout(ServerPlayer player) {
        Session session = BY_PLAYER.get(player.getUUID());
        if (session != null) finish(session, false, false, false);
    }

    private static int clamp(int value) { return Math.max(0, Math.min(100, value)); }

    private static void msg(ServerPlayer player, String text, ChatFormatting color) {
        player.displayClientMessage(Component.literal(text).withStyle(color), false);
    }
}
