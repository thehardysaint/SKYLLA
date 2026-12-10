package com.hardysaint.skylla.compat;

import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/**
 * The genuinely Forge-specific half of the old {@code ForgeCompat} seam: resolving this mod's own
 * {@link ModContainer}, which only exists on the Forge/NeoForge side.
 *
 * <p>Deliberately resolved through {@link ModList} rather than {@code ModLoadingContext}: the latter
 * depends on which container happens to be "active" on the calling thread, and a config owning the wrong
 * container would write to the wrong TOML. The registry lookup is unambiguous, needs no thread-local
 * state, and exists in every 47.x build on both loaders.</p>
 *
 * <p>Only the Forge/NeoForge entrypoints call this, so the shared core never needs a Fabric variant.</p>
 */
public final class ForgePlatform {
    private ForgePlatform() {
    }

    public static ModContainer modContainer(final String modId) {
        return ModList.get().getModContainerById(modId)
                .orElseThrow(() -> new IllegalStateException("Mod container not found: " + modId));
    }
}
