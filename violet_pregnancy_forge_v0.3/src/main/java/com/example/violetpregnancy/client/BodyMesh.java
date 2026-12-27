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

    // ------------------------------------------------------------------ her-model build

    private static final float HER_BX = 2.45F, HER_BY = 2.05F, HER_BZ = -2.6F;
    private static final float HER_BUX = 2.55F, HER_BUY = 11.3F, HER_BUZ = 1.1F;
    private static final float HER_BEY = 9.3F, HER_BEZ = -1.0F;
    private static final float HER_BERX = 3.0F, HER_BERY = 3.0F, HER_BERZ = 2.6F;

    private static float gauss(float x, float y, float z, float cx, float cy, float cz, float r) {
        float d = len3(x - cx, y - cy, z - cz);
        return clamp01(1.5F - d / r);
    }

    private static Mesh buildHerMesh(int bust, int hips, boolean lactating, float bs2, boolean clothed,
                                     boolean hasPenis, int penisLength, int penisGirth, int balls,
                                     float tr, float tg, float tb, float hr, float hg, float hb, int expr) {
        float bs = 0.75F + bust * 0.42F + (lactating ? 0.10F : 0.0F);
        boolean hasBelly = bs2 > 0.01F;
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

        ArrayList<Float> px = new ArrayList<>(), py = new ArrayList<>(), pz = new ArrayList<>();
        ArrayList<Float> wB = new ArrayList<>(), wBe = new ArrayList<>(), wBu = new ArrayList<>();
        ArrayList<Float> wBa = new ArrayList<>(), wPen = new ArrayList<>(), wArm = new ArrayList<>(), wLeg = new ArrayList<>();
        ArrayList<Byte> ptype = new ArrayList<>();
        ArrayList<Integer> quads = new ArrayList<>();
        ArrayList<float[]> ranges = new ArrayList<>();

        int V0 = HerBody.PX.length;
        float rB = Math.max(1.7F, bs * 1.6F);
        float bellyScale = clamp01(bs2 / 1.2F);
        for (int v = 0; v < V0; v++) {
            float x = HerBody.PX[v], y = HerBody.PY[v], z = HerBody.PZ[v];
            byte t = HerBody.PTYPE[v];
            float b = 0.0F, be = 0.0F, bu = 0.0F, arm = 0.0F, leg = 0.0F, hip = 0.0F;
            if (t == 2 || t == 3) {
                arm = 1.0F;
            } else if (t == 4 || t == 5) {
                leg = 1.0F;
            } else if (t == 0) {
                float sx = x < 0.0F ? -1.0F : 1.0F;
                b = gauss(x, y, z, HER_BX * sx, HER_BY, HER_BZ, rB) * smooth(-0.2F, -1.1F, z);
                bu = gauss(x, y, z, HER_BUX * sx, HER_BUY, HER_BUZ, 2.7F) * smooth(0.2F, 1.2F, z);
                float bd = (float) Math.sqrt((x / HER_BERX) * (x / HER_BERX)
                        + ((y - HER_BEY) / HER_BERY) * ((y - HER_BEY) / HER_BERY)
                        + ((z - HER_BEZ) / HER_BERZ) * ((z - HER_BEZ) / HER_BERZ));
                be = clamp01(1.6F - bd) * smooth(1.0F, -0.5F, z) * bellyScale;
                hip = gauss(x, y, z, 3.6F * sx, 10.8F, 0.2F, 2.4F);
            }
            // slider shape offsets (bust / hips / pregnancy belly)
            if (b > 0.001F && bust != 2) z -= b * (bust - 2) * (bust < 2 ? 1.3F : 0.85F);
            if (hip > 0.001F && hips != 2) x += (x < 0.0F ? -1.0F : 1.0F) * hip * (hips - 2) * 0.55F;
            if (bu > 0.001F && hips != 2) z += bu * (hips - 2) * 0.35F;
            if (be > 0.001F && hasBelly) {
                z -= be * bs2 * 0.85F;
                y += be * bs2 * 0.12F;
            }
            px.add(x); py.add(y); pz.add(z);
            wB.add(b); wBe.add(be); wBu.add(bu); wBa.add(0.0F); wPen.add(0.0F); wArm.add(arm); wLeg.add(leg);
            ptype.add(t);
        }
        for (int q : HerBody.QUADS) quads.add(q);
        for (float[] r : HerBody.RANGES) ranges.add(new float[]{r[0], r[1], r[2], r[3], r[4], r[5]});

        // procedural penis + balls (her female mesh has none) and the clothing hood, via Builder
        if (male || clothed) {
            Builder b = new Builder();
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
                        final float fy = ballsY, fr = ballsR;
                        b.part(cx, fy, -0.95F, () -> b.ellipsoid(cx, fy, -0.95F, fr * 0.95F, fr, fr, 10, 14));
                    }
                }
            }
            b.tag = 0;
            if (clothed) b.part(0.0F, 1.7F, 1.35F, () -> b.ellipsoid(0.0F, 1.7F, 1.35F, 2.55F, 1.85F, 1.35F, 9, 16));
            int off = px.size();
            for (int i = 0; i < b.n; i++) {
                px.add(b.px[i]); py.add(b.py[i]); pz.add(b.pz[i]);
                wB.add(b.wB[i]); wBe.add(b.wBe[i]); wBu.add(b.wBu[i]); wBa.add(b.wBa[i]);
                wPen.add(b.wPen[i]); wArm.add(b.wArm[i]); wLeg.add(b.wLeg[i]);
                ptype.add(b.wPen[i] > 0.5F ? (byte) 6 : (byte) 0);
            }
            for (int i = 0; i < b.qn; i++) quads.add(b.quads[i] + off);
            for (float[] r : b.partRanges) ranges.add(new float[]{r[0] + off, r[1] + off, r[2], r[3], r[4], 1.0F});
        }

        Mesh m = new Mesh();
        int V = px.size();
        m.vcount = V;
        m.px = toFloatArray(px); m.py = toFloatArray(py); m.pz = toFloatArray(pz);
        m.wB = toFloatArray(wB); m.wBe = toFloatArray(wBe); m.wBu = toFloatArray(wBu);
        m.wBa = toFloatArray(wBa); m.wPen = toFloatArray(wPen);
        m.wArm = toFloatArray(wArm); m.wLeg = toFloatArray(wLeg);
        m.ptype = new byte[V];
        for (int i = 0; i < V; i++) m.ptype[i] = ptype.get(i);
        m.quads = new int[quads.size()];
        for (int i = 0; i < quads.size(); i++) m.quads[i] = quads.get(i);
        m.qcount = m.quads.length / 4;

        m.nx = new float[V]; m.ny = new float[V]; m.nz = new float[V];
        for (int qi = 0; qi < m.quads.length; qi += 4) {
            int a = m.quads[qi], c1 = m.quads[qi + 2];
            float e1x = m.px[m.quads[qi + 1]] - m.px[a], e1y = m.py[m.quads[qi + 1]] - m.py[a], e1z = m.pz[m.quads[qi + 1]] - m.pz[a];
            float e2x = m.px[c1] - m.px[a], e2y = m.py[c1] - m.py[a], e2z = m.pz[c1] - m.pz[a];
            float fx = e1y * e2z - e1z * e2y, fy = e1z * e2x - e1x * e2z, fz = e1x * e2y - e1y * e2x;
            for (int k = 0; k < 4; k++) {
                int v = m.quads[qi + k];
                m.nx[v] += fx; m.ny[v] += fy; m.nz[v] += fz;
            }
        }
        for (float[] r : ranges) {
            if (r[5] < 0.5F) continue;
            int s0 = (int) r[0], s1 = (int) r[1];
            float dot = 0.0F;
            for (int v = s0; v < s1; v++) {
                float l = len3(m.nx[v], m.ny[v], m.nz[v]);
                if (l < 1.0E-5F) l = 1.0F;
                dot += (m.nx[v] / l) * (m.px[v] - r[2]) + (m.ny[v] / l) * (m.py[v] - r[3]) + (m.nz[v] / l) * (m.pz[v] - r[4]);
            }
            if (dot < 0.0F) {
                for (int v = s0; v < s1; v++) { m.nx[v] *= -1.0F; m.ny[v] *= -1.0F; m.nz[v] *= -1.0F; }
                for (int qi = 0; qi < m.quads.length; qi += 4) {
                    if (m.quads[qi] >= s0 && m.quads[qi] < s1) {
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
        m.hasButt = true;
        m.hasPen = male;
        m.hasBalls = hasBalls;
        m.bs = bs;
        m.bX = HER_BX; m.bY = HER_BY; m.bZ = HER_BZ; m.bRz = 2.6F;
        m.beX = 0.0F;
        m.beY = hasBelly ? HER_BEY : 0.0F;
        m.beZ = hasBelly ? HER_BEZ : 0.0F;
        m.beRx = hasBelly ? HER_BERX : 0.0F;
        m.beRy = hasBelly ? HER_BERY : 0.0F;
        m.beRz = hasBelly ? HER_BERZ : 0.0F;
        m.buX = HER_BUX; m.buY = HER_BUY; m.buZ = HER_BUZ;
        m.penX = 0.0F; m.penY = 11.05F; m.penZ = -1.65F; m.penLen = penLen; m.penRad = penRad;
        m.armPX = 4.0F; m.armPY = 1.55F;
        m.legPX = 2.0F; m.legPY = 12.0F;

        computeColors(m, tr, tg, tb, hr, hg, hb, expr, clothed);
        return m;
    }

    private static float[] toFloatArray(ArrayList<Float> list) {
        float[] a = new float[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        return a;
    }


public static final class Mesh {
        float[] px, py, pz, nx, ny, nz, cr, cg, cb;
        float[] wB, wBe, wBu, wBa, wPen, wArm, wLeg;
        float[] fx, fy, fz;
        byte[] ptype;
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
            byte t = m.ptype[v];
            float r = r0, g = g0, b = b0;
            if (t == 1) {
                // ---- cube head: painted hair + face ----
                float dxh = x / 4.0F, dyh = (y + 4.35F) / 4.05F, dzh = z / 4.0F;
                float dl = len3(dxh, dyh, dzh);
                if (dl < 1.0E-4F) dl = 1.0F;
                dxh /= dl;
                dyh /= dl;
                dzh /= dl;
                float hairM = smooth(-0.30F, -0.55F, dyh);
                hairM = Math.max(hairM, smooth(0.32F, 0.52F, dzh));
                hairM = Math.max(hairM, smooth(0.78F, 0.90F, Math.abs(dxh)) * (1.0F - smooth(0.28F, 0.48F, dyh)));
                hairM = clamp01(hairM);
                if (hairM > 0.01F) {
                    r += (hr - r) * hairM;
                    g += (hg - g) * hairM;
                    b += (hb - b) * hairM;
                }
                float faceM = clamp01(1.0F - hairM) * smooth(0.45F, -0.15F, dzh);
                if (faceM > 0.01F) {
                    float ax = Math.abs(x);
                    float blushAmt = expr == 2 ? 0.8F : expr == 1 ? 0.5F : 0.32F;
                    float qx1 = (ax - 2.3F) / 0.95F, qy1 = (y + 3.45F) / 0.7F;
                    float bl = clamp01(1.0F - (float) Math.sqrt(qx1 * qx1 + qy1 * qy1)) * blushAmt * faceM;
                    if (bl > 0.0F) {
                        r += (1.0F - r) * bl * 0.5F;
                        g += (tg * 0.66F - g) * bl * 0.45F;
                        b += (tb * 0.68F - b) * bl * 0.45F;
                    }
                    if (ax > 0.85F && ax < 2.75F && y > -6.55F && y < -5.85F) {
                        float bw = 0.9F * faceM;
                        r += (hr * 0.6F - r) * bw;
                        g += (hg * 0.6F - g) * bw;
                        b += (hb * 0.6F - b) * bw;
                    }
                    if (ax > 0.85F && ax < 2.75F && y > -5.75F && y < -4.25F) {
                        float ew = (expr == 1 ? 0.55F : 1.0F) * faceM;
                        r += (0.07F - r) * ew;
                        g += (0.05F - g) * ew;
                        b += (0.05F - b) * ew;
                    }
                    if (Math.abs(ax - 1.45F) < 0.55F && Math.abs(y + 4.95F) < 0.55F) {
                        float gw = 0.85F * faceM;
                        r += (0.95F - r) * gw;
                        g += (0.94F - g) * gw;
                        b += (0.92F - b) * gw;
                    }
                    boolean inMouth = false;
                    float mMix = 0.92F, mR = 0.42F, mG = 0.16F, mB = 0.20F;
                    if (expr == 0) inMouth = ax < 0.55F && y > -2.45F && y < -1.95F;
                    if (expr == 1) { inMouth = ax < 0.5F && y > -2.65F && y < -1.55F; mMix = 0.98F; mR = 0.30F; mG = 0.10F; mB = 0.14F; }
                    if (expr == 2) { inMouth = ax < 0.35F && y > -2.35F && y < -1.95F; mMix = 0.95F; }
                    if (inMouth) {
                        float mo = mMix * faceM;
                        r += (mR - r) * mo;
                        g += (mG - g) * mo;
                        b += (mB - b) * mo;
                    }
                }
            } else {
                if (m.hasBreast && t == 0) {
                    for (int side = -1; side <= 1; side += 2) {
                        float bx = m.bX * side, by = m.bY + 0.35F;
                        float bz = m.bZ - 2.35F;
                        float ddx2 = (x - bx) / 0.95F, ddy2 = (y - by) / 1.25F, ddz2 = (z - bz) / 0.95F;
                        float d = (float) Math.sqrt(ddx2 * ddx2 + ddy2 * ddy2 + ddz2 * ddz2);
                        float are = 0.62F * Math.max(0.55F, m.bs * 0.85F);
                        float ar = clamp01(1.0F - (d - are * 0.8F) / (are * 0.5F)) * 0.55F;
                        if (ar > 0.0F) {
                            r += (tr * 0.97F - r) * ar;
                            g += (tg * 0.85F - g) * ar;
                            b += (tb * 0.85F - b) * ar;
                        }
                        float nip = clamp01(1.0F - (d - 0.16F) / 0.22F) * 0.8F;
                        if (nip > 0.0F) {
                            r += (tr * 0.94F - r) * nip;
                            g += (tg * 0.78F - g) * nip;
                            b += (tb * 0.80F - b) * nip;
                        }
                    }
                }
                if (m.hasBelly && t == 0 && m.beRx > 0.01F) {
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
                if (m.hasPen && t == 6 && m.penLen > 0.01F) {
                    float tt = clamp((y - m.penY) / m.penLen, 0.0F, 1.0F);
                    float gl = smooth(0.80F, 0.97F, tt);
                    if (gl > 0.0F) {
                        r += (tr * 0.97F - r) * gl;
                        g += (tg * 0.76F - g) * gl;
                        b += (tb * 0.78F - b) * gl;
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
            }
            float lam = clamp(n0 * lxN + n1 * lyN + n2 * lzN, -1.0F, 1.0F) * 0.5F + 0.5F;
            float shade = 0.80F + 0.22F * lam;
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
        m = buildHerMesh(bust, hips, lactating, bs2, clothed, hasPenis, penLen, penGirth, balls, tr, tg, tb, hr, hg, hb, expr);
        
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
