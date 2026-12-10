package com.hardysaint.skylla.client.keybind;

import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Registers SKYLLA's keybinds with Forge. The binds themselves live in the shared
 * {@link SkyllaKeyBindings}; Forge needs an event to publish them to Options → Controls.
 */
public final class ForgeKeyBindingRegistration {
    private ForgeKeyBindingRegistration() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(final RegisterKeyMappingsEvent event) {
        event.register(SkyllaKeyBindings.OPEN_MENU);
        event.register(SkyllaKeyBindings.HUD_DETAILS);
    }
}
