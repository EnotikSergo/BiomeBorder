package com.biomeborders.hud;

import com.biomeborders.BiomeBordersMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;

public final class BiomeTitleHud {

    private static final int STABLE_TICKS = 10;
    private static final long FADE_IN_MS = 700;
    private static final long HOLD_MS = 2500;
    private static final long FADE_OUT_MS = 1000;
    private static final float SCALE = 1.6f;
    private static final float SLIDE = 8.0f;
    private static final int TOP = 18;
    private static final int TEXT_RGB = 0xA8F0FF;
    private static final int LINE_RGB = 0x00AAFF;

    private static ClientLevel lastLevel;
    private static ResourceKey<Biome> shown;
    private static ResourceKey<Biome> candidate;
    private static int candidateTicks;
    private static Component title;
    private static long startMs = -1;

    private BiomeTitleHud() {}

    public static void reset() {
        lastLevel = null;
        shown = null;
        candidate = null;
        candidateTicks = 0;
        title = null;
        startMs = -1;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (mc.level != lastLevel) {
            reset();
            lastLevel = mc.level;
        }
        if (!mc.level.hasChunk(mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4)) return;

        ResourceKey<Biome> key = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().orElse(null);
        if (key == null || key == shown) {
            candidate = null;
            candidateTicks = 0;
            return;
        }
        if (key != candidate) {
            candidate = key;
            candidateTicks = 0;
        }
        if (++candidateTicks >= STABLE_TICKS) {
            shown = key;
            title = name(key.identifier());
            startMs = Util.getMillis();
            candidate = null;
            candidateTicks = 0;
        }
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!BiomeBordersMod.enabled || title == null || startMs < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden()) return;

        long t = Util.getMillis() - startMs;
        float alpha;
        if (t < FADE_IN_MS) alpha = smooth(t / (float) FADE_IN_MS);
        else if (t < FADE_IN_MS + HOLD_MS) alpha = 1.0f;
        else if (t < FADE_IN_MS + HOLD_MS + FADE_OUT_MS) alpha = 1.0f - smooth((t - FADE_IN_MS - HOLD_MS) / (float) FADE_OUT_MS);
        else return;

        int a = Math.round(alpha * 255);
        if (a < 8) return;

        Font font = mc.font;
        float slide = t < FADE_IN_MS ? (1.0f - alpha) * SLIDE : 0.0f;
        int centerX = g.guiWidth() / 2;

        g.pose().pushMatrix();
        g.pose().translate(centerX, TOP - slide);
        g.pose().scale(SCALE, SCALE);
        g.centeredText(font, title, 0, 0, (a << 24) | TEXT_RGB);
        g.pose().popMatrix();

        int half = Math.round(font.width(title) * SCALE / 2) + 24;
        int lineY = Math.round(TOP - slide + font.lineHeight * SCALE + 3);
        int steps = 6;
        for (int s = 0; s < steps; s++) {
            int la = Math.round(a * 0.8f * (1.0f - s / (float) steps));
            if (la < 8) continue;
            int inner = half * s / steps, outer = half * (s + 1) / steps;
            g.fill(centerX - outer, lineY, centerX - inner, lineY + 1, (la << 24) | LINE_RGB);
            g.fill(centerX + inner, lineY, centerX + outer, lineY + 1, (la << 24) | LINE_RGB);
        }
    }

    private static Component name(Identifier id) {
        String key = Util.makeDescriptionId("biome", id);
        return Language.getInstance().has(key) ? Component.translatable(key) : Component.literal(id.getPath());
    }

    private static float smooth(float x) {
        x = Math.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }
}
