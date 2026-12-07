package com.biomeborders.render;

import com.biomeborders.BiomeBordersMod;
import com.biomeborders.detection.BiomeBorderDetector;
import com.biomeborders.detection.BiomeFace;
import com.biomeborders.detection.BorderSegment;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

public final class BiomeBorderRenderer {

    private static final float FADE_START = 0.6f;

    private BiomeBorderRenderer() {}

    public static void render(PoseStack ps,
                              SubmitNodeCollector collector,
                              Vec3 camPos,
                              ClientLevel level) {

        if (!BiomeBordersMod.enabled) return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || level == null || camPos == null) return;

        BiomeBorderDetector.Result result = BiomeBorderDetector.update(level, player.blockPosition());
        if (result.segments().isEmpty() && result.faces().isEmpty()) return;

        View view = new View(result, camPos, (float) player.getX(), (float) player.getY(), (float) player.getZ());

        if (!result.faces().isEmpty()) {
            collector.submitCustomGeometry(ps, RenderTypes.debugQuads(), (pose, v) -> view.draw(pose, v, false));
        }
        collector.submitCustomGeometry(ps, RenderTypes.lightning(), (pose, v) -> view.draw(pose, v, true));
    }

    private record View(BiomeBorderDetector.Result result, Vec3 cam, float px, float py, float pz) {

        void draw(PoseStack.Pose pose, VertexConsumer v, boolean glow) {
            float radiusSq = (float) result.radius() * result.radius();
            if (glow) {
                for (BorderSegment seg : result.segments()) {
                    float dx = seg.midX() - px, dz = seg.midZ() - pz;
                    float distSq = dx * dx + dz * dz;
                    if (distSq >= radiusSq) continue;
                    ShapeRenderer.ribbon(pose, v, seg, cam.x, cam.y, cam.z, fade(distSq, radiusSq));
                }
            }
            for (BiomeFace face : result.faces()) {
                float half = face.size() * 0.5f;
                float dx = face.x() + half - px, dy = face.y() + half - py, dz = face.z() + half - pz;
                float distSq = dx * dx + dy * dy + dz * dz;
                if (distSq >= radiusSq) continue;
                float fade = fade(distSq, radiusSq);
                if (glow) ShapeRenderer.faceGlow(pose, v, face, cam.x, cam.y, cam.z, fade);
                else ShapeRenderer.faceFill(pose, v, face, cam.x, cam.y, cam.z, fade);
            }
        }

        private static float fade(float distSq, float radiusSq) {
            float t = ((float) Math.sqrt(distSq / radiusSq) - FADE_START) / (1.0f - FADE_START);
            if (t <= 0.0f) return 1.0f;
            if (t >= 1.0f) return 0.0f;
            return 1.0f - t * t * (3.0f - 2.0f * t);
        }
    }
}
