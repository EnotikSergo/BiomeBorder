package com.biomeborders.neoforge;

import com.biomeborders.BiomeBordersMod;
import com.biomeborders.detection.BiomeBorderDetector;
import com.biomeborders.hud.BiomeTitleHud;
import com.biomeborders.render.BiomeBorderRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = BiomeBordersMod.MOD_ID, dist = Dist.CLIENT)
public final class BiomeBordersModNeoForge {

    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
            Identifier.fromNamespaceAndPath(BiomeBordersMod.MOD_ID, "main"));

    private static final KeyMapping KEY_TOGGLE = new KeyMapping(
            BiomeBordersMod.KEY_TOGGLE, InputConstants.KEY_F9, CATEGORY);

    private static final KeyMapping KEY_FULL_3D = new KeyMapping(
            BiomeBordersMod.KEY_FULL_3D, InputConstants.KEY_F7, CATEGORY);

    public BiomeBordersModNeoForge(IEventBus modEventBus) {
        BiomeBordersMod.init();

        modEventBus.addListener(BiomeBordersModNeoForge::onRegisterKeyMappings);
        modEventBus.addListener(BiomeBordersModNeoForge::onRegisterGuiLayers);
        NeoForge.EVENT_BUS.addListener(BiomeBordersModNeoForge::onSubmitCustomGeometry);
        NeoForge.EVENT_BUS.addListener(BiomeBordersModNeoForge::onClientTick);
        NeoForge.EVENT_BUS.addListener(BiomeBordersModNeoForge::onLoggingOut);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(KEY_TOGGLE);
        event.register(KEY_FULL_3D);
        BiomeBordersMod.LOGGER.info("[BiomeBorders] NeoForge client ready. Toggle: F9, 3D: F7");
    }

    private static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CHAT,
                Identifier.fromNamespaceAndPath(BiomeBordersMod.MOD_ID, "biome_title"),
                (graphics, deltaTracker) -> BiomeTitleHud.render(graphics));
    }

    private static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        if (!BiomeBordersMod.enabled) return;
        if (!(Minecraft.getInstance().level instanceof ClientLevel level)) return;
        if (event.getLevelRenderState().cameraRenderState == null) return;

        BiomeBorderRenderer.render(
                event.getPoseStack(),
                event.getSubmitNodeCollector(),
                event.getLevelRenderState().cameraRenderState.pos,
                level);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        BiomeBorderDetector.reset();
        BiomeTitleHud.reset();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY_TOGGLE.consumeClick()) {
            BiomeBordersMod.toggle(mc);
        }
        while (KEY_FULL_3D.consumeClick()) {
            BiomeBordersMod.toggleFull3d(mc);
        }
        BiomeTitleHud.tick(mc);
    }
}
