package com.biomeborders.render;

import com.biomeborders.detection.BiomeFace;
import com.biomeborders.detection.BorderSegment;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

public final class ShapeRenderer {

    private static final float PULL = 0.998f;

    private static final float WALL_H = 1.0f;
    private static final float CORE_H = 0.07f;
    private static final float HALO_H = 0.30f;
    private static final float BASE_H = 0.05f;
    private static final float LINE_W = 0.08f;

    private static final int BODY_R = 0, BODY_G = 170, BODY_B = 255;
    private static final int CORE_R = 170, CORE_G = 240, CORE_B = 255;
    private static final int FILL_R = 0, FILL_G = 150, FILL_B = 235;
    private static final int LINE_R = 110, LINE_G = 225, LINE_B = 255;

    private static final int BODY_BOTTOM_A = 20;
    private static final int BODY_TOP_A = 75;
    private static final int CORE_A = 210;
    private static final int HALO_A = 80;
    private static final int BASE_A = 120;

    private static final int FACE_A = 45;
    private static final int FACE_LINE_A = 200;
    private static final int FACE_GLOW_A = 120;

    private ShapeRenderer() {}

    public static void ribbon(PoseStack.Pose pose, VertexConsumer v, BorderSegment seg,
                              double camX, double camY, double camZ, float fade) {
        float x1 = (float) (seg.x1() - camX), z1 = (float) (seg.z1() - camZ);
        float x2 = (float) (seg.x2() - camX), z2 = (float) (seg.z2() - camZ);
        float b = (float) (seg.base() - camY);
        float coreLow = b + WALL_H - CORE_H, top = b + WALL_H;

        wall(pose, v, true, x1, z1, x2, z2, b, b + BASE_H,
                BODY_R, BODY_G, BODY_B, a(BASE_A, fade), a(BODY_BOTTOM_A, fade));
        wall(pose, v, true, x1, z1, x2, z2, b + BASE_H, coreLow,
                BODY_R, BODY_G, BODY_B, a(BODY_BOTTOM_A, fade), a(BODY_TOP_A, fade));
        wall(pose, v, true, x1, z1, x2, z2, coreLow, top,
                CORE_R, CORE_G, CORE_B, a(CORE_A, fade), a(CORE_A, fade));
        float dx = x2 - x1, dz = z2 - z1;
        float h0 = seg.rise1() > 0 ? CORE_H : 0.0f, h1 = seg.rise2() > 0 ? 1.0f - CORE_H : 1.0f;
        wall(pose, v, true, x1 + dx * h0, z1 + dz * h0, x1 + dx * h1, z1 + dz * h1, top, top + HALO_H,
                BODY_R, BODY_G, BODY_B, a(HALO_A, fade), 0);

        if (seg.rise1() > 0) {
            wall(pose, v, true, x1, z1, x1 + dx * CORE_H, z1 + dz * CORE_H, top, top + seg.rise1(),
                    CORE_R, CORE_G, CORE_B, a(CORE_A, fade), a(CORE_A, fade));
        }
        if (seg.rise2() > 0) {
            wall(pose, v, true, x2 - dx * CORE_H, z2 - dz * CORE_H, x2, z2, top, top + seg.rise2(),
                    CORE_R, CORE_G, CORE_B, a(CORE_A, fade), a(CORE_A, fade));
        }
    }

    public static void faceFill(PoseStack.Pose pose, VertexConsumer v, BiomeFace face,
                                double camX, double camY, double camZ, float fade) {
        float x = (float) (face.x() - camX), y = (float) (face.y() - camY), z = (float) (face.z() - camZ);
        float n = face.size();
        faceRect(pose, v, false, face.axis(), x, y, z, n, 0, n, 0, n, FILL_R, FILL_G, FILL_B, a(FACE_A, fade));
        faceEdges(pose, v, false, face, x, y, z, LINE_R, LINE_G, LINE_B, a(FACE_LINE_A, fade));
    }

