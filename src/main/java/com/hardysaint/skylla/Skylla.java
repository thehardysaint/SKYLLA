package com.hardysaint.skylla;

import com.hardysaint.skylla.compat.PlatformCompat;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * SKYLLA's mod identity: the id, the logger and the {@link ResourceLocation} helper every other class
 * uses. These three things are loader-independent, so they live in the shared source set and are the same
 * in all three jars.
 *
 * <p>The loader entrypoints are separate classes — {@code ForgeEntrypoint} for the Forge/NeoForge jars
 * (which carries {@code @Mod}) and {@code SkyllaFabric} for Fabric. Neither is ever compiled into the
 * same jar as the other, because their source roots are exclusive.</p>
 */
public final class Skylla {
    public static final String MOD_ID = "skylla";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private Skylla() {
    }

    /** {@code skylla:<path>}; the only way SKYLLA builds a namespaced id. */
    public static ResourceLocation id(final String path) {
        return PlatformCompat.id(MOD_ID, path);
    }
}
