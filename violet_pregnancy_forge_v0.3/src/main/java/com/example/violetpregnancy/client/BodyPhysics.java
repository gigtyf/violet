package com.example.violetpregnancy.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Small spring-mass soft body simulation for the rigged body.
 *
 * <p>Every soft body part (breasts, belly, butt, balls, belly liquid) is a mass point with its own
 * offset from the rest pose and velocity. The simulation runs in model-local space (model pixels, +Y
 * is down) and is driven by real accelerations: gravity rotated by the current body lean, the entity's
 * own movement acceleration (walking / jumping / being pushed), scene thrusts, and collisions with
 * solid blocks (a soft part pressed against a wall or the floor really gets pushed out and squished).
 * The belly liquid is a separate, loosely sprung mass so it sloshes around inside the belly.</p>
 */
public final class BodyPhysics {
    public static final int BREAST_L = 0;
    public static final int BREAST_R = 1;
    public static final int BELLY = 2;
    public static final int BUTT_L = 3;
    public static final int BUTT_R = 4;
    public static final int LIQUID = 5;
    public static final int BALLS = 6;
    public static final int LIQUID_B = 7;
    public static final int COUNT = 8;

    /** Gravity acceleration in model pixels / s^2 (1 block = 16 px). */
    private static final double GRAVITY = 300.0;

    public static final class State {
        public final Vec3[] off = new Vec3[COUNT];
        public final Vec3[] vel = new Vec3[COUNT];
        /** Penis pendulum: deviation from the rest angle (radians) and its velocity. */
        public double penisDev = 0.0;
        public double penisVel = 0.0;
        /** Extra bend of the shaft (radians). */
        public double bend = 0.0;
        public double bendVel = 0.0;
        public double lean = 0.0;
        public double penisK = 60.0;
        public double penisC = 5.0;
        public Vec3 accelWorld = Vec3.ZERO;
        public double lastTime = -1.0;
        public int prevTick = -1;
        public Vec3 prevMove = Vec3.ZERO;
        public float jiggle = 0.0F;