    public static void faceGlow(PoseStack.Pose pose, VertexConsumer v, BiomeFace face,
                                double camX, double camY, double camZ, float fade) {
        if (face.edges() == 0) return;
        float x = (float) (face.x() - camX), y = (float) (face.y() - camY), z = (float) (face.z() - camZ);
        faceEdges(pose, v, true, face, x, y, z, CORE_R, CORE_G, CORE_B, a(FACE_GLOW_A, fade));
    }

    private static void faceEdges(PoseStack.Pose pose, VertexConsumer v, boolean twoSided, BiomeFace face,
                                  float x, float y, float z, int cr, int cg, int cb, int alpha) {
        int e = face.edges();
        float n = face.size();
        int axis = face.axis();
        if ((e & BiomeFace.EDGE_U_MIN) != 0) faceRect(pose, v, twoSided, axis, x, y, z, n, 0, LINE_W, 0, n, cr, cg, cb, alpha);
        if ((e & BiomeFace.EDGE_U_MAX) != 0) faceRect(pose, v, twoSided, axis, x, y, z, n, n - LINE_W, n, 0, n, cr, cg, cb, alpha);
        if ((e & BiomeFace.EDGE_V_MIN) != 0) faceRect(pose, v, twoSided, axis, x, y, z, n, 0, n, 0, LINE_W, cr, cg, cb, alpha);
        if ((e & BiomeFace.EDGE_V_MAX) != 0) faceRect(pose, v, twoSided, axis, x, y, z, n, 0, n, n - LINE_W, n, cr, cg, cb, alpha);
    }

    private static void faceRect(PoseStack.Pose pose, VertexConsumer v, boolean twoSided, int axis,
                                 float x, float y, float z, float n, float u0, float u1, float v0, float v1,
                                 int r, int g, int b, int alpha) {
        if (alpha <= 0) return;
        switch (axis) {
            case BiomeFace.AXIS_X -> quad(pose, v, twoSided,
                    x + n, y + v0, z + u0, x + n, y + v0, z + u1, x + n, y + v1, z + u1, x + n, y + v1, z + u0,
                    r, g, b, alpha, alpha);
            case BiomeFace.AXIS_Z -> quad(pose, v, twoSided,
                    x + u0, y + v0, z + n, x + u1, y + v0, z + n, x + u1, y + v1, z + n, x + u0, y + v1, z + n,
                    r, g, b, alpha, alpha);
            default -> quad(pose, v, twoSided,
                    x + u0, y + n, z + v0, x + u1, y + n, z + v0, x + u1, y + n, z + v1, x + u0, y + n, z + v1,
                    r, g, b, alpha, alpha);
        }
    }

    private static int a(int alpha, float fade) {
        return Math.round(alpha * fade);
    }

    private static void wall(PoseStack.Pose pose, VertexConsumer v, boolean twoSided,
                             float x1, float z1, float x2, float z2, float low, float high,
                             int r, int g, int b, int lowA, int highA) {
        quad(pose, v, twoSided, x1, low, z1, x2, low, z2, x2, high, z2, x1, high, z1, r, g, b, lowA, highA);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer v, boolean twoSided,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             int r, int g, int b, int abA, int cdA) {
        if (abA <= 0 && cdA <= 0) return;
        vertex(pose, v, ax, ay, az, r, g, b, abA);
        vertex(pose, v, bx, by, bz, r, g, b, abA);
        vertex(pose, v, cx, cy, cz, r, g, b, cdA);
        vertex(pose, v, dx, dy, dz, r, g, b, cdA);
        if (!twoSided) return;
        vertex(pose, v, dx, dy, dz, r, g, b, cdA);
        vertex(pose, v, cx, cy, cz, r, g, b, cdA);
        vertex(pose, v, bx, by, bz, r, g, b, abA);
        vertex(pose, v, ax, ay, az, r, g, b, abA);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer v, float x, float y, float z,
                               int r, int g, int b, int a) {
        v.addVertex(pose, x * PULL, y * PULL, z * PULL).setColor(r, g, b, a);
    }
}
