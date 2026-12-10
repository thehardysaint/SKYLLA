package com.hardysaint.skylla.client.keybind;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

/**
 * Registers SKYLLA's keybinds with Fabric. The binds themselves live in the shared
 * {@link SkyllaKeyBindings}; Fabric needs a helper call to publish them to Options → Controls.
 */
public final class SkyllaFabricKeyBindings {
    private SkyllaFabricKeyBindings() {
    }

    public static void register() {
        KeyBindingHelper.registerKeyBinding(SkyllaKeyBindings.OPEN_MENU);
        KeyBindingHelper.registerKeyBinding(SkyllaKeyBindings.HUD_DETAILS);
    }
}
