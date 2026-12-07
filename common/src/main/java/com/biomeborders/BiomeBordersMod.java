package com.biomeborders;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BiomeBordersMod {

    public static final String MOD_ID = "biomeborders";
    public static final String KEY_TOGGLE = "key.biomeborders.toggle";
    public static final String KEY_FULL_3D = "key.biomeborders.full3d";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static boolean enabled = true;
    public static boolean full3d = false;

    private BiomeBordersMod() {}

    public static void init() {
        LOGGER.info("[BiomeBorders] Initialised");
    }

    public static void toggle(Minecraft client) {
        enabled = !enabled;
        message(client, enabled
                ? Component.literal("Biome Borders shows").withStyle(ChatFormatting.GREEN)
                : Component.literal("Biome Borders hide").withStyle(ChatFormatting.RED));
    }

    public static void toggleFull3d(Minecraft client) {
        full3d = !full3d;
        message(client, full3d
                ? Component.literal("Full 3D mode ON").withStyle(ChatFormatting.AQUA)
                : Component.literal("Full 3D mode OFF").withStyle(ChatFormatting.GRAY));
    }

    private static void message(Minecraft client, Component text) {
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[BiomeBorders] ").withStyle(ChatFormatting.GOLD).append(text));
        }
    }
}
