package com.example.violetpregnancy.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Small procedural mesh helper: smooth, round body parts (ellipsoids, spherical caps and capsules)
 * instead of Minecraft's blocky cubes. All sizes are in model pixels (1 pixel = 1/16 block); the
 * vertices are transformed with the current {@link PoseStack} pose, so the shapes follow the body,
 * limbs and poses exactly like normal model parts.
 *
 * <p>Model space convention: +Y goes down, the character faces -Z.</p>
 */
public final class RoundMesh {
    private RoundMesh() {}

    /**
     * Full ellipsoid. Its texture pole sits on -Z (the front), so a "pole = darker" texture (glans,
     * navel) faces the viewer. UVs: u around (0..1), v from the front pole (0) to the back pole (1).
     */
    public static void ellipsoid(PoseStack poseStack, VertexConsumer buf, int light,
                                 float rx, float ry, float rz, int rings, int segs,
                                 float red, float green, float blue, float alpha) {
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < rings; i++) {
            float t0 = (float) (Math.PI * i / rings);
            float t1 = (float) (Math.PI * (i + 1) / rings);
            float v0 = (float) i / rings;
            float v1 = (float) (i + 1) / rings;
            for (int j = 0; j < segs; j++) {
                float p0 = (float) (Math.PI * 2.0 * j / segs);
                float p1 = (float) (Math.PI * 2.0 * (j + 1) / segs);
                float u0 = (float) j / segs;
                float u1 = (float) (j + 1) / segs;
                sphereVertex(buf, pose, light, rx, ry, rz, t0, p0, u0, v0, red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t1, p0, u0, v1, red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t1, p1, u1, v1, red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t0, p1, u1, v0, red, green, blue, alpha);
            }
        }
    }

    /**
     * Spherical cap around the -Z pole (areola, navel). The texture is mapped as a disc: the pole is
     * the texture centre, the rim is the texture edge - so a radial "dark centre" texture lines up.
     */
    public static void cap(PoseStack poseStack, VertexConsumer buf, int light,
                           float rx, float ry, float rz, float cone, int rings, int segs,
                           float red, float green, float blue, float alpha) {
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < rings; i++) {
            float f0 = (float) i / rings;
            float f1 = (float) (i + 1) / rings;
            float t0 = cone * f0;
            float t1 = cone * f1;
            for (int j = 0; j < segs; j++) {
                float p0 = (float) (Math.PI * 2.0 * j / segs);
                float p1 = (float) (Math.PI * 2.0 * (j + 1) / segs);
                sphereVertex(buf, pose, light, rx, ry, rz, t0, p0,
                        0.5F + 0.5F * f0 * (float) Math.cos(p0), 0.5F + 0.5F * f0 * (float) Math.sin(p0),
                        red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t1, p0,
                        0.5F + 0.5F * f1 * (float) Math.cos(p0), 0.5F + 0.5F * f1 * (float) Math.sin(p0),
                        red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t1, p1,
                        0.5F + 0.5F * f1 * (float) Math.cos(p1), 0.5F + 0.5F * f1 * (float) Math.sin(p1),
                        red, green, blue, alpha);
                sphereVertex(buf, pose, light, rx, ry, rz, t0, p1,
                        0.5F + 0.5F * f0 * (float) Math.cos(p1), 0.5F + 0.5F * f0 * (float) Math.sin(p1),
                        red, green, blue, alpha);
            }
        }
    }

    /**
     * Capsule along +Y: base cap centre at y = 0, top cap centre at y = length. UV v runs from the base
     * (0) to the tip (1), u goes around.
     */
    public static void capsule(PoseStack poseStack, VertexConsumer buf, int light,
                               float length, float radius, int capRings, int segs,
                               float red, float green, float blue, float alpha) {
        int c = Math.max(1, capRings);
        int count = 2 * c + 2;
        float[] py = new float[count];
        float[] pr = new float[count];
        float[] pny = new float[count];
        float[] pnr = new float[count];
        int idx = 0;
        for (int k = 0; k <= c; k++) {
            float phi = (float) (-Math.PI / 2.0 + Math.PI / 2.0 * k / c);
            float s = (float) Math.sin(phi);
            float co = (float) Math.cos(phi);
            py[idx] = radius * s;
            pr[idx] = radius * co;
            pny[idx] = s;
            pnr[idx] = co;
            idx++;
        }
        py[idx] = length;
        pr[idx] = radius;
        pny[idx] = 0.0F;
        pnr[idx] = 1.0F;
        idx++;
        for (int k = 1; k <= c; k++) {
            float phi = (float) (Math.PI / 2.0 * k / c);
            float s = (float) Math.sin(phi);
            float co = (float) Math.cos(phi);
            py[idx] = length + radius * s;
            pr[idx] = radius * co;
            pny[idx] = s;
            pnr[idx] = co;
            idx++;
        }
        PoseStack.Pose pose = poseStack.last();
        for (int i = 0; i < count - 1; i++) {
            float v0 = (float) i / (count - 1);
            float v1 = (float) (i + 1) / (count - 1);
            for (int j = 0; j < segs; j++) {
                float p0 = (float) (Math.PI * 2.0 * j / segs);
                float p1 = (float) (Math.PI * 2.0 * (j + 1) / segs);
                float u0 = (float) j / segs;
                float u1 = (float) (j + 1) / segs;
                capsuleVertex(buf, pose, light, py[i], pr[i], pny[i], pnr[i], p0, u0, v0, red, green, blue, alpha);
                capsuleVertex(buf, pose, light, py[i + 1], pr[i + 1], pny[i + 1], pnr[i + 1], p0, u0, v1, red, green, blue, alpha);
                capsuleVertex(buf, pose, light, py[i + 1], pr[i + 1], pny[i + 1], pnr[i + 1], p1, u1, v1, red, green, blue, alpha);
                capsuleVertex(buf, pose, light, py[i], pr[i], pny[i], pnr[i], p1, u1, v0, red, green, blue, alpha);
            }
        }
    }

    private static void sphereVertex(VertexConsumer buf, PoseStack.Pose pose, int light,
                                     float rx, float ry, float rz, float t, float p, float u, float v,
                                     float red, float green, float blue, float alpha) {
        float st = (float) Math.sin(t);
        float ct = (float) Math.cos(t);
        float cp = (float) Math.cos(p);
        float sp = (float) Math.sin(p);
        float x = rx * st * cp;
        float y = ry * st * sp;
        float z = -rz * ct;
        float nx = x / (rx * rx);
        float ny = y / (ry * ry);
        float nz = z / (rz * rz);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-5F) {
            nx = 0.0F;
            ny = 0.0F;
            nz = -1.0F;
            len = 1.0F;
        }
        emit(buf, pose, light, x / 16.0F, y / 16.0F, z / 16.0F, nx / len, ny / len, nz / len, u, v,
                red, green, blue, alpha);
    }

    private static void capsuleVertex(VertexConsumer buf, PoseStack.Pose pose, int light,
                                      float y, float r, float ny, float nr, float p, float u, float v,
                                      float red, float green, float blue, float alpha) {
        float cp = (float) Math.cos(p);
        float sp = (float) Math.sin(p);
        emit(buf, pose, light, r * cp / 16.0F, y / 16.0F, r * sp / 16.0F, nr * cp, ny, nr * sp, u, v,
                red, green, blue, alpha);
    }

    private static void emit(VertexConsumer buf, PoseStack.Pose pose, int light,
                             float x, float y, float z, float nx, float ny, float nz,
                             float u, float v, float red, float green, float blue, float alpha) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float wx = m.m00 * x + m.m10 * y + m.m20 * z + m.m30;
        float wy = m.m01 * x + m.m11 * y + m.m21 * z + m.m31;
        float wz = m.m02 * x + m.m12 * y + m.m22 * z + m.m32;
        float wnx = n.m00 * nx + n.m10 * ny + n.m20 * nz;
        float wny = n.m01 * nx + n.m11 * ny + n.m21 * nz;
        float wnz = n.m02 * nx + n.m12 * ny + n.m22 * nz;
        buf.vertex(wx, wy, wz)
                .color(red, green, blue, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(wnx, wny, wnz)
                .endVertex();
    }
}
