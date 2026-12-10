package com.hardysaint.skylla.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/**
 * Single seam for the handful of vanilla/Forge helpers whose names changed during the 1.20.1 Forge
 * line, so SKYLLA can declare {@code forge_version_range=[47,)} and still compile on <em>every</em>
 * 1.20.1 build instead of only the newest one.
 *
 * <p>Forge backported three 1.21 conveniences into later 47.x builds:</p>
 * <ul>
 *   <li>{@code ResourceLocation.fromNamespaceAndPath(ns, path)} — absent before 47.4.x,</li>
 *   <li>{@code ResourceLocation.parse(String)} — absent before 47.4.x,</li>
 *   <li>{@code FMLJavaModLoadingContext#getContainer()} — absent before 47.4.x.</li>
 * </ul>
 *
 * <p>The replacements below ({@code new ResourceLocation(...)} and {@code ModLoadingContext.get()})
 * carry the exact same semantics and exist in 47.0.0, so the compatibility floor is the oldest build
 * in the line while the newest build still compiles. Do not "modernise" call sites back to the
 * 1.21 spellings: the {@code oldest-forge} CI job compiles against 47.0.0 and will fail.</p>
 */
public final class ForgeCompat {
    private ForgeCompat() {
    }

    /** Backport-safe equivalent of {@code ResourceLocation.fromNamespaceAndPath(namespace, path)}. */
    public static ResourceLocation id(final String namespace, final String path) {
        return new ResourceLocation(namespace, path);
    }

    /** Backport-safe equivalent of {@code ResourceLocation.parse(value)}; throws on malformed input. */
    public static ResourceLocation parse(final String value) {
        return new ResourceLocation(value);
    }

    /**
     * Backport-safe equivalent of {@code FMLJavaModLoadingContext#getContainer()} (added in Forge 47.4.x,
     * never present in NeoForge's 47.1.x line).
     *
     * <p>Deliberately resolved through {@link ModList} instead of {@code ModLoadingContext}: the latter
     * depends on which container happens to be "active" on the calling thread, and a config owning the
     * wrong {@link ModContainer} would write to the wrong TOML. The registry lookup is unambiguous, needs
     * no thread-local state, and exists in every 47.x build on both loaders — which is why the NeoForge
     * target needs no separate shim here.</p>
     */
    public static ModContainer modContainer(final String modId) {
        return ModList.get().getModContainerById(modId)
                .orElseThrow(() -> new IllegalStateException("Mod container not found: " + modId));
    }
}
