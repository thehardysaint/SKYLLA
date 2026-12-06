package com.hardysaint.skylla.config;

import com.hardysaint.skylla.client.HudLayoutMath;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

import javax.annotation.Nullable;

/**
 * Local client preferences (HUD placement/scale & constellation UI accessibility).
 * Registered once as {@link ModConfig.Type#CLIENT} in {@code config/skylla-client.toml}; safe defaults
 * are returned before the spec has loaded, and in-menu settings persist immediately via {@link ModConfig#save()}.
 */
public final class SkyllaClientConfig {
    public static final ForgeConfigSpec CLIENT_SPEC;

    private static final ForgeConfigSpec.BooleanValue HUD_ENABLED;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_X;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_Y;
    private static final ForgeConfigSpec.EnumValue<HudLayoutMath.Anchor> HUD_ANCHOR;
    private static final ForgeConfigSpec.DoubleValue HUD_SCALE;
    private static final ForgeConfigSpec.BooleanValue HUD_COMPACT;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_READY_AEGIS;
    private static final ForgeConfigSpec.BooleanValue UI_REDUCED_MOTION;
    private static final ForgeConfigSpec.BooleanValue UI_REMEMBER_CAMERA;
    private static final ForgeConfigSpec.BooleanValue UI_TREE_LABELS;

    @Nullable
    private static ModConfig clientConfig;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("In-game SKYLLA ability status HUD (Aegis cooldown & Bloodrush surge timer)").push("hud");
        HUD_ENABLED = builder
                .comment("Show compact active-rune status indicators while playing.")
                .define("enabled", true);
        HUD_ANCHOR = builder
                .comment("Screen corner the ability status chips anchor to.")
                .defineEnum("anchor", HudLayoutMath.Anchor.BOTTOM_RIGHT);
        HUD_SCALE = builder
                .comment("HUD chip scale (snapped to 0.25 steps for crisp borders).")
                .defineInRange("scale", 1.0D, HudLayoutMath.MIN_SCALE, HudLayoutMath.MAX_SCALE);
        HUD_COMPACT = builder
                .comment("Compact mode: icon-only square chips with timer overlay (less screen space).")
                .define("compact", false);
        HUD_SHOW_READY_AEGIS = builder
                .comment("Keep the Aegis chip visible when off cooldown ('Ready'). If false, only show during cooldown.")
                .define("showReadyAegis", true);
        HUD_OFFSET_X = builder
                .comment("Horizontal HUD offset in GUI pixels from the chosen anchor.")
                .defineInRange("offsetX", 0, -2000, 2000);
        HUD_OFFSET_Y = builder
                .comment("Vertical HUD offset in GUI pixels from the chosen anchor.")
                .defineInRange("offsetY", 0, -2000, 2000);
        builder.pop();

        builder.comment("Constellation Rune Menu preferences & accessibility").push("ui");
        UI_REDUCED_MOTION = builder
                .comment("Reduced motion: disables camera inertia, pulsing glows, and energy-flow particles.")
                .define("reducedMotion", false);
        UI_REMEMBER_CAMERA = builder
                .comment("Remember skill-tree pan & zoom between menu openings (until you disconnect).")
                .define("rememberCamera", true);
        UI_TREE_LABELS = builder
                .comment("Draw discovered rune names beneath skill-tree nodes when zoomed in.")
                .define("treeLabels", true);
        builder.pop();
        CLIENT_SPEC = builder.build();
    }

    private SkyllaClientConfig() {
    }

    public static synchronized void register() {
        if (clientConfig == null) {
            clientConfig = new ModConfig(
                    ModConfig.Type.CLIENT,
                    CLIENT_SPEC,
                    ModLoadingContext.get().getActiveContainer(),
                    "skylla-client.toml");
        }
    }

    private static boolean loaded() {
        return CLIENT_SPEC.isLoaded();
    }

    private static void saveIfLoaded() {
        ModConfig cfg = clientConfig;
        if (loaded() && cfg != null && cfg.getConfigData() != null) {
            cfg.save();
        }
    }

    public static boolean hudEnabled() {
        return !loaded() || Boolean.TRUE.equals(HUD_ENABLED.get());
    }

    public static int hudOffsetX() {
        return loaded() ? HUD_OFFSET_X.get() : 0;
    }

    public static int hudOffsetY() {
        return loaded() ? HUD_OFFSET_Y.get() : 0;
    }

    public static HudLayoutMath.Anchor hudAnchor() {
        return loaded() ? HUD_ANCHOR.get() : HudLayoutMath.Anchor.BOTTOM_RIGHT;
    }

    public static double hudScale() {
        return HudLayoutMath.snapScale(loaded() ? HUD_SCALE.get() : 1.0D);
    }

    public static boolean hudCompact() {
        return loaded() && Boolean.TRUE.equals(HUD_COMPACT.get());
    }

    public static boolean hudShowReadyAegis() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_READY_AEGIS.get());
    }

    public static boolean reducedMotion() {
        return loaded() && Boolean.TRUE.equals(UI_REDUCED_MOTION.get());
    }

    public static boolean rememberCamera() {
        return !loaded() || Boolean.TRUE.equals(UI_REMEMBER_CAMERA.get());
    }

    public static boolean treeLabels() {
        return !loaded() || Boolean.TRUE.equals(UI_TREE_LABELS.get());
    }

    public static void setHudEnabled(final boolean value) {
        if (loaded()) {
            HUD_ENABLED.set(value);
            saveIfLoaded();
        }
    }

    public static void cycleHudAnchor() {
        if (loaded()) {
            HUD_ANCHOR.set(hudAnchor().next());
            saveIfLoaded();
        }
    }

    public static void setHudScale(final double value) {
        if (loaded()) {
            HUD_SCALE.set(HudLayoutMath.snapScale(value));
            saveIfLoaded();
        }
    }

    public static void setHudCompact(final boolean value) {
        if (loaded()) {
            HUD_COMPACT.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudShowReadyAegis(final boolean value) {
        if (loaded()) {
            HUD_SHOW_READY_AEGIS.set(value);
            saveIfLoaded();
        }
    }

    public static void setReducedMotion(final boolean value) {
        if (loaded()) {
            UI_REDUCED_MOTION.set(value);
            saveIfLoaded();
        }
    }

    public static void setRememberCamera(final boolean value) {
        if (loaded()) {
            UI_REMEMBER_CAMERA.set(value);
            saveIfLoaded();
        }
    }

    public static void setTreeLabels(final boolean value) {
        if (loaded()) {
            UI_TREE_LABELS.set(value);
            saveIfLoaded();
        }
    }

    public static void resetHudPosition() {
        if (loaded()) {
            HUD_OFFSET_X.set(0);
            HUD_OFFSET_Y.set(0);
            saveIfLoaded();
        }
    }
}
