package com.hardysaint.skylla.compat;

import net.minecraft.resources.ResourceLocation;

/**
 * Single seam for the handful of vanilla helpers whose spelling differs across the Minecraft 1.20.1
 * line and the three loaders SKYLLA ships on, so the shared core can call one name everywhere.
 *
 * <p>{@code ResourceLocation.fromNamespaceAndPath(ns, path)} and {@code ResourceLocation.parse(String)}
 * are 1.21 conveniences that Forge backported only into later 47.4.x builds. Older 47.x targets have
 * just the constructors, which carry identical semantics — so the shared core uses these two wrappers
 * and the {@code oldest-forge} CI job keeps compiling against 47.0.0. Do not "modernise" call sites back
 * to the 1.21 spellings: that job will fail.</p>
 *
 * <p>This class is byte-identical on all three loader paths. It is deliberately loader-agnostic: it used
 * to be called {@code ForgeCompat}, which stopped being true once the same shared code had to compile on
 * Fabric too. The one genuinely platform-specific helper lives in {@link PlatformSpecific}.</p>
 */
public final class PlatformCompat {
    private PlatformCompat() {
    }

    /** Backport-safe equivalent of {@code ResourceLocation.fromNamespaceAndPath(namespace, path)}. */
    public static ResourceLocation id(final String namespace, final String path) {
        return new ResourceLocation(namespace, path);
    }

    /** Backport-safe equivalent of {@code ResourceLocation.parse(value)}; throws on malformed input. */
    public static ResourceLocation parse(final String value) {
        return new ResourceLocation(value);
    }
}
