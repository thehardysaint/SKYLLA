package com.hardysaint.skylla.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Local client preferences (HUD visibility & position). Loaded safely on both dists but only registered
 * as {@link ModConfig.Type#CLIENT}; defaults are returned before the spec has loaded.
 */
public final class SkyllaClientConfig {
    public static final ForgeConfigSpec CLIENT_SPEC;

    private static final ForgeConfigSpec.BooleanValue HUD_ENABLED;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_X;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_Y;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("In-game SKYLLA ability status HUD (Aegis cooldown & Bloodrush surge timer)").push("hud");
        HUD_ENABLED = builder
                .comment("Show compact active-rune status indicators above the right side of the hotbar.")
                .define("enabled", true);
        HUD_OFFSET_X = builder
                .comment("Horizontal HUD offset in GUI pixels from the default bottom-right anchor.")
                .defineInRange("offsetX", 0, -2000, 2000);
        HUD_OFFSET_Y = builder
                .comment("Vertical HUD offset in GUI pixels from the default bottom-right anchor.")
                .defineInRange("offsetY", 0, -2000, 2000);
        builder.pop();
        CLIENT_SPEC = builder.build();
    }

    private SkyllaClientConfig() {
    }

    @SuppressWarnings("removal")
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, "skylla-client.toml");
    }

    public static boolean hudEnabled() {
        return !CLIENT_SPEC.isLoaded() || Boolean.TRUE.equals(HUD_ENABLED.get());
    }

    public static int hudOffsetX() {
        return CLIENT_SPEC.isLoaded() ? HUD_OFFSET_X.get() : 0;
    }

    public static int hudOffsetY() {
        return CLIENT_SPEC.isLoaded() ? HUD_OFFSET_Y.get() : 0;
    }
}
