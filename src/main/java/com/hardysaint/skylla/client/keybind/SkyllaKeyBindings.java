package com.hardysaint.skylla.client.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * SKYLLA client keybindings, fully rebindable in Options → Controls → Key Binds → SKYLLA.
 *
 * <p>These use vanilla's {@link KeyMapping} constructor. Forge's version additionally passes a
 * {@code KeyConflictContext}, which only affects <em>where</em> a bind is allowed to fire; binding to the
 * game window alone is what {@code IN_GAME} means, and that is the default behaviour on every loader.
 * Sharing the vanilla form keeps one definition of the two binds instead of three.</p>
 *
 * <p>Registration differs per loader (Forge's {@code RegisterKeyMappingsEvent}, Fabric's
 * {@code KeyBindingHelper}), so each loader's client initialiser registers the instances declared here.</p>
 */
public final class SkyllaKeyBindings {
    public static final String CATEGORY = "key.categories.skylla";

    public static final KeyMapping OPEN_MENU = new KeyMapping(
            "key.skylla.open_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_L,
            CATEGORY);

    /** Hold in-game to expand overflow HUD chips, show family names, and reveal the wallet strip. */
    public static final KeyMapping HUD_DETAILS = new KeyMapping(
            "key.skylla.hud_details",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            CATEGORY);

    private SkyllaKeyBindings() {
    }
}
