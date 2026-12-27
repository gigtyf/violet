package com.example.violetpregnancy.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One continuous smooth body surface.
 *
 * <p>All body parts (torso, neck, shoulders, arms, legs, breasts, belly, butt, penis, balls, Violetta's
 * clothes) are signed-distance primitives that are smooth-unioned into a single field, then extracted
 * as one closed triangle soup by surface nets. Because the parts are separate primitives that are
 * blended into the torso surface, the result reads as one whole body while every breast / butt cheek
 * still has its own weight mask and can move, sag and squish on its own (see {@link #deformAll}).</p>
 *
 * <p>Model space: 1 unit = 1 model pixel (1/16 block), +Y goes down, the character faces -Z. Meshes
 * are built once per quantized body configuration and cached; per frame only the vertex deformation
 * runs.</p>
 */
public final class BodyMesh {
    /** Grid step of the surface extraction, in model pixels. */
    public static final float STEP = 0.50F;
    private static final int MAX_CACHE = 48;

    private BodyMesh() {}

    // ------------------------------------------------------------------ primitives

    private static final int P_ELL = 0, P_CAP = 1, P_PROF = 2;

    public static final class Shape {
        static final int G_LEG_L = 0, G_LEG_R = 1, G_ARM_L = 2, G_ARM_R = 3;

        final List<float[]> prims = new ArrayList<>();
        final int[][] groups = {{0, 0}, {0, 0}, {0, 0}, {0, 0}};
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;

        boolean clothed;
        float bs;
        float tintR, tintG, tintB;
        float hairR, hairG, hairB;
        int expr;
        boolean hasBreast, hasBelly, hasButt, hasPen, hasBalls;
        float bX, bY, bZ, bRz;
        float beX, beY, beZ, beRx, beRy, beRz;
        float buX, buY, buZ;
        float buR;
        float penX, penY, penZ, penRad, penLen;
        float armPX, armPY, legPX, legPY;
        int penStart, penEnd, ballsStart, ballsEnd;

        private void grow(float x0, float y0, float z0, float x1, float y1, float z1) {
            if (x0 < minX) minX = x0;
            if (y0 < minY) minY = y0;
            if (z0 < minZ) minZ = z0;
            if (x1 > maxX) maxX = x1;
            if (y1 > maxY) maxY = y1;
            if (z1 > maxZ) maxZ = z1;
        }

        void ell(float x, float y, float z, float rx, float ry, float rz, float k) {
            prims.add(new float[]{P_ELL, x, y, z, rx, ry, rz, k});
            grow(x - rx, y - ry, z - rz, x + rx, y + ry, z + rz);
        }

        void cap(float ax, float ay, float az, float bx, float by, float bz, float ra, float rb, float k) {
            prims.add(new float[]{P_CAP, ax, ay, az, bx, by, bz, ra, rb, k});
            grow(Math.min(ax - ra, bx - rb), Math.min(ay - ra, by - rb), Math.min(az - ra, bz - rb),
                    Math.max(ax + ra, bx + rb), Math.max(ay + ra, by + rb), Math.max(az + ra, bz + rb));
        }

        void profile(float[] keys, float zc0, float zc1, float k) {
            float[] pr = new float[4 + keys.length];
            pr[0] = P_PROF;
            pr[1] = zc0;
            pr[2] = zc1;
            pr[3] = k;
            System.arraycopy(keys, 0, pr, 4, keys.length);
            prims.add(pr);
            int n = keys.length / 4;
            float yFirst = keys[0], yLast = keys[4 * (n - 1)];
            for (int i = 0; i < n; i++) {
                float y = keys[4 * i], rx = keys[4 * i + 1], rz = keys[4 * i + 2], zc = keys[4 * i + 3];
                grow(-rx, y, zc - rz, rx, y, zc + rz);
            }
        }

        void begin(int g) {
            groups[g][0] = prims.size();
            groups[g][1] = prims.size();
        }

        void end(int g) {
            groups[g][1] = prims.size();
        }

        static float primD(float[] pr, float x, float y, float z) {
            int type = (int) pr[0];
            if (type == P_ELL) {
                float qx = (x - pr[1]) / pr[4], qy = (y - pr[2]) / pr[5], qz = (z - pr[3]) / pr[6];
                float k0 = (float) Math.sqrt(qx * qx + qy * qy + qz * qz);
                float ax = qx / pr[4], ay = qy / pr[5], az = qz / pr[6];
                float k1 = (float) Math.sqrt(ax * ax + ay * ay + az * az);
                if (k1 < 1.0E-4F) k1 = 1.0E-4F;
                return k0 * (k0 - 1.0F) / k1;
            }
            if (type == P_CAP) {
                float ux = pr[4] - pr[1], uy = pr[5] - pr[2], uz = pr[6] - pr[3];
                float len2 = ux * ux + uy * uy + uz * uz;
                float t = len2 > 1.0E-6F
                        ? ((x - pr[1]) * ux + (y - pr[2]) * uy + (z - pr[3]) * uz) / len2 : 0.0F;
                if (t < 0.0F) t = 0.0F;
                else if (t > 1.0F) t = 1.0F;
                float px = pr[1] + ux * t, py = pr[2] + uy * t, pz = pr[3] + uz * t;
                float dx = x - px, dy = y - py, dz = z - pz;
                return (float) Math.sqrt(dx * dx + dy * dy + dz * dz) - (pr[7] + (pr[8] - pr[7]) * t);
            }
            int n = (pr.length - 4) / 4;
            float yFirst = pr[4], yLast = pr[4 + 4 * (n - 1)];
            float yr = y < yFirst ? yFirst : (y > yLast ? yLast : y);
            float rx = profAt(pr, n, yr, 1), rz = profAt(pr, n, yr, 2);
            float zc = profAt(pr, n, yr, 3);
            float ex = x / rx, ez = (z - zc) / rz;
            float e = (float) Math.sqrt(ex * ex + ez * ez);
            float rmean = (float) Math.sqrt(rx * rz);
            float dr = (e - 1.0F) * rmean;
            float a = dr + rmean, dy = y - yr;
            return (float) Math.sqrt(a * a + dy * dy) - rmean;
        }

        static float profAt(float[] pr, int n, float y, int col) {
            if (y <= pr[4]) return pr[4 + col];
            if (y >= pr[4 + 4 * (n - 1)]) return pr[4 + 4 * (n - 1) + col];
            int i = 0;
            while (i < n - 2 && y > pr[4 + 4 * (i + 1)]) i++;
            float y0 = pr[4 + 4 * i], y1 = pr[4 + 4 * (i + 1)];
            float h = y1 - y0, t = (y - y0) / h;
            float v0 = pr[4 + 4 * i + col], v1 = pr[4 + 4 * (i + 1) + col];
            float m0 = i == 0 ? (v1 - v0) / h
                    : (v1 - pr[4 + 4 * (i - 1) + col]) / (y1 - pr[4 + 4 * (i - 1)]);
            float m1 = i == n - 2 ? (v1 - v0) / h
                    : (pr[4 + 4 * (i + 2) + col] - v0) / (pr[4 + 4 * (i + 2)] - y0);
            float t2 = t * t, t3 = t2 * t;
            return (2 * t3 - 3 * t2 + 1) * v0 + (t3 - 2 * t2 + t) * h * m0
                    + (-2 * t3 + 3 * t2) * v1 + (t3 - t2) * h * m1;
        }

        float raw(float x, float y, float z) {
            float d = 1.0E9F;
            for (int i = 0; i < prims.size(); i++) {
                if (isLimbPrim(i)) continue;
                float[] pr = prims.get(i);
                int type = (int) pr[0];
                float k = type == P_PROF ? pr[3] : (type == P_CAP ? pr[9] : pr[7]);
                d = smin(d, primD(pr, x, y, z), k);
            }
            // Legs join the hips only near the crotch; below that they stay hard-separated
            // so the inner thighs can never web together.
            float ky = 0.85F * (1.0F - smooth(12.3F, 13.7F, y)) + 0.12F;
            for (int g = 0; g < 2; g++) {
                d = smin(d, groupDist(x, y, z, g), ky);
            }
            // Arms blend into the shoulder smoothly, but below the shoulder they are
            // hard-separated so they can never fuse with chest, breasts, belly or hips.
            float ka = 1.0F * (1.0F - smooth(2.9F, 3.9F, y));
            for (int g = 2; g < 4; g++) {
                d = smin(d, groupDist(x, y, z, g), ka);
            }
            return d;
        }

        private boolean isLimbPrim(int i) {
            for (int g = 0; g < 4; g++) {
                if (i >= groups[g][0] && i < groups[g][1]) return true;
            }
            return false;
        }

        float groupDist(float x, float y, float z, int g) {
            int from = groups[g][0], to = groups[g][1];
            float d = 1.0E9F;
            for (int i = from; i < to; i++) {
                d = Math.min(d, primD(prims.get(i), x, y, z));
            }
            return d;
        }

        float distExcept(float x, float y, float z, int g) {
            int from = groups[g][0], to = groups[g][1];
            float d = 1.0E9F;
            for (int i = 0; i < prims.size(); i++) {
                if (i >= from && i < to) continue;
                d = Math.min(d, primD(prims.get(i), x, y, z));
            }
            return d;
        }

        float restDist(float x, float y, float z) {
            float d = 1.0E9F;
            for (int i = 0; i < prims.size(); i++) {
                if (i >= penStart && i < penEnd) continue;
                d = Math.min(d, primD(prims.get(i), x, y, z));
            }
            return d;
        }

        float clothMask(float x, float y, float z) {
            if (!clothed) return 0.0F;
            float ax = Math.abs(x);
            float hem = ax > 3.5F ? 12.25F : 11.7F;
            float hood = (1.0F - smooth(hem - 0.5F, hem + 0.4F, y)) * smooth(0.45F, 1.1F, y);
            float pants = smooth(12.2F, 12.7F, y) * (1.0F - smooth(21.85F, 22.45F, y));
            return Math.max(hood, pants);
        }

        float eval(float x, float y, float z) {
            float d = raw(x, y, z);
            if (clothed) d -= 0.55F * clothMask(x, y, z);
            return d;
        }
    }

    private static float smin(float a, float b, float k) {
        if (k <= 1.0E-4F) return Math.min(a, b);
        float h = k - Math.abs(a - b);
        if (h < 0.0F) h = 0.0F;
        h /= k;
        return Math.min(a, b) - h * h * k * 0.25F;
    }

    private static float clamp(float v, float a, float b) {
        return v < a ? a : (v > b ? b : v);
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private static float smooth(float a, float b, float x) {
        float t = clamp01((x - a) / (b - a));
        return t * t * (3.0F - 2.0F * t);
    }

    private static float len3(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    // ------------------------------------------------------------------ shape

    static Shape buildShape(int bust, int hips, boolean lactating, float bs2, boolean clothed,
                            boolean hasPenis, int penisLength, int penisGirth, int balls,
                            float tr, float tg, float tb, float hr, float hg, float hb, int expr) {
        Shape s = new Shape();
        s.clothed = clothed;
        s.tintR = tr;
        s.tintG = tg;
        s.tintB = tb;
        s.hairR = hr;
        s.hairG = hg;
        s.hairB = hb;
        s.expr = expr;
        float bs = 0.75F + bust * 0.42F + (lactating ? 0.10F : 0.0F);
        s.bs = bs;
        // Torso profile measured directly from Elise.blend "Elise - Cuerpo":
        // local y-up torso y[-0.32,1.46] mapped onto our torso segment y[0,12]:
        // ourY = (1.46 - y) * 6.742, widths x6.742, our front = -zElise. Rows: [ourY, rx, rz, zc].
        float hs = 0.80F + 0.10F * hips;
        float bf2 = bust == 0 ? 0.45F : 0.62F + 0.19F * bust;
        float[][] baseProf = {
                {0.13F, 2.93F, 1.63F, 0.19F}, {0.74F, 2.95F, 1.75F, 0.13F}, {1.41F, 2.95F, 1.81F, 0.06F},
                {2.02F, 2.82F, 1.92F, -0.04F}, {2.63F, 2.92F, 2.07F, -0.23F}, {3.24F, 2.98F, 2.19F, -0.53F},
                {3.84F, 3.02F, 2.23F, -0.67F}, {4.45F, 3.00F, 2.18F, -0.70F}, {5.06F, 2.76F, 2.09F, -0.61F},
                {5.67F, 2.48F, 1.60F, 0.0F}, {6.28F, 2.60F, 1.60F, 0.11F}, {6.88F, 3.05F, 1.83F, 0.34F},
                {7.49F, 3.42F, 2.05F, 0.55F}, {8.10F, 3.84F, 2.25F, 0.75F}, {8.64F, 4.03F, 2.35F, 0.85F},
                {9.32F, 4.27F, 2.48F, 0.99F}, {9.92F, 4.29F, 2.48F, 0.99F}, {10.53F, 4.23F, 2.38F, 1.01F},
                {11.07F, 4.07F, 2.01F, 1.19F}, {11.74F, 3.51F, 1.36F, 1.23F}
        };
        float[] profKeys = new float[baseProf.length * 4];
        for (int i = 0; i < baseProf.length; i++) {
            float y = baseProf[i][0], rx = baseProf[i][1], rz = baseProf[i][2], zc = baseProf[i][3];
            float front = zc - rz, back = zc + rz;
            float rx2 = rx * hs;
            if (y <= 5.1F) {
                rx2 *= 0.90F + 0.10F * bf2;
                front = -1.5F * hs + (front + 1.5F) * bf2 * hs;
                back *= hs;
            } else {
                front *= hs;
                back *= hs;
            }
            profKeys[i * 4] = y;
            profKeys[i * 4 + 1] = rx2;
            profKeys[i * 4 + 2] = (back - front) / 2.0F;
            profKeys[i * 4 + 3] = (back + front) / 2.0F;
        }
        s.profile(profKeys, 0.0F, 0.35F, 0.0F);
        s.cap(0.0F, 0.65F, 0.05F, 0.0F, -0.55F, 0.05F, 1.18F, 1.08F, 0.9F);              // neck
        for (int i = 0; i < 2; i++) {
            float sx = i == 0 ? -1.0F : 1.0F;
            s.cap(0.70F * sx, 1.05F, 0.02F, 3.00F * sx, 1.70F, 0.0F, 1.12F, 1.32F, 1.0F);   // sloping shoulder
        }

        // ---- smooth head (skull + jaw, one surface with the neck; painted face in colours) ----
        s.ell(0.0F, -4.10F, 0.05F, 3.70F, 4.20F, 3.70F, 0.85F);
        s.ell(0.0F, -1.50F, -0.25F, 2.95F, 2.40F, 3.10F, 0.80F);

        // Big bust pushes the arms slightly outward so they rest beside the breasts, not in them;
        // the base offset keeps the hands clear of the thighs (no surface-net bridges).
        float armDx = 0.55F + 0.55F * Math.max(0.0F, bs - 1.1F);
        float legX = 2.35F + 0.06F * hips;
        s.armPX = 3.85F + armDx;
        s.armPY = 2.9F;
        s.legPX = legX;
        s.legPY = 12.0F;

        // ---- legs ----
        for (int i = 0; i < 2; i++) {
            float sx = i == 0 ? -1.0F : 1.0F;
            int g = i == 0 ? Shape.G_LEG_L : Shape.G_LEG_R;
            s.begin(g);
            float x = legX * sx;
            s.cap(x, 11.4F, 0.02F, x * 0.985F, 16.5F, 0.05F, 1.72F, 1.42F, 0.35F);          // thigh
            s.cap(x * 0.985F, 16.5F, 0.05F, x * 0.97F, 21.5F, 0.12F, 1.45F, 1.05F, 0.25F);   // calf
            s.ell(x * 0.97F, 22.80F, -0.72F, 1.05F, 1.00F, 2.20F, 0.25F);                    // foot
            s.end(g);
        }

        // ---- arms ----
        for (int i = 0; i < 2; i++) {
            float sx = i == 0 ? -1.0F : 1.0F;
            int g = i == 0 ? Shape.G_ARM_L : Shape.G_ARM_R;
            s.begin(g);
            s.ell((3.75F + armDx) * sx, 2.45F, 0.02F, 1.55F, 1.55F, 1.50F, 0.3F);            // deltoid
            s.cap((4.15F + armDx) * sx, 2.75F, 0.0F, (4.80F + armDx) * sx, 11.85F, -0.15F, 1.45F, 1.12F, 0.3F); // arm
            s.ell((4.92F + armDx) * sx, 12.85F, -0.30F, 1.08F, 1.35F, 1.25F, 0.3F);          // hand
            s.end(g);
        }

        // ---- breasts (separate soft primitives, smooth-blended into the chest) ----
        float brx = Math.min(1.02F * bs, 2.05F), bry = Math.min(1.08F * bs, 2.15F), brz = Math.min(1.18F * bs, 2.30F);
        float bcx = 0.75F + 0.55F * bs;
        float bcy = 4.15F + 0.06F * bs;
        float bcz = ((-1.50F - 1.39F * bf2) * hs - 0.25F * hs) + brz;
        s.bX = bcx;
        s.bY = bcy;
        s.bZ = bcz;
        s.bRz = brz;
        s.hasBreast = bust > 0;
        if (bust > 0) {
            s.ell(-bcx, bcy, bcz, brx, bry, brz, 0.85F);
            s.ell(bcx, bcy, bcz, brx, bry, brz, 0.85F);
            float tipZ = bcz - brz * 0.98F;
            float nr = 0.18F * bs + 0.06F;
            s.ell(-bcx, bcy + 0.18F * bs, tipZ, nr, nr, nr * 0.8F, 0.25F);
            s.ell(bcx, bcy + 0.18F * bs, tipZ, nr, nr, nr * 0.8F, 0.25F);
        }

        // ---- belly ----
        s.hasBelly = bs2 > 0.01F;
        if (s.hasBelly) {
            float y = 9.80F + 0.10F * bs2;
            float z = -(0.30F + 0.22F * bs2);
            float rx = Math.min(1.05F * bs2, 2.35F);
            float ry = Math.min(1.45F * bs2, 2.65F);
            float rz = Math.min(1.55F * bs2, 3.9F);
            s.ell(0.0F, y, z, rx, ry, rz, 1.0F);
            s.beX = 0.0F;
            s.beY = y;
            s.beZ = z;
            s.beRx = rx;
            s.beRy = ry;
            s.beRz = rz;
        }

        // ---- butt (two separate cheeks, smooth-blended into the hips) ----
        float bf = 0.95F + 0.10F * hips;
        float apx = 1.95F * bf, apy = 10.60F, apz = 1.75F;
        float arx = 1.45F * bf, ary = 1.40F * bf, arz = 1.90F * bf;
        s.buX = apx;
        s.buY = apy;
        s.buZ = apz;
        s.buR = (arx + ary + arz) / 3.0F;
        s.hasButt = hips > 0;
        if (hips > 0) {
            s.ell(-apx, apy, apz, arx, ary, arz, 0.75F);
            s.ell(apx, apy, apz, arx, ary, arz, 0.75F);
        }

        // ---- penis + balls ----
        boolean male = hasPenis && !clothed && (penisLength > 0 || penisGirth > 0 || balls > 0);
        s.penStart = s.prims.size();
        s.ballsStart = s.prims.size();
        s.penEnd = s.prims.size();
        s.ballsEnd = s.prims.size();
        if (male) {
            float g = 0.55F + penisGirth * 0.30F;
            float rad = 0.72F * g;
            float L = 1.8F + penisLength * 0.95F;
            float rx0 = 0.0F, ry0 = 11.05F, rz0 = -1.65F;
            s.cap(rx0, ry0, rz0, rx0, ry0 + L * 0.36F, rz0, rad * 1.02F, rad, 0.85F);
            s.cap(rx0, ry0 + L * 0.36F, rz0, rx0, ry0 + L * 0.72F, rz0, rad, rad * 0.96F, 0.6F);
            s.cap(rx0, ry0 + L * 0.72F, rz0, rx0, ry0 + L, rz0, rad * 0.96F, rad * 0.88F, 0.6F);
            s.ell(rx0, ry0 + L + rad * 0.30F, rz0, rad * 1.08F, rad * 1.25F, rad * 1.08F, 0.4F);
            s.hasPen = true;
            s.penX = rx0;
            s.penY = ry0;
            s.penZ = rz0;
            s.penRad = rad;
            s.penLen = L;
            s.ballsStart = s.prims.size();
            if (balls > 0) {
                float bsc = 0.45F + balls * 0.26F;
                float ballsX = 0.34F + 0.55F * bsc;
                float by = 12.25F + 0.12F * bsc;
                float bz = -0.95F;
                float br = 0.82F * bsc;
                s.ell(-ballsX, by, bz, br * 0.95F, br, br, 0.75F);
                s.ell(ballsX, by, bz, br * 0.95F, br, br, 0.75F);
                s.hasBalls = true;
            }
            s.ballsEnd = s.prims.size();
            s.penEnd = s.prims.size();
        }

        // ---- hood (clothed only) ----
        if (clothed) {
            s.ell(0.0F, 1.7F, 1.35F, 2.55F, 1.85F, 1.35F, 0.7F);
        }
        return s;
    }

    // ------------------------------------------------------------------ mesh

    public static final class Mesh {
        float[] px, py, pz, nx, ny, nz, cr, cg, cb;
        float[] wB, wBe, wBu, wBa, wPen, wArm, wLeg;
        float[] fx, fy, fz;
        int[] quads;
        int vcount, qcount;

        boolean hasBreast, hasBelly, hasButt, hasPen, hasBalls;
        float bs;
        float bX, bY, bZ;
        float beX, beY, beZ, beRx, beRy, beRz;
        float buX, buY, buZ;
        float penX, penY, penZ, penLen;
        float armPX, armPY, legPX, legPY;
    }

    private static final class FList {
        float[] a = new float[6144];
        int n = 0;

        void add(float v) {
            if (n == a.length) a = Arrays.copyOf(a, n * 2);
            a[n++] = v;
        }
    }

    private static final class IList {
        int[] a = new int[4096];
        int n = 0;

        void add(int v) {
            if (n == a.length) a = Arrays.copyOf(a, n * 2);
            a[n++] = v;
        }
    }

    private static Mesh surfaceNets(Shape s) {
        float h = STEP;
        float minX = s.minX - 1.2F, maxX = s.maxX + 1.2F;
        float minY = s.minY - 1.2F, maxY = s.maxY + 1.2F;
        float minZ = s.minZ - 1.2F, maxZ = s.maxZ + 1.2F;
        int nx = (int) Math.ceil((maxX - minX) / h) + 1;
        int ny = (int) Math.ceil((maxY - minY) / h) + 1;
        int nz = (int) Math.ceil((maxZ - minZ) / h) + 1;
        float[] field = new float[nx * ny * nz];
        for (int i = 0; i < nx; i++) {
            float x = minX + i * h;
            for (int j = 0; j < ny; j++) {
                float y = minY + j * h;
                int base = (i * ny + j) * nz;
                for (int k = 0; k < nz; k++) {
                    field[base + k] = s.eval(x, y, minZ + k * h);
                }
            }
        }
        int cx = nx - 1, cy = ny - 1, cz = nz - 1;
        int[] cellVert = new int[cx * cy * cz];
        Arrays.fill(cellVert, -1);
        FList vx = new FList(), vy = new FList(), vz = new FList();
        final int[] co = {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0, 0, 0, 1, 1, 0, 1, 0, 1, 1, 1, 1, 1};
        final int[] edges = {0, 1, 2, 3, 4, 5, 6, 7, 0, 2, 1, 3, 4, 6, 5, 7, 0, 4, 1, 5, 2, 6, 3, 7};
        float[] cv = new float[8];
        for (int i = 0; i < cx; i++) {
            for (int j = 0; j < cy; j++) {
                for (int k = 0; k < cz; k++) {
                    int neg = 0;
                    for (int c = 0; c < 8; c++) {
                        int qx = co[c * 3], qy = co[c * 3 + 1], qz = co[c * 3 + 2];
                        cv[c] = field[((i + qx) * ny + (j + qy)) * nz + (k + qz)];
                        if (cv[c] < 0.0F) neg++;
                    }
                    if (neg == 0 || neg == 8) continue;
                    float sx = 0.0F, sy = 0.0F, sz = 0.0F;
                    int cnt = 0;
                    for (int e = 0; e < 12; e++) {
                        int a = edges[e * 2], b = edges[e * 2 + 1];
                        float fa = cv[a], fb = cv[b];
                        if ((fa < 0.0F) == (fb < 0.0F)) continue;
                        float t = fa / (fa - fb);
                        int ax = co[a * 3], ay = co[a * 3 + 1], az = co[a * 3 + 2];
                        int bx = co[b * 3], by = co[b * 3 + 1], bz = co[b * 3 + 2];
                        sx += ax + (bx - ax) * t;
                        sy += ay + (by - ay) * t;
                        sz += az + (bz - az) * t;
                        cnt++;
                    }
                    float inv = 1.0F / cnt;
                    cellVert[(i * cy + j) * cz + k] = vx.n;
                    vx.add(minX + (i + sx * inv) * h);
                    vy.add(minY + (j + sy * inv) * h);
                    vz.add(minZ + (k + sz * inv) * h);
                }
            }
        }
        Mesh m = new Mesh();
        m.vcount = vx.n;
        int V = m.vcount;
        m.px = Arrays.copyOf(vx.a, V);
        m.py = Arrays.copyOf(vy.a, V);
        m.pz = Arrays.copyOf(vz.a, V);
        m.nx = new float[V];
        m.ny = new float[V];
        m.nz = new float[V];
        float eps = 0.2F;
        for (int v = 0; v < V; v++) {
            float x = m.px[v], y = m.py[v], z = m.pz[v];
            float gx = s.eval(x + eps, y, z) - s.eval(x - eps, y, z);
            float gy = s.eval(x, y + eps, z) - s.eval(x, y - eps, z);
            float gz = s.eval(x, y, z + eps) - s.eval(x, y, z - eps);
            float l = len3(gx, gy, gz);
            if (l < 1.0E-5F) l = 1.0F;
            m.nx[v] = gx / l;
            m.ny[v] = gy / l;
            m.nz[v] = gz / l;
        }
        IList quads = new IList();
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                int base = (i * ny + j) * nz;
                for (int k = 0; k < nz; k++) {
                    float f0 = field[base + k];
                    if (i < nx - 1 && j >= 1 && j <= ny - 2 && k >= 1 && k <= nz - 2) {
                        float f1 = field[((i + 1) * ny + j) * nz + k];
                        if ((f0 < 0.0F) != (f1 < 0.0F)) {
                            addQuad(m, quads,
                                    cellVert[(i * cy + (j - 1)) * cz + (k - 1)],
                                    cellVert[(i * cy + j) * cz + (k - 1)],
                                    cellVert[(i * cy + j) * cz + k],
                                    cellVert[(i * cy + (j - 1)) * cz + k]);
                        }
                    }
                    if (j < ny - 1 && i >= 1 && i <= nx - 2 && k >= 1 && k <= nz - 2) {
                        float f1 = field[(i * ny + (j + 1)) * nz + k];
                        if ((f0 < 0.0F) != (f1 < 0.0F)) {
                            addQuad(m, quads,
                                    cellVert[((i - 1) * cy + j) * cz + (k - 1)],
                                    cellVert[(i * cy + j) * cz + (k - 1)],
                                    cellVert[(i * cy + j) * cz + k],
                                    cellVert[((i - 1) * cy + j) * cz + k]);
                        }
                    }
                    if (k < nz - 1 && i >= 1 && i <= nx - 2 && j >= 1 && j <= ny - 2) {
                        float f1 = field[base + k + 1];
                        if ((f0 < 0.0F) != (f1 < 0.0F)) {
                            addQuad(m, quads,
                                    cellVert[((i - 1) * cy + (j - 1)) * cz + k],
                                    cellVert[(i * cy + (j - 1)) * cz + k],
                                    cellVert[(i * cy + j) * cz + k],
                                    cellVert[((i - 1) * cy + j) * cz + k]);
                        }
                    }
                }
            }
        }
        m.quads = Arrays.copyOf(quads.a, quads.n);
        m.qcount = quads.n / 4;

        // meta needed for deformation + colours
        m.hasBreast = s.hasBreast;
        m.hasBelly = s.hasBelly;
        m.hasButt = s.hasButt;
        m.hasPen = s.hasPen;
        m.hasBalls = s.hasBalls;
        m.bs = s.bs;
        m.bX = s.bX;
        m.bY = s.bY;
        m.bZ = s.bZ;
        m.beX = s.beX;
        m.beY = s.beY;
        m.beZ = s.beZ;
        m.beRx = s.beRx;
        m.beRy = s.beRy;
        m.beRz = s.beRz;
        m.buX = s.buX;
        m.buY = s.buY;
        m.buZ = s.buZ;
        m.penX = s.penX;
        m.penY = s.penY;
        m.penZ = s.penZ;
        m.penLen = s.penLen;
        m.armPX = s.armPX;
        m.armPY = s.armPY;
        m.legPX = s.legPX;
        m.legPY = s.legPY;

        computeWeights(s, m);
        computeColors(s, m);
        return m;
    }

    private static void addQuad(Mesh m, IList out, int a, int b, int c, int d) {
        if (a < 0 || b < 0 || c < 0 || d < 0) return;
        float ax = m.px[b] - m.px[a], ay = m.py[b] - m.py[a], az = m.pz[b] - m.pz[a];
        float bx = m.px[c] - m.px[a], by = m.py[c] - m.py[a], bz = m.pz[c] - m.pz[a];
        float fx = ay * bz - az * by, fy = az * bx - ax * bz, fz = ax * by - ay * bx;
        float nxs = m.nx[a] + m.nx[b] + m.nx[c] + m.nx[d];
        float nys = m.ny[a] + m.ny[b] + m.ny[c] + m.ny[d];
        float nzs = m.nz[a] + m.nz[b] + m.nz[c] + m.nz[d];
        if (fx * nxs + fy * nys + fz * nzs >= 0.0F) {
            out.add(a);
            out.add(b);
            out.add(c);
            out.add(d);
        } else {
            out.add(d);
            out.add(c);
            out.add(b);
            out.add(a);
        }
    }

    // ------------------------------------------------------------------ weights

    private static void computeWeights(Shape s, Mesh m) {
        int V = m.vcount;
        m.wB = new float[V];
        m.wBe = new float[V];
        m.wBu = new float[V];
        m.wBa = new float[V];
        m.wPen = new float[V];
        m.wArm = new float[V];
        m.wLeg = new float[V];
        for (int v = 0; v < V; v++) {
            float x = m.px[v], y = m.py[v], z = m.pz[v];
            float sx = x < 0.0F ? -1.0F : 1.0F;
            if (s.hasBreast && s.bs > 0.0F) {
                float d = len3(x - s.bX * sx, y - s.bY, z - s.bZ);
                float R = Math.max(1.4F, s.bs * 1.55F);
                m.wB[v] = clamp(1.55F - d / R, 0.0F, 1.0F) * smooth(-0.25F, -1.2F, z);
            }
            if (s.hasBelly) {
                float d = len3((x - s.beX) / s.beRx, (y - s.beY) / s.beRy, (z - s.beZ) / s.beRz);
                m.wBe[v] = clamp(1.75F - d, 0.0F, 1.0F) * smooth(1.2F, -0.6F, z);
            }
            {
                float d = len3(x - s.buX * sx, y - s.buY, z - s.buZ);
                float R = Math.max(1.35F, s.buR);
                m.wBu[v] = clamp(1.5F - d / R, 0.0F, 1.0F) * smooth(0.25F, 1.35F, z);
            }
            if (s.hasPen) {
                float t = (y - s.penY) / s.penLen;
                if (t > 0.0F && t < 1.35F && Math.abs(x - s.penX) < 3.2F && Math.abs(z - s.penZ) < 3.2F) {
                    float dr = s.restDist(x, y, z);
                    float proud = clamp((dr + 0.05F) / 0.35F, 0.0F, 1.0F);
                    if (s.hasBalls) {
                        float db = 1.0E9F;
                        for (int i = s.ballsStart; i < s.ballsEnd; i++) {
                            db = Math.min(db, Shape.primD(s.prims.get(i), x, y, z));
                        }
                        m.wBa[v] = clamp(1.0F - Math.abs(db) / 0.45F, 0.0F, 1.0F) * proud;
                    }
                    float ds = 1.0E9F;
                    for (int i = s.penStart; i < s.ballsStart; i++) {
                        ds = Math.min(ds, Shape.primD(s.prims.get(i), x, y, z));
                    }
                    m.wPen[v] = clamp(1.0F - Math.abs(ds) / 0.45F, 0.0F, 1.0F) * proud * clamp(t / 0.2F, 0.0F, 1.0F);
                }
            }
            int gLeg = sx < 0.0F ? Shape.G_LEG_L : Shape.G_LEG_R;
            float dL = s.groupDist(x, y, z, gLeg);
            float dLo = s.distExcept(x, y, z, gLeg);
            float lw = clamp(0.5F + (dLo - dL) / 0.5F, 0.0F, 1.0F);
            lw = lw * lw * (3.0F - 2.0F * lw);
            int gArm = sx < 0.0F ? Shape.G_ARM_L : Shape.G_ARM_R;
            float dA = s.groupDist(x, y, z, gArm);
            float dAo = s.distExcept(x, y, z, gArm);
            float aw = clamp(0.5F + (dAo - dA) / 0.6F, 0.0F, 1.0F);
            aw = aw * aw * (3.0F - 2.0F * aw);
            if (lw + aw > 1.0F) {
                float sc = 1.0F / (lw + aw);
                lw *= sc;
                aw *= sc;
            }
            // Winner-take-all: a vertex between hand and thigh must follow ONE limb, not both.
            if (lw > 0.02F && aw > 0.02F) {
                if (lw > aw) aw *= 0.12F;
                else lw *= 0.12F;
            }
            m.wLeg[v] = lw;
            m.wArm[v] = aw;
        }
    }

    // ------------------------------------------------------------------ colours

    private static final float LX = -0.34F, LY = -0.55F, LZ = -0.76F;
    private static float lxN = 0.0F, lyN = 0.0F, lzN = 0.0F;

    private static void computeColors(Shape s, Mesh m) {
        if (lxN == 0.0F) {
            float l = len3(LX, LY, LZ);
            lxN = LX / l;
            lyN = LY / l;
            lzN = LZ / l;
        }
        int V = m.vcount;
        m.cr = new float[V];
        m.cg = new float[V];
        m.cb = new float[V];
        float tr = s.tintR, tg = s.tintG, tb = s.tintB;
        for (int v = 0; v < V; v++) {
            float x = m.px[v], y = m.py[v], z = m.pz[v];
            float n0 = m.nx[v], n1 = m.ny[v], n2 = m.nz[v];
            float r = tr, g = tg, b = tb;
            if (s.hasBreast && s.bs > 0.0F) {
                for (int side = -1; side <= 1; side += 2) {
                    float bx = s.bX * side, by = s.bY, bz = s.bZ - s.bRz;
                    float d = len3(x - bx, y - by, z - bz);
                    float are = 0.62F * Math.max(0.55F, s.bs * 0.9F);
                    float ar = clamp01(1.0F - (d - are * 0.75F) / (are * 0.45F));
                    if (ar > 0.0F) {
                        r += (tr * 0.94F - r) * ar;
                        g += (tg * 0.60F - g) * ar;
                        b += (tb * 0.62F - b) * ar;
                    }
                    float nip = clamp01(1.0F - (d - 0.30F) / 0.35F);
                    if (nip > 0.0F) {
                        r += (tr * 0.80F - r) * nip;
                        g += (tg * 0.45F - g) * nip;
                        b += (tb * 0.48F - b) * nip;
                    }
                }
            }
            if (s.hasBelly) {
                float navY = s.beY + 0.38F * s.beRy;
                float fxx = 0.0F;
                if (Math.abs(x) <= s.beRx) {
                    float q = 1.0F - ((navY - s.beY) / s.beRy) * ((navY - s.beY) / s.beRy)
                            - (x / s.beRx) * (x / s.beRx);
                    fxx = q > 0.0F ? (float) Math.sqrt(q) : 0.0F;
                }
                float navZ = s.beZ - s.beRz * fxx;
                float d = len3(x, y - navY, z - navZ);
                float nv = clamp01(1.0F - (d - 0.35F) / 0.45F);
                if (nv > 0.0F) {
                    r *= 1.0F - 0.22F * nv;
                    g *= 1.0F - 0.34F * nv;
                    b *= 1.0F - 0.34F * nv;
                }
            }
            // ---- head: hair + Elise-style face (eyes, brows, nose shadow, mouth by expression, blush) ----
            if (y < 1.0F) {
                float dxh = x / 3.7F, dyh = (y + 4.10F) / 4.20F, dzh = (z - 0.05F) / 3.7F;
                float dl = len3(dxh, dyh, dzh);
                if (dl < 1.0E-4F) dl = 1.0F;
                dxh /= dl;
                dyh /= dl;
                dzh /= dl;
                float hairM = smooth(-0.10F, -0.38F, dyh);
                hairM = Math.max(hairM, smooth(0.25F, 0.60F, dzh));
                hairM = Math.max(hairM, smooth(-0.45F, -0.80F, dyh) * smooth(0.15F, -0.45F, dzh));
                hairM = Math.max(hairM, smooth(0.78F, 0.95F, Math.abs(dxh)) * (1.0F - smooth(0.15F, 0.45F, dyh)) * smooth(-0.35F, 0.25F, dzh));
                hairM = clamp01(hairM);
                if (hairM > 0.01F) {
                    r += (s.hairR - r) * hairM;
                    g += (s.hairG - g) * hairM;
                    b += (s.hairB - b) * hairM;
                }
                float faceM = clamp01(1.0F - hairM) * smooth(0.45F, -0.15F, dzh);
                if (faceM > 0.01F) {
                    float blushAmt = s.expr == 2 ? 1.0F : s.expr == 1 ? 0.65F : 0.45F;
                    float qx1 = (Math.abs(x) - 2.15F) / 0.95F, qy1 = (y + 3.15F) / 0.68F;
                    float bl = clamp01(1.0F - (float) Math.sqrt(qx1 * qx1 + qy1 * qy1)) * blushAmt * faceM;
                    if (bl > 0.0F) {
                        r += (1.0F - r) * bl * 0.55F;
                        g += (tg * 0.62F - g) * bl * 0.5F;
                        b += (tb * 0.66F - b) * bl * 0.5F;
                    }
                    float qx2 = (Math.abs(x) - 1.45F) / 0.80F, qy2 = (y + 4.35F) / 0.58F;
                    float eye = clamp01(1.0F - (float) Math.sqrt(qx2 * qx2 + qy2 * qy2)) * (s.expr == 1 ? 0.60F : 1.0F) * faceM;
                    if (eye > 0.0F) {
                        r += (0.10F - r) * eye * 0.95F;
                        g += (0.07F - g) * eye * 0.95F;
                        b += (0.07F - b) * eye * 0.95F;
                    }
                    float qx3 = (Math.abs(x) - 1.45F) / 0.95F, qy3 = (y + 5.35F) / 0.26F;
                    float brow = clamp01(1.0F - (float) Math.sqrt(qx3 * qx3 + qy3 * qy3)) * 0.85F * faceM;
                    if (brow > 0.0F) {
                        r += (s.hairR * 0.65F - r) * brow;
                        g += (s.hairG * 0.65F - g) * brow;
                        b += (s.hairB * 0.65F - b) * brow;
                    }
                    float mr = 0.62F, myv = 0.22F, mMix = 0.85F;
                    float mR = 0.45F, mG = 0.18F, mB = 0.22F;
                    if (s.expr == 1) { mr = 0.46F; myv = 0.55F; mMix = 0.95F; mR = 0.30F; mG = 0.10F; mB = 0.14F; }
                    if (s.expr == 2) { mr = 0.34F; myv = 0.34F; mMix = 0.9F; }
                    float qx4 = x / mr, qy4 = (y + 2.15F) / myv;
                    float mo = clamp01(1.0F - (float) Math.sqrt(qx4 * qx4 + qy4 * qy4)) * mMix * faceM;
                    if (mo > 0.0F) {
                        r += (mR - r) * mo;
                        g += (mG - g) * mo;
                        b += (mB - b) * mo;
                    }
                    float qx5 = x / 0.34F, qy5 = (y + 3.35F) / 0.40F;
                    float nsh = clamp01(1.0F - (float) Math.sqrt(qx5 * qx5 + qy5 * qy5)) * 0.25F * faceM;
                    if (nsh > 0.0F) {
                        r *= 1.0F - nsh * 0.4F;
                        g *= 1.0F - nsh * 0.45F;
                        b *= 1.0F - nsh * 0.45F;
                    }
                }
            }
            if (s.hasPen) {
                // Only near the actual shaft tip (distance to the clamped axis point), so
                // feet/lower legs can never pick up the pink glans tint.
                float t = (y - s.penY) / s.penLen;
                if (t > 0.72F && t < 1.30F) {
                    float tt = clamp(t, 0.0F, 1.0F);
                    float dAx = len3(x - s.penX, y - (s.penY + tt * s.penLen), z - s.penZ) / s.penRad;
                    if (dAx < 1.55F) {
                        float gl = smooth(0.82F, 0.97F, t) * clamp01(1.55F - dAx);
                        if (gl > 0.0F) {
                            r += (tr - r) * gl;
                            g += (tg * 0.55F - g) * gl;
                            b += (tb * 0.58F - b) * gl;
                        }
                    }
                }
            }
            if (s.clothed) {
                float ax = Math.abs(x);
                float sleeve = smooth(3.5F, 4.1F, ax);
                float hem = 11.7F + sleeve * 0.5F;
                float wHood = (1.0F - smooth(hem - 0.3F, hem + 0.3F, y)) * smooth(0.6F, 1.15F, y);
                float wPants = smooth(12.35F, 12.9F, y) * (1.0F - smooth(21.85F, 22.45F, y));
                float wSkin = Math.max(
                        (1.0F - smooth(0.55F, 1.1F, y)) * (1.0F - smooth(1.6F, 2.2F, ax)),
                        sleeve * smooth(12.0F, 12.6F, y));
                wSkin = Math.max(wSkin, smooth(21.85F, 22.45F, y));
                float ns = 1.0F - clamp01(wSkin);
                float cr2 = r, cg2 = g, cb2 = b;
                float w1 = clamp01(wHood * ns);
                cr2 += (0.58F - cr2) * w1;
                cg2 += (0.34F - cg2) * w1;
                cb2 += (0.88F - cb2) * w1;
                float w2 = clamp01(wPants * ns);
                cr2 += (0.20F - cr2) * w2;
                cg2 += (0.19F - cg2) * w2;
                cb2 += (0.28F - cb2) * w2;
                float w3 = clamp01(Math.max(0.0F, 1.0F - wHood - wPants) * ns * 0.9F);
                cr2 += (0.95F - cr2) * w3;
                cg2 += (0.45F - cg2) * w3;
                cb2 += (0.75F - cb2) * w3;
                r = cr2;
                g = cg2;
                b = cb2;
            }
            float lam = clamp(n0 * lxN + n1 * lyN + n2 * lzN, -1.0F, 1.0F) * 0.5F + 0.5F;
            float shade = 0.78F + 0.24F * lam;
            float aoT = s.eval(x + n0 * 0.9F, y + n1 * 0.9F, z + n2 * 0.9F);
            float ao = aoT < 0.0F ? clamp(1.0F + aoT * 0.22F, 0.58F, 1.0F) : 1.0F;
            shade *= ao;
            m.cr[v] = clamp01(r * shade);
            m.cg[v] = clamp01(g * shade);
            m.cb[v] = clamp01(b * shade);
        }
    }

    // ------------------------------------------------------------------ cache

    private static final Map<String, Mesh> CACHE = new LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Mesh> eldest) {
            return size() > MAX_CACHE;
        }
    };

    public static Mesh get(int bust, int hips, boolean lactating, float bs2, boolean clothed,
                           boolean hasPenis, int penLen, int penGirth, int balls,
                           float tr, float tg, float tb, float hr, float hg, float hb, int expr) {
        int qi = Math.round(bs2 * 20.0F);
        int cr = Math.round(tr * 255.0F), cg = Math.round(tg * 255.0F), cb = Math.round(tb * 255.0F);
        int hqR = Math.round(hr * 255.0F), hqG = Math.round(hg * 255.0F), hqB = Math.round(hb * 255.0F);
        String key = bust + "|" + hips + "|" + (lactating ? 1 : 0) + "|" + qi + "|" + (clothed ? 1 : 0)
                + "|" + (hasPenis ? 1 : 0) + "|" + penLen + "|" + penGirth + "|" + balls
                + "|" + cr + "," + cg + "," + cb + "|" + hqR + "," + hqG + "," + hqB + "|" + expr;
        Mesh m = CACHE.get(key);
        if (m != null) return m;
        Shape s = buildShape(bust, hips, lactating, bs2, clothed, hasPenis, penLen, penGirth, balls, tr, tg, tb, hr, hg, hb, expr);
        m = surfaceNets(s);
        CACHE.put(key, m);
        return m;
    }

    // ------------------------------------------------------------------ deformation

    /** Per-frame deformation inputs: soft body offsets (model pixels) and limb rotations. */
    public static final class Pose {
        public final float[] soft = new float[24];
        public float penAng, penBend;
        public float armL, armR, legL, legR;
        public float armLz, armRz, legLz, legRz;
        public float headYaw, headPitch;
    }

    /** Deforms every vertex of the mesh into the current frame buffers {@code fx/fy/fz}. */
    public static void deformAll(Mesh m, Pose p) {
        int V = m.vcount;
        if (m.fx == null || m.fx.length < V) {
            m.fx = new float[V];
            m.fy = new float[V];
            m.fz = new float[V];
        }
        for (int v = 0; v < V; v++) {
            float rx = m.px[v], ry = m.py[v], rz = m.pz[v];
            float ax = 0.0F, ay = 0.0F, az = 0.0F;

            // ---- breasts: whole soft mass moves, and when pushed against the body it compresses
            //      and spreads sideways instead of translating the whole chest ----
            float w = m.wB[v];
            if (w > 1.0E-4F && m.hasBreast) {
                boolean left = rx < 0.0F;
                float cx = left ? -m.bX : m.bX;
                float nx0 = rx - cx, ny0 = ry - m.bY, nz0 = rz - m.bZ;
                float nl = len3(nx0, ny0, nz0);
                if (nl < 1.0E-5F) nl = 1.0F;
                nx0 /= nl;
                ny0 /= nl;
                nz0 /= nl;
                int bi = left ? 0 : 3;
                float ox = p.soft[bi], oy = p.soft[bi + 1], oz = p.soft[bi + 2];
                float on = ox * nx0 + oy * ny0 + oz * nz0;
                float ddx = ox, ddy = oy, ddz = oz;
                if (on < 0.0F) {
                    float comp = -on * 0.5F;
                    float ptx = (rx - cx) - nx0 * on, pty = (ry - m.bY) - ny0 * on, ptz = (rz - m.bZ) - nz0 * on;
                    float pl = len3(ptx, pty, ptz);
                    if (pl < 1.0E-4F) pl = 1.0F;
                    ddx += ptx / pl * comp;
                    ddy += pty / pl * comp;
                    ddz += ptz / pl * comp;
                }
                ax += ddx * w;
                ay += ddy * w;
                az += ddz * w;
            }

            // ---- belly (+ liquid sloshing inside) ----
            w = m.wBe[v];
            if (w > 1.0E-4F && m.hasBelly) {
                float nx0 = (rx - m.beX) / (m.beRx * m.beRx);
                float ny0 = (ry - m.beY) / (m.beRy * m.beRy);
                float nz0 = (rz - m.beZ) / (m.beRz * m.beRz);
                float nl = len3(nx0, ny0, nz0);
                if (nl < 1.0E-5F) nl = 1.0F;
                nx0 /= nl;
                ny0 /= nl;
                nz0 /= nl;
                float ox = p.soft[6], oy = p.soft[7], oz = p.soft[8];
                float lx = p.soft[15], ly = p.soft[16], lz = p.soft[17];
                float ddx = ox, ddy = oy, ddz = oz;
                float on = ox * nx0 + oy * ny0 + oz * nz0;
                if (on < 0.0F) {
                    float comp = -on * 0.45F;
                    float ptx = (rx - m.beX) - nx0 * on, pty = (ry - m.beY) - ny0 * on, ptz = (rz - m.beZ) - nz0 * on;
                    float pl = len3(ptx, pty, ptz);
                    if (pl < 1.0E-4F) pl = 1.0F;
                    ddx += ptx / pl * comp;
                    ddy += pty / pl * comp;
                    ddz += ptz / pl * comp;
                }
                float ln = lx * nx0 + ly * ny0 + lz * nz0;
                ddx += lx + nx0 * ln;
                ddy += ly + ny0 * ln;
                ddz += lz + nz0 * ln;
                ax += ddx * w;
                ay += ddy * w;
                az += ddz * w;
            }

            // ---- butt cheeks ----
            w = m.wBu[v];
            if (w > 1.0E-4F && m.hasButt) {
                boolean left = rx < 0.0F;
                float cx = left ? -m.buX : m.buX;
                float nx0 = rx - cx, ny0 = ry - m.buY, nz0 = rz - m.buZ;
                float nl = len3(nx0, ny0, nz0);
                if (nl < 1.0E-5F) nl = 1.0F;
                nx0 /= nl;
                ny0 /= nl;
                nz0 /= nl;
                int bi = left ? 9 : 12;
                float ox = p.soft[bi], oy = p.soft[bi + 1], oz = p.soft[bi + 2];
                float on = ox * nx0 + oy * ny0 + oz * nz0;
                float ddx = ox, ddy = oy, ddz = oz;
                if (on < 0.0F) {
                    float comp = -on * 0.5F;
                    float ptx = (rx - cx) - nx0 * on, pty = (ry - m.buY) - ny0 * on, ptz = (rz - m.buZ) - nz0 * on;
                    float pl = len3(ptx, pty, ptz);
                    if (pl < 1.0E-4F) pl = 1.0F;
                    ddx += ptx / pl * comp;
                    ddy += pty / pl * comp;
                    ddz += ptz / pl * comp;
                }
                ax += ddx * w;
                ay += ddy * w;
                az += ddz * w;
            }

            // ---- balls ----
            w = m.wBa[v];
            if (w > 1.0E-4F && m.hasBalls) {
                ax += p.soft[18] * w;
                ay += p.soft[19] * w;
                az += p.soft[20] * w;
            }

            // ---- penis: erection angle + bend, only the shaft moves ----
            w = m.wPen[v];
            if (w > 1.0E-4F && m.hasPen && (p.penAng != 0.0F || p.penBend != 0.0F)) {
                float t = clamp((ry - m.penY) / m.penLen, 0.0F, 1.2F);
                float ww = w * clamp(t / 0.25F, 0.0F, 1.0F);
                float a = p.penAng * ww + p.penBend * t * ww;
                float yy = ry - m.penY, zz = rz - m.penZ;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                ay += (m.penY + yy * ca - zz * sa) - ry;
                az += (yy * sa + zz * ca) - rz;
            }

            // ---- limbs: rigid rotation around the joint, blended by the limb weight ----
            float wa = m.wArm[v];
            if (wa > 1.0E-4F) {
                boolean left = rx < 0.0F;
                float ang = left ? p.armR : p.armL;
                float roll = left ? p.armRz : p.armLz;
                float ny2 = ry, nz2 = rz, nx2 = rx;
                if (ang != 0.0F) {
                    float yy = ry - m.armPY, zz = rz;
                    float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
                    ny2 = m.armPY + yy * ca - zz * sa;
                    nz2 = yy * sa + zz * ca;
                }
                if (roll != 0.0F) {
                    float x0 = left ? -m.armPX : m.armPX;
                    float dxr = rx - x0, dyr = ny2 - m.armPY;
                    float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
                    nx2 = x0 + dxr * cr - dyr * sr;
                    ny2 = m.armPY + dxr * sr + dyr * cr;
                }
                ax += (nx2 - rx) * wa;
                ay += (ny2 - ry) * wa;
                az += (nz2 - rz) * wa;
            }
            float wl = m.wLeg[v];
            if (wl > 1.0E-4F) {
                boolean left = rx < 0.0F;
                float ang = left ? p.legR : p.legL;
                float roll = left ? p.legRz : p.legLz;
                float ny2 = ry, nz2 = rz, nx2 = rx;
                if (ang != 0.0F) {
                    float yy = ry - m.legPY, zz = rz;
                    float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
                    ny2 = m.legPY + yy * ca - zz * sa;
                    nz2 = yy * sa + zz * ca;
                }
                if (roll != 0.0F) {
                    float x0 = left ? -m.legPX : m.legPX;
                    float dxr = rx - x0, dyr = ny2 - m.legPY;
                    float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
                    nx2 = x0 + dxr * cr - dyr * sr;
                    ny2 = m.legPY + dxr * sr + dyr * cr;
                }
                ax += (nx2 - rx) * wl;
                ay += (ny2 - ry) * wl;
                az += (nz2 - rz) * wl;
            }

            // ---- head: yaw + pitch around the neck pivot, weighted above the neck ----
            if (p.headYaw != 0.0F || p.headPitch != 0.0F) {
                float hw = smooth(1.4F, -0.8F, ry);
                if (hw > 1.0E-4F) {
                    float hx = rx, hy = ry, hz = rz;
                    float py = -0.6F;
                    if (p.headYaw != 0.0F) {
                        float c = (float) Math.cos(p.headYaw), sn = (float) Math.sin(p.headYaw);
                        float nx2 = hx * c + hz * sn;
                        float nz2 = -hx * sn + hz * c;
                        hx = nx2;
                        hz = nz2;
                    }
                    if (p.headPitch != 0.0F) {
                        float dy2 = hy - py;
                        float c = (float) Math.cos(p.headPitch), sn = (float) Math.sin(p.headPitch);
                        hy = py + dy2 * c - hz * sn;
                        hz = dy2 * sn + hz * c;
                    }
                    ax += (hx - rx) * hw;
                    ay += (hy - ry) * hw;
                    az += (hz - rz) * hw;
                }
            }

            m.fx[v] = rx + ax;
            m.fy[v] = ry + ay;
            m.fz[v] = rz + az;
        }
    }
}
