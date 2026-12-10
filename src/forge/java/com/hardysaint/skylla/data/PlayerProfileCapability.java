package com.hardysaint.skylla.data;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;

/**
 * Forge capability attaching {@link PlayerRuneProfile} to every {@link Player}.
 * Vanilla persists player capabilities inside {@code world/playerdata/<uuid>.dat} during normal
 * player saves (autosave, disconnect, server stop), so rune triggers never cause disk writes.
 */
public final class PlayerProfileCapability {
    public static final ResourceLocation ID = Skylla.id("rune_profile");
    public static final Capability<PlayerRuneProfile> PLAYER_PROFILE =
            CapabilityManager.get(new CapabilityToken<>() { });

    private PlayerProfileCapability() {
    }

    public static void register(final RegisterCapabilitiesEvent event) {
        event.register(PlayerRuneProfile.class);
    }

    /** Installs the capability as the shared {@link ProfileAttachment} provider. */
    public static void installProvider() {
        ProfileAttachment.install(player -> player.getCapability(PLAYER_PROFILE).resolve());
    }
}
