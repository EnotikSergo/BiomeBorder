package com.biomeborders.fabric.client;

import com.biomeborders.BiomeBordersMod;
import com.biomeborders.detection.BiomeBorderDetector;
import com.biomeborders.hud.BiomeTitleHud;
import com.biomeborders.render.BiomeBorderRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class BiomeBordersClientFabric implements ClientModInitializer {

    private static KeyMapping keyToggle;
    private static KeyMapping keyFull3d;

    @Override
    public void onInitializeClient() {
        BiomeBordersMod.init();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(BiomeBordersMod.MOD_ID, "main"));

        keyToggle = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                BiomeBordersMod.KEY_TOGGLE, InputConstants.KEY_F9, category));
        keyFull3d = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                BiomeBordersMod.KEY_FULL_3D, InputConstants.KEY_F7, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (keyToggle.consumeClick()) {
                BiomeBordersMod.toggle(client);
            }
            while (keyFull3d.consumeClick()) {
                BiomeBordersMod.toggleFull3d(client);
            }
            BiomeTitleHud.tick(client);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BiomeBorderDetector.reset();
            BiomeTitleHud.reset();
        });

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(BiomeBordersMod.MOD_ID, "biome_title"),
                (graphics, deltaTracker) -> BiomeTitleHud.render(graphics));

        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!BiomeBordersMod.enabled) return;
            if (!(Minecraft.getInstance().level instanceof ClientLevel level)) return;
            if (context.levelState().cameraRenderState == null) return;

            BiomeBorderRenderer.render(
                    context.poseStack(),
                    context.submitNodeCollector(),
                    context.levelState().cameraRenderState.pos,
                    level);
        });

        BiomeBordersMod.LOGGER.info("[BiomeBorders] Fabric client ready. Toggle: F9, 3D: F7");
    }
}
