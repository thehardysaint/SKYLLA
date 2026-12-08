package com.hardysaint.skylla.client.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * SKYLLA client keybindings, fully rebindable in Options → Controls → Key Binds → SKYLLA.
 */
public final class SkyllaKeyBindings {
    public static final String CATEGORY = "key.categories.skylla";

    public static final KeyMapping OPEN_MENU = new KeyMapping(
            "key.skylla.open_menu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_L,
            CATEGORY);

    /** Hold in-game to expand overflow HUD chips, show family names, and reveal the wallet strip. */
    public static final KeyMapping HUD_DETAILS = new KeyMapping(
            "key.skylla.hud_details",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            CATEGORY);

    private SkyllaKeyBindings() {
    }

    public static void register(final RegisterKeyMappingsEvent event) {
        event.register(OPEN_MENU);
        event.register(HUD_DETAILS);
    }
}