        State() {
            for (int i = 0; i < COUNT; i++) {
                off[i] = Vec3.ZERO;
                vel[i] = Vec3.ZERO;
            }
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    private BodyPhysics() {}

    public static State get(LivingEntity entity) {
        int key = entity.getId();
        State state = STATES.get(key);
        if (state == null) {
            if (STATES.size() > 128) STATES.clear();
            state = new State();
            STATES.put(key, state);
        }
        return state;
    }

    /** Runs the simulation for this entity. Must be called once per frame before rendering the body. */
    public static State simulate(LivingEntity entity, double partial, double lean, double time) {
        State st = get(entity);
        st.lean = lean;
        double dt = st.lastTime < 0.0 ? 1.0 / 60.0 : time - st.lastTime;
        if (dt <= 0.0) dt = 1.0 / 240.0;
        dt = Math.min(dt, 0.05);
        st.lastTime = time;

        // Movement acceleration of the entity (only changes once per game tick, so it is stable).
        int tick = entity.tickCount;
        if (tick != st.prevTick) {
            st.prevTick = tick;
            Vec3 move = entity.getDeltaMovement();
            Vec3 dv = move.subtract(st.prevMove);
            // blocks/tick^2 -> px/s^2: * 16 * 400
            st.accelWorld = dv.scale(16.0 * 400.0);
            if (st.accelWorld.length() > 6000.0) st.accelWorld = st.accelWorld.normalize().scale(6000.0);
            st.prevMove = move;
            // Any real acceleration also makes the soft parts visibly wobble.
            st.jiggle = Math.min(1.5F, st.jiggle + (float) (st.accelWorld.length() / 3000.0));
        }
        st.jiggle *= 0.92F;

        float yawRad = entity.getYRot() * Mth.DEG_TO_RAD;
        Vec3 front = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        Vec3 right = new Vec3(-Math.cos(yawRad), 0.0, -Math.sin(yawRad));
        // Pseudo force in model-local space (opposite of the entity acceleration).
        Vec3 pseudo = toLocal(st.accelWorld.scale(-1.0), right, front, lean);
        // Gravity in model-local space: rotated by the body lean around the model X axis.
        Vec3 gLocal = new Vec3(0.0, Math.cos(lean) * GRAVITY, -Math.sin(lean) * GRAVITY);

        // Spring parameters per point: {k, damping, gravityScale, maxOffset}
        double[][] params = {
                {70.0, 7.5, 0.42, 2.3},   // BREAST_L
                {70.0, 7.5, 0.42, 2.3},   // BREAST_R
                {60.0, 8.0, 0.55, 2.6},   // BELLY
                {95.0, 9.0, 0.35, 2.0},   // BUTT_L
                {95.0, 9.0, 0.35, 2.0},   // BUTT_R
                {24.0, 1.9, 0.85, 2.6},   // LIQUID (sloshes around)
                {55.0, 5.5, 0.50, 1.8},   // BALLS
                {36.0, 2.4, 0.65, 2.0}    // LIQUID_B (secondary wave)
        };

        for (int i = 0; i < COUNT; i++) {
            double k = params[i][0];
            double c = params[i][1];
            double gs = params[i][2];
            double max = params[i][3];
            Vec3 o = st.off[i];
            Vec3 v = st.vel[i];
            double pseudoScale = i == LIQUID || i == LIQUID_B ? 0.8 : 1.0;
            double ax = -k * o.x - c * v.x + pseudo.x * pseudoScale;
            double ay = -k * o.y - c * v.y + pseudo.y * pseudoScale + gLocal.y * gs;
            double az = -k * o.z - c * v.z + pseudo.z * pseudoScale + gLocal.z * gs;
            v = new Vec3(v.x + ax * dt, v.y + ay * dt, v.z + az * dt);
            o = new Vec3(o.x + v.x * dt, o.y + v.y * dt, o.z + v.z * dt);
            double len = o.length();
            if (len > max) {
                o = o.scale(max / len);
                // Kill the outward velocity so the part presses instead of vibrating through the limit.
                double along = v.dot(o) / max;
                if (along > 0.0) v = v.subtract(o.scale(along / max));
            }
            st.off[i] = o;
            st.vel[i] = v;
        }

        // Solid block / floor collisions (real contact): the part is pushed out and its velocity stops.
        if (Math.abs(lean) < 0.9) {
            collide(entity, st, BREAST_L, new Vec3(-2.45, 2.1, -3.6), 2.3, right, front);
            collide(entity, st, BREAST_R, new Vec3(2.45, 2.1, -3.6), 2.3, right, front);
            collide(entity, st, BELLY, new Vec3(0.0, 9.5, -3.0), 2.8, right, front);
            collide(entity, st, BUTT_L, new Vec3(-2.55, 11.3, 2.6), 2.3, right, front);
            collide(entity, st, BUTT_R, new Vec3(2.55, 11.3, 2.6), 2.3, right, front);
            collide(entity, st, BALLS, new Vec3(0.0, 12.6, -2.2), 1.7, right, front);
        }

        // Penis pendulum (stiffness is provided by the renderer through erection).
        double pk = st.penisK > 0.0 ? st.penisK : 60.0;
        double pc = st.penisC > 0.0 ? st.penisC : 5.0;
        double torque = pseudo.z * 0.010 + pseudo.y * 0.002;
        double pa = -pk * st.penisDev - pc * st.penisVel + torque;
        st.penisVel += pa * dt;
        st.penisDev += st.penisVel * dt;
        st.penisDev = Mth.clamp(st.penisDev, -1.0, 1.0);
        double ba = -55.0 * st.bend - 4.0 * st.bendVel + torque * 0.5;
        st.bendVel += ba * dt;
        st.bend += st.bendVel * dt;
        st.bend = Mth.clamp(st.bend, -0.9, 0.9);
        return st;
    }

    /** Stiffness of the penis spring; the renderer sets this from the current erection level. */
    static void setPenisStiffness(State st, double k, double c) {
        st.penisK = k;
        st.penisC = c;
    }

    private static Vec3 toLocal(Vec3 world, Vec3 right, Vec3 front, double lean) {
        double cx = world.dot(right.scale(-1.0));
        // model +Y axis in world: cos(lean)*worldDown + sin(lean)*front ; model +Z axis = -front
        double lx = cx;
        double ly = world.y * (-Math.cos(lean)) + world.dot(front) * (-Math.sin(lean));
        double lz = world.dot(front) * Math.cos(lean) + world.y * Math.sin(lean);
        return new Vec3(lx, ly, lz);
    }

    private static void collide(LivingEntity entity, State st, int index, Vec3 restPx, double radiusPx,
                                Vec3 right, Vec3 front) {
        Vec3 local = restPx.add(st.off[index]);
        Vec3 w = toWorld(entity, local);
        Vec3 corrected = pushOut(entity.level(), w, radiusPx / 16.0);
        if (corrected == w) return;
        Vec3 diff = corrected.subtract(w);
        double dlx = -diff.dot(right) * 16.0;
        double dly = -diff.y * 16.0;
        double dlz = -diff.dot(front) * 16.0;
        Vec3 newOff = new Vec3(st.off[index].x + dlx, st.off[index].y + dly, st.off[index].z + dlz);
        double max = 3.0;
        if (newOff.length() > max) newOff = newOff.normalize().scale(max);
        st.off[index] = newOff;
        // remove velocity pushing into the block
        Vec3 v = st.vel[index];
        double into = -(v.x * dlx + v.y * dly + v.z * dlz);
        if (into > 0.0 && diff.lengthSqr() > 1.0E-7) {
            Vec3 n = new Vec3(dlx, dly, dlz).normalize();
            st.vel[index] = v.subtract(n.scale(v.dot(n)));
        }
    }

    private static Vec3 toWorld(LivingEntity entity, Vec3 localPx) {
        float yawRad = entity.getYRot() * Mth.DEG_TO_RAD;
        Vec3 front = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
        Vec3 right = new Vec3(-Math.cos(yawRad), 0.0, -Math.sin(yawRad));
        double ox = (-right.x) * localPx.x / 16.0 + front.x * (-localPx.z) / 16.0;
        double oz = (-right.z) * localPx.x / 16.0 + front.z * (-localPx.z) / 16.0;
        double oy = (24.0 - localPx.y) / 16.0;
        return new Vec3(entity.getX() + ox, entity.getY() + oy, entity.getZ() + oz);
    }

    /** Pushes a world point out of any solid block it overlaps. Returns the same instance if free. */
    private static Vec3 pushOut(Level level, Vec3 w, double radius) {
        BlockPos center = BlockPos.containing(w.x, w.y, w.z);
        Vec3 current = w;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(p);
                    if (state.isAir()) continue;
                    VoxelShape shape = state.getCollisionShape(level, p);
                    if (shape.isEmpty()) continue;
                    AABB box = shape.bounds().move(p.getX(), p.getY(), p.getZ()).inflate(radius);
                    if (!box.contains(current)) continue;
                    double dMinX = current.x - box.minX;
                    double dMaxX = box.maxX - current.x;
                    double dMinY = current.y - box.minY;
                    double dMaxY = box.maxY - current.y;
                    double dMinZ = current.z - box.minZ;
                    double dMaxZ = box.maxZ - current.z;
                    double px = Math.min(dMinX, dMaxX);
                    double py = Math.min(dMinY, dMaxY);
                    double pz = Math.min(dMinZ, dMaxZ);
                    if (px <= py && px <= pz) {
                        current = current.add(dMinX < dMaxX ? -px : px, 0.0, 0.0);
                    } else if (py <= pz) {
                        current = current.add(0.0, dMinY < dMaxY ? -py : py, 0.0);
                    } else {
                        current = current.add(0.0, 0.0, dMinZ < dMaxZ ? -pz : pz);
                    }
                }
            }
        }
        return current;
    }
}
