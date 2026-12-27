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

        // ---- parts builder: separate clean smooth parts (no SDF smooth-union) ----
    private static final class Builder {
        float[] px = new float[8192], py = new float[8192], pz = new float[8192];
        float[] wB = new float[8192], wBe = new float[8192], wBu = new float[8192];
        float[] wBa = new float[8192], wPen = new float[8192], wArm = new float[8192], wLeg = new float[8192];
        int[] quads = new int[32768];
        int n = 0, qn = 0;
        final List<float[]> partRanges = new ArrayList<>();
        int tag = 0; // 0 none, 1 breast, 2 belly, 3 butt, 4 balls, 5 penis, 6 arm, 7 leg

        private void grow() {
            int m = px.length * 2;
            px = Arrays.copyOf(px, m); py = Arrays.copyOf(py, m); pz = Arrays.copyOf(pz, m);
            wB = Arrays.copyOf(wB, m); wBe = Arrays.copyOf(wBe, m); wBu = Arrays.copyOf(wBu, m);
            wBa = Arrays.copyOf(wBa, m); wPen = Arrays.copyOf(wPen, m); wArm = Arrays.copyOf(wArm, m); wLeg = Arrays.copyOf(wLeg, m);
        }

        int vert(float x, float y, float z) {
            if (n == px.length) grow();
            px[n] = x; py[n] = y; pz[n] = z;
            wB[n] = tag == 1 ? 1.0F : 0.0F;
            wBe[n] = tag == 2 ? 1.0F : 0.0F;
            wBu[n] = tag == 3 ? 1.0F : 0.0F;
            wBa[n] = tag == 4 ? 1.0F : 0.0F;
            wPen[n] = tag == 5 ? 1.0F : 0.0F;
            wArm[n] = tag == 6 ? 1.0F : 0.0F;
            wLeg[n] = tag == 7 ? 1.0F : 0.0F;
            return n++;
        }

        void quad(int a, int b, int c, int d) {
            if (qn + 4 > quads.length) quads = Arrays.copyOf(quads, quads.length * 2);
            quads[qn++] = a; quads[qn++] = b; quads[qn++] = c; quads[qn++] = d;
        }

        void part(float cx, float cy, float cz, Runnable r) {
            int s = n;
            r.run();
            partRanges.add(new float[]{s, n, cx, cy, cz});
        }

        void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz, int nLat, int nLon) {
            int[][] rings = new int[nLat + 1][nLon];
            for (int i = 0; i <= nLat; i++) {
                double phi = -Math.PI / 2 + Math.PI * i / nLat;
                float y = (float) (cy + ry * Math.sin(phi));
                float sc = Math.max(0.02F, (float) Math.cos(phi));
                for (int j = 0; j < nLon; j++) {
                    double th = 2 * Math.PI * j / nLon;
                    rings[i][j] = vert(cx + rx * sc * (float) Math.cos(th), y, cz + rz * sc * (float) Math.sin(th));
                }
            }
            for (int i = 0; i < nLat; i++) {
                for (int j = 0; j < nLon; j++) {
                    int j1 = (j + 1) % nLon;
                    quad(rings[i][j], rings[i + 1][j], rings[i + 1][j1], rings[i][j1]);
                }
            }
        }

        void capsule(float ax, float ay, float az, float bx, float by, float bz,
                     float ra, float rb, int nRing, int nSeg) {
            float ux = bx - ax, uy = by - ay, uz = bz - az;
            float len = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (len < 1.0E-5F) len = 1.0F;
            ux /= len; uy /= len; uz /= len;
            float px = Math.abs(uy) < 0.9F ? 0.0F : 1.0F;
            float py = Math.abs(uy) < 0.9F ? 1.0F : 0.0F;
            float vx1 = uy * 0.0F - uz * py, vy1 = uz * px - ux * 0.0F, vz1 = ux * py - uy * px;
            float l = (float) Math.sqrt(vx1 * vx1 + vy1 * vy1 + vz1 * vz1);
            vx1 /= l; vy1 /= l; vz1 /= l;
            float wx = uy * vz1 - uz * vy1, wy = uz * vx1 - ux * vz1, wz = ux * vy1 - uy * vx1;
            int[][] rings = new int[nRing + 1][nSeg];
            for (int i = 0; i <= nRing; i++) {
                float t = (float) i / nRing, r = ra + (rb - ra) * t;
                float cx = ax + (bx - ax) * t, cy = ay + (by - ay) * t, cz = az + (bz - az) * t;
                for (int j = 0; j < nSeg; j++) {
                    double th = 2 * Math.PI * j / nSeg;
                    float c = (float) Math.cos(th) * r, s = (float) Math.sin(th) * r;
                    rings[i][j] = vert(cx + vx1 * c + wx * s, cy + vy1 * c + wy * s, cz + vz1 * c + wz * s);
                }
            }
            int capA = vert(ax - ux * ra * 0.9F, ay - uy * ra * 0.9F, az - uz * ra * 0.9F);
            int capB = vert(bx + ux * rb * 0.9F, by + uy * rb * 0.9F, bz + uz * rb * 0.9F);
            for (int i = 0; i < nRing; i++) {
                for (int j = 0; j < nSeg; j++) {
                    int j1 = (j + 1) % nSeg;
                    quad(rings[i][j], rings[i][j1], rings[i + 1][j1], rings[i + 1][j]);
                }
            }
            for (int j = 0; j < nSeg; j++) {
                int j1 = (j + 1) % nSeg;
                quad(capA, rings[0][j], rings[0][j1], rings[0][j1]);
                quad(capB, rings[nRing][j1], rings[nRing][j], rings[nRing][j]);
            }
        }

        void lathe(float[][] keys, int nSeg) {
            int[][] rings = new int[keys.length][nSeg];
            for (int i = 0; i < keys.length; i++) {
                float y = keys[i][0], rx = keys[i][1], rz = keys[i][2], zc = keys[i][3];
                for (int j = 0; j < nSeg; j++) {
                    double th = 2 * Math.PI * j / nSeg;
                    rings[i][j] = vert(rx * (float) Math.cos(th), y, zc + rz * (float) Math.sin(th));
                }
            }
            int topC = vert(0.0F, keys[0][0] - 0.45F, keys[0][3]);
            int botC = vert(0.0F, keys[keys.length - 1][0] + 0.45F, keys[keys.length - 1][3]);
            for (int j = 0; j < nSeg; j++) {
                int j1 = (j + 1) % nSeg;
                quad(topC, rings[0][j], rings[0][j1], rings[0][j1]);
                quad(botC, rings[rings.length - 1][j1], rings[rings.length - 1][j], rings[rings.length - 1][j]);
            }
            for (int i = 0; i < rings.length - 1; i++) {
                for (int j = 0; j < nSeg; j++) {
                    int j1 = (j + 1) % nSeg;
                    quad(rings[i][j], rings[i + 1][j], rings[i + 1][j1], rings[i][j1]);
                }
            }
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

        // ------------------------------------------------------------------ parts build

    private static Mesh buildParts(int bust, int hips, boolean lactating, float bs2, boolean clothed,
                                   boolean hasPenis, int penisLength, int penisGirth, int balls,
                                   float tr, float tg, float tb, float hr, float hg, float hb, int expr) {
        float bs = 0.75F + bust * 0.42F + (lactating ? 0.10F : 0.0F);
        float hs = 0.80F + 0.10F * hips;
        float bf2 = bust == 0 ? 0.45F : 0.62F + 0.19F * bust;
        float armDx = 0.55F + 0.55F * Math.max(0.0F, bs - 1.1F);
        float legX = 2.35F + 0.06F * hips;

        float brx = Math.min(1.18F * bs, 2.35F), bry = Math.min(1.25F * bs, 2.45F), brz = Math.min(1.38F * bs, 2.65F);
        float bcx = 0.85F + 0.62F * bs;
        float bcy = 4.30F + 0.06F * bs;
        float bcz = ((-1.50F - 1.39F * bf2) * hs - 0.55F * hs) + brz;

        boolean hasBelly = bs2 > 0.01F;
        float beY = 9.80F + 0.10F * bs2, beZ = -(0.30F + 0.22F * bs2);
        float beRx = Math.min(1.05F * bs2, 2.35F), beRy = Math.min(1.45F * bs2, 2.65F), beRz = Math.min(1.55F * bs2, 3.9F);

        float bf = 0.95F + 0.10F * hips;
        float apx = 1.95F * bf, apy = 10.60F, apz = 1.75F;
        float arx = 1.45F * bf, ary = 1.40F * bf, arz = 1.90F * bf;

        boolean male = hasPenis && !clothed && (penisLength > 0 || penisGirth > 0 || balls > 0);
        float penRad = 0.0F, penLen = 0.0F;
        boolean hasBalls = false;
        float ballsX = 0.0F, ballsY = 0.0F, ballsR = 0.0F;
        if (male) {
            float g = 0.55F + penisGirth * 0.30F;
            penRad = 0.72F * g;
            penLen = 1.8F + penisLength * 0.95F;
            if (balls > 0) {
                float bsc = 0.45F + balls * 0.26F;
                ballsX = 0.34F + 0.55F * bsc;
                ballsY = 12.25F + 0.12F * bsc;
                ballsR = 0.82F * bsc;
                hasBalls = true;
            }
        }

        Builder b = new Builder();

        // torso lathe (Elise profile sections)
        float[][] baseProf = {
                {0.13F, 2.93F, 1.63F, 0.19F}, {0.74F, 2.95F, 1.75F, 0.13F}, {1.41F, 2.95F, 1.81F, 0.06F},
                {2.02F, 2.82F, 1.92F, -0.04F}, {2.63F, 2.92F, 2.07F, -0.23F}, {3.24F, 2.98F, 2.19F, -0.53F},
                {3.84F, 3.02F, 2.23F, -0.67F}, {4.45F, 3.00F, 2.18F, -0.70F}, {5.06F, 2.76F, 2.09F, -0.61F},
                {5.67F, 2.48F, 1.60F, 0.0F}, {6.28F, 2.60F, 1.60F, 0.11F}, {6.88F, 3.05F, 1.83F, 0.34F},
                {7.49F, 3.42F, 2.05F, 0.55F}, {8.10F, 3.84F, 2.25F, 0.75F}, {8.64F, 4.03F, 2.35F, 0.85F},
                {9.32F, 4.27F, 2.48F, 0.99F}, {9.92F, 4.29F, 2.48F, 0.99F}, {10.53F, 4.23F, 2.38F, 1.01F},
                {11.07F, 4.07F, 2.01F, 1.19F}, {11.74F, 3.51F, 1.36F, 1.23F}
        };
        float[][] torsoKeys = new float[baseProf.length][4];
        for (int i = 0; i < baseProf.length; i++) {
            float y = baseProf[i][0], rx = baseProf[i][1], rz = baseProf[i][2], zc = baseProf[i][3];
            float front = zc - rz, back = zc + rz, rx2 = rx * hs;
            if (y <= 5.1F) {
                rx2 *= 0.90F + 0.10F * bf2;
                front = -1.5F * hs + (front + 1.5F) * bf2 * hs;
                back *= hs;
            } else {
                front *= hs;
                back *= hs;
            }
            torsoKeys[i][0] = y;
            torsoKeys[i][1] = rx2;
            torsoKeys[i][2] = (back - front) / 2.0F;
            torsoKeys[i][3] = (back + front) / 2.0F;
        }
        b.tag = 0;
        b.part(0.0F, 6.0F, 0.0F, () -> b.lathe(torsoKeys, 22));
        b.part(0.0F, 11.0F, 0.7F, () -> b.ellipsoid(0.0F, 11.0F, 0.70F, 3.85F * hs, 1.90F, 2.15F, 9, 18));
        b.part(0.0F, 0.4F, 0.05F, () -> b.capsule(0.0F, -0.6F, 0.05F, 0.0F, 1.3F, 0.05F, 1.12F, 1.25F, 4, 14));
        for (int i = 0; i < 2; i++) {
            final float sx = i == 0 ? -1.0F : 1.0F;
            b.part(2.45F * sx, 1.6F, 0.0F, () -> b.ellipsoid(2.45F * sx, 1.60F, 0.0F, 1.35F, 1.15F, 1.30F, 9, 14));
        }

        // head lathe
        float[][] headKeys = {
                {-8.45F, 0.08F, 0.08F, 0.05F}, {-8.25F, 0.95F, 0.95F, 0.05F}, {-7.95F, 1.90F, 1.85F, 0.05F},
                {-7.50F, 2.55F, 2.48F, 0.05F}, {-7.00F, 3.08F, 3.00F, 0.05F}, {-6.40F, 3.42F, 3.32F, 0.05F},
                {-5.80F, 3.62F, 3.52F, 0.05F}, {-5.20F, 3.72F, 3.66F, 0.05F}, {-4.60F, 3.72F, 3.66F, 0.03F},
                {-4.00F, 3.66F, 3.60F, 0.0F}, {-3.40F, 3.56F, 3.50F, -0.05F}, {-2.80F, 3.40F, 3.34F, -0.10F},
                {-2.20F, 3.22F, 3.18F, -0.14F}, {-1.60F, 3.05F, 3.05F, -0.20F}, {-1.05F, 2.86F, 2.92F, -0.23F},
                {-0.50F, 2.62F, 2.68F, -0.24F}, {0.10F, 2.30F, 2.40F, -0.20F}, {0.55F, 1.95F, 2.10F, -0.14F},
                {0.90F, 1.60F, 1.82F, -0.10F}
        };
        b.part(0.0F, -4.1F, 0.05F, () -> b.lathe(headKeys, 36));

        // legs
        for (int i = 0; i < 2; i++) {
            final float sx = i == 0 ? -1.0F : 1.0F;
            final float x = legX * sx;
            b.tag = 0;
            b.part(x, 11.5F, 0.0F, () -> b.ellipsoid(x, 11.5F, 0.0F, 1.78F, 2.05F, 1.85F, 9, 14));
            b.tag = 7;
            b.part(x, 16.0F, 0.0F, () -> b.capsule(x, 11.2F, 0.02F, x * 0.985F, 17.0F, 0.05F, 1.72F, 1.40F, 6, 14));
            b.part(x, 19.0F, 0.0F, () -> b.capsule(x * 0.985F, 16.0F, 0.05F, x * 0.97F, 21.9F, 0.12F, 1.34F, 0.92F, 6, 14));
            b.part(x, 22.8F, -0.72F, () -> b.ellipsoid(x * 0.97F, 22.80F, -0.72F, 1.02F, 0.98F, 2.12F, 9, 14));
        }
        // arms
        for (int i = 0; i < 2; i++) {
            final float sx = i == 0 ? -1.0F : 1.0F;
            b.tag = 6;
            b.part((3.85F + armDx) * sx, 2.6F, 0.0F, () -> b.ellipsoid((3.80F + armDx) * sx, 2.55F, 0.0F, 1.35F, 1.38F, 1.32F, 10, 14));
            b.part((4.4F + armDx) * sx, 5.0F, 0.0F, () -> b.capsule((4.05F + armDx) * sx, 2.3F, 0.0F, (4.55F + armDx) * sx, 7.8F, -0.06F, 1.30F, 1.06F, 6, 14));
            b.part((4.7F + armDx) * sx, 9.5F, -0.1F, () -> b.capsule((4.55F + armDx) * sx, 6.9F, -0.06F, (4.82F + armDx) * sx, 12.1F, -0.16F, 1.06F, 0.88F, 6, 14));
            b.part((4.92F + armDx) * sx, 12.7F, -0.28F, () -> b.ellipsoid((4.92F + armDx) * sx, 12.70F, -0.28F, 0.96F, 1.28F, 1.08F, 10, 12));
        }
        // breasts (distinct forms) + nipples
        if (bust > 0) {
            b.tag = 1;
            final float nr = 0.14F * bs + 0.05F;
            final float tipZ = bcz - brz * 0.96F;
            for (int i = 0; i < 2; i++) {
                final float cx = bcx * (i == 0 ? -1.0F : 1.0F);
                b.part(cx, bcy, bcz, () -> b.ellipsoid(cx, bcy, bcz, brx, bry, brz, 12, 18));
                b.part(cx, bcy + 0.18F * bs, tipZ, () -> b.ellipsoid(cx, bcy + 0.18F * bs, tipZ, nr, nr, nr * 0.95F, 7, 10));
            }
        }
        // belly
        if (hasBelly) {
            b.tag = 2;
            b.part(0.0F, beY, beZ, () -> b.ellipsoid(0.0F, beY, beZ, beRx, beRy, beRz, 12, 18));
        }
        // butt
        if (hips > 0) {
            b.tag = 3;
            for (int i = 0; i < 2; i++) {
                final float cx = apx * (i == 0 ? -1.0F : 1.0F);
                b.part(cx, apy, apz, () -> b.ellipsoid(cx, apy, apz, arx, ary, arz, 11, 16));
            }
        }
        // penis + balls
        if (male) {
            b.tag = 5;
            final float pr = penRad, pl = penLen;
            b.part(0.0F, 11.05F + pl / 2, -1.65F, () -> b.capsule(0.0F, 11.05F, -1.65F, 0.0F, 11.05F + pl * 0.72F, -1.65F, pr * 1.02F, pr * 0.94F, 6, 12));
            b.part(0.0F, 11.05F + pl * 0.86F, -1.65F, () -> b.capsule(0.0F, 11.05F + pl * 0.72F, -1.65F, 0.0F, 11.05F + pl, -1.65F, pr * 0.94F, pr * 0.86F, 4, 12));
            b.part(0.0F, 11.05F + pl + pr * 0.3F, -1.65F, () -> b.ellipsoid(0.0F, 11.05F + pl + pr * 0.3F, -1.65F, pr * 1.08F, pr * 1.25F, pr * 1.08F, 9, 12));
            if (hasBalls) {
                b.tag = 4;
                for (int i = 0; i < 2; i++) {
                    final float cx = ballsX * (i == 0 ? -1.0F : 1.0F);
                    b.part(cx, ballsY, -0.95F, () -> b.ellipsoid(cx, ballsY, -0.95F, ballsR * 0.95F, ballsR, ballsR, 10, 14));
                }
            }
        }
        b.tag = 0;
        if (clothed) b.part(0.0F, 1.7F, 1.35F, () -> b.ellipsoid(0.0F, 1.7F, 1.35F, 2.55F, 1.85F, 1.35F, 9, 16));

        Mesh m = new Mesh();
        int V = b.n;
        m.vcount = V;
        m.px = Arrays.copyOf(b.px, V); m.py = Arrays.copyOf(b.py, V); m.pz = Arrays.copyOf(b.pz, V);
        m.wB = Arrays.copyOf(b.wB, V); m.wBe = Arrays.copyOf(b.wBe, V); m.wBu = Arrays.copyOf(b.wBu, V);
        m.wBa = Arrays.copyOf(b.wBa, V); m.wPen = Arrays.copyOf(b.wPen, V);
        m.wArm = Arrays.copyOf(b.wArm, V); m.wLeg = Arrays.copyOf(b.wLeg, V);
        m.quads = Arrays.copyOf(b.quads, b.qn);
        m.qcount = b.qn / 4;

        m.nx = new float[V]; m.ny = new float[V]; m.nz = new float[V];
        for (int qi = 0; qi < b.qn; qi += 4) {
            int a = b.quads[qi], c1 = b.quads[qi + 2];
            float e1x = m.px[b.quads[qi + 1]] - m.px[a], e1y = m.py[b.quads[qi + 1]] - m.py[a], e1z = m.pz[b.quads[qi + 1]] - m.pz[a];
            float e2x = m.px[c1] - m.px[a], e2y = m.py[c1] - m.py[a], e2z = m.pz[c1] - m.pz[a];
            float fx = e1y * e2z - e1z * e2y, fy = e1z * e2x - e1x * e2z, fz = e1x * e2y - e1y * e2x;
            for (int k = 0; k < 4; k++) {
                int v = b.quads[qi + k];
                m.nx[v] += fx; m.ny[v] += fy; m.nz[v] += fz;
            }
        }
        for (float[] r : b.partRanges) {
            int s0 = (int) r[0], s1 = (int) r[1];
            float dot = 0.0F;
            for (int v = s0; v < s1; v++) {
                float l = len3(m.nx[v], m.ny[v], m.nz[v]);
                if (l < 1.0E-5F) l = 1.0F;
                dot += (m.nx[v] / l) * (m.px[v] - r[2]) + (m.ny[v] / l) * (m.py[v] - r[3]) + (m.nz[v] / l) * (m.pz[v] - r[4]);
            }
            if (dot < 0.0F) {
                for (int v = s0; v < s1; v++) { m.nx[v] *= -1.0F; m.ny[v] *= -1.0F; m.nz[v] *= -1.0F; }
                for (int qi = 0; qi < b.qn; qi += 4) {
                    if (b.quads[qi] >= s0 && b.quads[qi] < s1) {
                        int t = m.quads[qi + 1]; m.quads[qi + 1] = m.quads[qi + 3]; m.quads[qi + 3] = t;
                    }
                }
            }
        }
        for (int v = 0; v < V; v++) {
            float l = len3(m.nx[v], m.ny[v], m.nz[v]);
            if (l < 1.0E-5F) l = 1.0F;
            m.nx[v] /= l; m.ny[v] /= l; m.nz[v] /= l;
        }

        m.hasBreast = bust > 0;
        m.hasBelly = hasBelly;
        m.hasButt = hips > 0;
        m.hasPen = male;
        m.hasBalls = hasBalls;
        m.bs = bs;
        m.bX = bcx; m.bY = bcy; m.bZ = bcz; m.bRz = brz;
        m.beX = 0.0F; m.beY = beY; m.beZ = beZ; m.beRx = beRx; m.beRy = beRy; m.beRz = beRz;
        m.buX = apx; m.buY = apy; m.buZ = apz;
        m.penX = 0.0F; m.penY = 11.05F; m.penZ = -1.65F; m.penLen = penLen; m.penRad = penRad;
        m.armPX = 3.85F + armDx; m.armPY = 2.9F;
        m.legPX = legX; m.legPY = 12.0F;

        computeColors(m, tr, tg, tb, hr, hg, hb, expr, clothed);
        return m;
    }


public static final class Mesh {
        float[] px, py, pz, nx, ny, nz, cr, cg, cb;
        float[] wB, wBe, wBu, wBa, wPen, wArm, wLeg;
        float[] fx, fy, fz;
        int[] quads;
        int vcount, qcount;

        boolean hasBreast, hasBelly, hasButt, hasPen, hasBalls;
        float bs;
        float bX, bY, bZ, bRz;
        float beX, beY, beZ, beRx, beRy, beRz;
        float buX, buY, buZ;
        float penX, penY, penZ, penLen, penRad;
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

        // ------------------------------------------------------------------ colours

    private static final float LX = -0.34F, LY = -0.55F, LZ = -0.76F;
    private static float lxN = 0.0F, lyN = 0.0F, lzN = 0.0F;

    private static void computeColors(Mesh m, float tr, float tg, float tb,
                                      float hr, float hg, float hb, int expr, boolean clothed) {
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
        float r0 = tr, g0 = tg, b0 = tb;
        for (int v = 0; v < V; v++) {
            float x = m.px[v], y = m.py[v], z = m.pz[v];
            float n0 = m.nx[v], n1 = m.ny[v], n2 = m.nz[v];
            float r = r0, g = g0, b = b0;
            if (m.hasBreast && m.bs > 0.0F) {
                for (int side = -1; side <= 1; side += 2) {
                    float bx = m.bX * side, by = m.bY;
                    float bz = m.bZ - m.bRz * 0.96F;
                    float d = len3(x - bx, y - by, z - bz);
                    float are = 0.62F * Math.max(0.55F, m.bs * 0.9F);
                    float ar = clamp01(1.0F - (d - are * 0.75F) / (are * 0.45F));
                    if (ar > 0.0F) {
                        r += (tr * 0.97F - r) * ar;
                        g += (tg * 0.70F - g) * ar;
                        b += (tb * 0.70F - b) * ar;
                    }
                    float nip = clamp01(1.0F - (d - 0.30F) / 0.35F);
                    if (nip > 0.0F) {
                        r += (tr * 0.88F - r) * nip;
                        g += (tg * 0.58F - g) * nip;
                        b += (tb * 0.60F - b) * nip;
                    }
                }
            }
            if (m.hasBelly && m.beRx > 0.01F) {
                float navY = m.beY + 0.38F * m.beRy;
                float fxx = 0.0F;
                if (Math.abs(x) <= m.beRx) {
                    float q = 1.0F - ((navY - m.beY) / m.beRy) * ((navY - m.beY) / m.beRy)
                            - (x / m.beRx) * (x / m.beRx);
                    fxx = q > 0.0F ? (float) Math.sqrt(q) : 0.0F;
                }
                float navZ = m.beZ - m.beRz * fxx;
                float d = len3(x, y - navY, z - navZ);
                float nv = clamp01(1.0F - (d - 0.35F) / 0.45F);
                if (nv > 0.0F) {
                    r *= 1.0F - 0.22F * nv;
                    g *= 1.0F - 0.34F * nv;
                    b *= 1.0F - 0.34F * nv;
                }
            }
            // ---- head: hair + Elise-style face ----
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
                    r += (hr - r) * hairM;
                    g += (hg - g) * hairM;
                    b += (hb - b) * hairM;
                }
                float faceM = clamp01(1.0F - hairM) * smooth(0.45F, -0.15F, dzh);
                if (faceM > 0.01F) {
                    float blushAmt = expr == 2 ? 1.0F : expr == 1 ? 0.65F : 0.45F;
                    float qx1 = (Math.abs(x) - 2.15F) / 1.05F, qy1 = (y + 3.15F) / 0.75F;
                    float bl = clamp01(1.0F - (float) Math.sqrt(qx1 * qx1 + qy1 * qy1)) * blushAmt * faceM;
                    if (bl > 0.0F) {
                        r += (1.0F - r) * bl * 0.55F;
                        g += (tg * 0.62F - g) * bl * 0.5F;
                        b += (tb * 0.66F - b) * bl * 0.5F;
                    }
                    float qx2 = (Math.abs(x) - 1.45F) / 0.92F, qy2 = (y + 4.35F) / 0.62F;
                    float eye = clamp01(1.0F - (float) Math.sqrt(qx2 * qx2 + qy2 * qy2)) * (expr == 1 ? 0.60F : 1.0F) * faceM;
                    if (eye > 0.0F) {
                        r += (0.08F - r) * eye;
                        g += (0.06F - g) * eye;
                        b += (0.06F - b) * eye;
                    }
                    float qx3 = (Math.abs(x) - 1.45F) / 1.05F, qy3 = (y + 5.35F) / 0.28F;
                    float brow = clamp01(1.0F - (float) Math.sqrt(qx3 * qx3 + qy3 * qy3)) * 0.85F * faceM;
                    if (brow > 0.0F) {
                        r += (hr * 0.65F - r) * brow;
                        g += (hg * 0.65F - g) * brow;
                        b += (hb * 0.65F - b) * brow;
                    }
                    float mr = 0.55F, myv = 0.18F, mMix = 0.75F;
                    float mR = 0.55F, mG = 0.25F, mB = 0.28F;
                    if (expr == 1) { mr = 0.52F; myv = 0.62F; mMix = 0.98F; mR = 0.30F; mG = 0.10F; mB = 0.14F; }
                    if (expr == 2) { mr = 0.40F; myv = 0.40F; mMix = 0.95F; }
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
            if (m.hasPen && m.penLen > 0.01F) {
                float t = (y - m.penY) / m.penLen;
                if (t > 0.72F && t < 1.30F) {
                    float tt = clamp(t, 0.0F, 1.0F);
                    float penRadApprox = m.penRad > 0.01F ? m.penRad : 0.8F;
                    float dAx = len3(x - m.penX, y - (m.penY + tt * m.penLen), z - m.penZ) / penRadApprox;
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
            if (clothed) {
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
            m.cr[v] = clamp01(r * shade);
            m.cg[v] = clamp01(g * shade);
            m.cb[v] = clamp01(b * shade);
        }
    }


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
        m = buildParts(bust, hips, lactating, bs2, clothed, hasPenis, penLen, penGirth, balls, tr, tg, tb, hr, hg, hb, expr);
        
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
