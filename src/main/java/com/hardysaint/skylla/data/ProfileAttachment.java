package com.hardysaint.skylla.data;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Storage seam for the authoritative {@link PlayerRuneProfile}.
 *
 * <p>Every loader needs the same thing — one profile per player, persisted with the player — but each
 * spells it differently: Forge/NeoForge attach a {@code Capability} through {@code CapabilityManager},
 * Fabric attaches data through {@code AttachmentRegistry}. The profile's own serialization is vanilla NBT
 * ({@link PlayerRuneProfile#saveNBT()}), so only the <em>lookup</em> differs.</p>
 *
 * <p>Shared code therefore asks this class, and each loader installs a {@link Provider} once during
 * initialisation. Until then {@link #get} reports the profile as absent, which keeps early-bootstrap
 * callers on their existing null path instead of throwing.</p>
 */
public final class ProfileAttachment {
    public static final ResourceLocation ID = com.hardysaint.skylla.Skylla.id("rune_profile");

    private static volatile Provider provider;

    private ProfileAttachment() {
    }

    /** The loader's storage mechanism. */
    public interface Provider {
        /** The player's profile, or empty if this player has none attached yet. */
        Optional<PlayerRuneProfile> get(Player player);
    }

    /** Installed once from each loader's entrypoint. */
    public static void install(final Provider implementation) {
        provider = implementation;
    }

    /**
     * The player's authoritative profile.
     *
     * <p>Empty is a normal answer, not an error: GameTest mock players and players created before the
     * attachment is installed have no profile, and every caller already handles that (they fall back to a
     * fresh profile or skip the mutation).</p>
     */
    public static Optional<PlayerRuneProfile> get(final Player player) {
        Provider current = provider;
        if (current == null || player == null) {
            return Optional.empty();
        }
        return current.get(player);
    }
}
