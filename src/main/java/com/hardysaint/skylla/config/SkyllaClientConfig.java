package com.hardysaint.skylla.config;

import com.hardysaint.skylla.client.HudLayoutMath;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ModConfig;

import javax.annotation.Nullable;

/**
 * Local client preferences (HUD placement/scale/opacity/filters &amp; constellation UI transparency,
 * atmosphere &amp; accessibility). Registered once as {@link ModConfig.Type#CLIENT} in
 * {@code config/skylla-client.toml}; safe defaults are returned before the spec has loaded, and
 * in-menu settings persist immediately via {@link ModConfig#save()}.
 *
 * <p>v0.2.3 adds transparent HUD/menu opacity controls, horizontal &amp; minimal HUD layouts, overflow
 * count, per-kind filters, text shadows, F3 hiding, live world backdrop, and atmosphere toggles.
 * Existing v0.2.2 TOML files load unchanged — new keys are inserted with their defaults.</p>
 */
public final class SkyllaClientConfig {
    public static final ForgeConfigSpec CLIENT_SPEC;

    private static final ForgeConfigSpec.BooleanValue HUD_ENABLED;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_X;
    private static final ForgeConfigSpec.IntValue HUD_OFFSET_Y;
    private static final ForgeConfigSpec.EnumValue<HudLayoutMath.Anchor> HUD_ANCHOR;
    private static final ForgeConfigSpec.EnumValue<HudLayoutMath.Orientation> HUD_ORIENTATION;
    private static final ForgeConfigSpec.DoubleValue HUD_SCALE;
    private static final ForgeConfigSpec.BooleanValue HUD_COMPACT;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_READY_COOLDOWNS;
    private static final ForgeConfigSpec.IntValue HUD_BACKGROUND_OPACITY;
    private static final ForgeConfigSpec.BooleanValue HUD_TEXT_SHADOW;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_TIMERS;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_PROGRESS;
    private static final ForgeConfigSpec.IntValue HUD_MAX_CHIPS;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_SURGES;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_COOLDOWNS;
    private static final ForgeConfigSpec.BooleanValue HUD_SHOW_STANCES;
    private static final ForgeConfigSpec.BooleanValue HUD_HIDE_IN_DEBUG;

    private static final ForgeConfigSpec.BooleanValue UI_REDUCED_MOTION;
    private static final ForgeConfigSpec.BooleanValue UI_REMEMBER_CAMERA;
    private static final ForgeConfigSpec.BooleanValue UI_TREE_LABELS;
    private static final ForgeConfigSpec.IntValue UI_MENU_OPACITY;
    private static final ForgeConfigSpec.BooleanValue UI_TRANSPARENT_BACKDROP;
    private static final ForgeConfigSpec.BooleanValue UI_ATMOSPHERE_FX;
    private static final ForgeConfigSpec.BooleanValue UI_TREE_VIGNETTE;

    @Nullable
    private static ModConfig clientConfig;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("In-game SKYLLA ability status HUD (family cooldowns, timed surges, and rage stance)").push("hud");
        HUD_ENABLED = builder
                .comment("Show compact active-rune status indicators while playing.")
                .define("enabled", true);
        HUD_ANCHOR = builder
                .comment("Screen corner the ability status chips anchor to.")
                .defineEnum("anchor", HudLayoutMath.Anchor.BOTTOM_RIGHT);
        HUD_ORIENTATION = builder
                .comment("Chip flow direction: VERTICAL stack or HORIZONTAL row (full-width chips only; compact chips stay stacked).")
                .defineEnum("orientation", HudLayoutMath.Orientation.VERTICAL);
        HUD_SCALE = builder
                .comment("HUD chip scale (snapped to 0.25 steps for crisp borders).")
                .defineInRange("scale", 1.0D, HudLayoutMath.MIN_SCALE, HudLayoutMath.MAX_SCALE);
        HUD_COMPACT = builder
                .comment("Compact mode: icon-only square chips with radial sweep & timer overlay.")
                .define("compact", false);
        HUD_SHOW_READY_COOLDOWNS = builder
                .comment("Keep ready cooldown chips (Aegis, Undying, Tempest, etc.) visible when off cooldown. If false, only show during cooldown.")
                .define("showReadyCooldowns", true);
        HUD_BACKGROUND_OPACITY = builder
                .comment("HUD chip background/border opacity percent (0 = chromeless floating icons & text, 100 = solid).")
                .defineInRange("backgroundOpacity", 88,
                        HudLayoutMath.MIN_HUD_OPACITY_PERCENT, HudLayoutMath.MAX_HUD_OPACITY_PERCENT);
        HUD_TEXT_SHADOW = builder
                .comment("Draw a drop shadow behind HUD timer text (recommended with low background opacity or bright terrain).")
                .define("textShadow", false);
        HUD_SHOW_TIMERS = builder
                .comment("Show numeric countdown / Ready / Rage text. When off, full chips collapse to icon + progress bar.")
                .define("showTimers", true);
        HUD_SHOW_PROGRESS = builder
                .comment("Show linear progress bars (full chips) / radial sweep rings (compact chips).")
                .define("showProgress", true);
        HUD_MAX_CHIPS = builder
                .comment("Maximum visible HUD chips (1..8). Additional active statuses collapse into a '+N' overflow chip.")
                .defineInRange("maxChips", 4, HudLayoutMath.MIN_MAX_CHIPS, HudLayoutMath.MAX_MAX_CHIPS);
        HUD_SHOW_SURGES = builder
                .comment("Show timed surge chips (Bloodrush, Reaper, Tailwind, Frenzy).")
                .define("showSurges", true);
        HUD_SHOW_COOLDOWNS = builder
                .comment("Show family cooldown chips (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy).")
                .define("showCooldowns", true);
        HUD_SHOW_STANCES = builder
                .comment("Show Berserker rage stance chip while at/below its health threshold.")
                .define("showStances", true);
        HUD_HIDE_IN_DEBUG = builder
                .comment("Hide the SKYLLA HUD while the F3 debug overlay is open (prevents top-left text collisions).")
                .define("hideInDebug", true);
        HUD_OFFSET_X = builder
                .comment("Horizontal HUD offset in GUI pixels from the chosen anchor.")
                .defineInRange("offsetX", 0, -2000, 2000);
        HUD_OFFSET_Y = builder
                .comment("Vertical HUD offset in GUI pixels from the chosen anchor.")
                .defineInRange("offsetY", 0, -2000, 2000);
        builder.pop();

        builder.comment("Constellation Rune Menu preferences, transparency & accessibility").push("ui");
        UI_MENU_OPACITY = builder
                .comment("Rune Menu panel/shell opacity percent (35..100). Text and icons stay fully legible at any setting.")
                .defineInRange("menuOpacity", 96,
                        HudLayoutMath.MIN_MENU_OPACITY_PERCENT, HudLayoutMath.MAX_MENU_OPACITY_PERCENT);
        UI_TRANSPARENT_BACKDROP = builder
                .comment("Show the live game world (with vanilla dimming) behind the Rune Menu instead of the deep-space void gradient.")
                .define("transparentBackdrop", false);
        UI_ATMOSPHERE_FX = builder
                .comment("Render constellation nebula veils, parallax dust/comets, Nexus pulse waves, and Mythical coronae (disable on low-end GPUs).")
                .define("atmosphereFx", true);
        UI_TREE_VIGNETTE = builder
                .comment("Draw the soft cinematic edge vignette over the constellation canvas.")
                .define("treeVignette", true);
        UI_REDUCED_MOTION = builder
                .comment("Reduced motion: freezes ambient drift/pulsing/comets and snaps camera, springs & scrolls instantly.")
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

    public static synchronized void register(final ModContainer container) {
        if (clientConfig == null) {
            clientConfig = new ModConfig(
                    ModConfig.Type.CLIENT, CLIENT_SPEC, container, "skylla-client.toml");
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

    public static HudLayoutMath.Orientation hudOrientation() {
        return loaded() ? HUD_ORIENTATION.get() : HudLayoutMath.Orientation.VERTICAL;
    }

    public static double hudScale() {
        return HudLayoutMath.snapScale(loaded() ? HUD_SCALE.get() : 1.0D);
    }

    public static boolean hudCompact() {
        return loaded() && Boolean.TRUE.equals(HUD_COMPACT.get());
    }

    public static boolean hudShowReadyCooldowns() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_READY_COOLDOWNS.get());
    }

    public static int hudBackgroundOpacity() {
        return HudLayoutMath.clampHudOpacityPercent(loaded() ? HUD_BACKGROUND_OPACITY.get() : 88);
    }

    public static boolean hudTextShadow() {
        return loaded() && Boolean.TRUE.equals(HUD_TEXT_SHADOW.get());
    }

    public static boolean hudShowTimers() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_TIMERS.get());
    }

    public static boolean hudShowProgress() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_PROGRESS.get());
    }

    public static int hudMaxChips() {
        return HudLayoutMath.clampMaxChips(loaded() ? HUD_MAX_CHIPS.get() : 4);
    }

    public static boolean hudShowSurges() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_SURGES.get());
    }

    public static boolean hudShowCooldowns() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_COOLDOWNS.get());
    }

    public static boolean hudShowStances() {
        return !loaded() || Boolean.TRUE.equals(HUD_SHOW_STANCES.get());
    }

    public static boolean hudHideInDebug() {
        return !loaded() || Boolean.TRUE.equals(HUD_HIDE_IN_DEBUG.get());
    }

    /** Bitmask for {@link com.hardysaint.skylla.client.RuneLiveStatus} kind filtering (O(1) memo key). */
    public static int hudKindMask() {
        return (hudShowSurges() ? 1 : 0) | (hudShowCooldowns() ? 2 : 0) | (hudShowStances() ? 4 : 0);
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

    public static int menuOpacity() {
        return HudLayoutMath.clampMenuOpacityPercent(loaded() ? UI_MENU_OPACITY.get() : 96);
    }

    public static boolean transparentBackdrop() {
        return loaded() && Boolean.TRUE.equals(UI_TRANSPARENT_BACKDROP.get());
    }

    public static boolean atmosphereFx() {
        return !loaded() || Boolean.TRUE.equals(UI_ATMOSPHERE_FX.get());
    }

    public static boolean treeVignette() {
        return !loaded() || Boolean.TRUE.equals(UI_TREE_VIGNETTE.get());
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

    public static void cycleHudOrientation() {
        if (loaded()) {
            HUD_ORIENTATION.set(hudOrientation().next());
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

    public static void setHudShowReadyCooldowns(final boolean value) {
        if (loaded()) {
            HUD_SHOW_READY_COOLDOWNS.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudBackgroundOpacity(final int percent) {
        if (loaded()) {
            HUD_BACKGROUND_OPACITY.set(HudLayoutMath.clampHudOpacityPercent(percent));
            saveIfLoaded();
        }
    }

    public static void setHudTextShadow(final boolean value) {
        if (loaded()) {
            HUD_TEXT_SHADOW.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudShowTimers(final boolean value) {
        if (loaded()) {
            HUD_SHOW_TIMERS.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudShowProgress(final boolean value) {
        if (loaded()) {
            HUD_SHOW_PROGRESS.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudMaxChips(final int count) {
        if (loaded()) {
            HUD_MAX_CHIPS.set(HudLayoutMath.clampMaxChips(count));
            saveIfLoaded();
        }
    }

    public static void setHudShowSurges(final boolean value) {
        if (loaded()) {
            HUD_SHOW_SURGES.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudShowCooldowns(final boolean value) {
        if (loaded()) {
            HUD_SHOW_COOLDOWNS.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudShowStances(final boolean value) {
        if (loaded()) {
            HUD_SHOW_STANCES.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudHideInDebug(final boolean value) {
        if (loaded()) {
            HUD_HIDE_IN_DEBUG.set(value);
            saveIfLoaded();
        }
    }

    /** Nudges HUD offset by (dx, dy) GUI pixels, clamped to [-2000, 2000], saved once. */
    public static void nudgeHudOffset(final int dx, final int dy) {
        if (loaded()) {
            HUD_OFFSET_X.set(Math.max(-2000, Math.min(2000, hudOffsetX() + dx)));
            HUD_OFFSET_Y.set(Math.max(-2000, Math.min(2000, hudOffsetY() + dy)));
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

    public static void setMenuOpacity(final int percent) {
        if (loaded()) {
            UI_MENU_OPACITY.set(HudLayoutMath.clampMenuOpacityPercent(percent));
            saveIfLoaded();
        }
    }

    public static void setTransparentBackdrop(final boolean value) {
        if (loaded()) {
            UI_TRANSPARENT_BACKDROP.set(value);
            saveIfLoaded();
        }
    }

    public static void setAtmosphereFx(final boolean value) {
        if (loaded()) {
            UI_ATMOSPHERE_FX.set(value);
            saveIfLoaded();
        }
    }

    public static void setTreeVignette(final boolean value) {
        if (loaded()) {
            UI_TREE_VIGNETTE.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudOffset(final int x, final int y) {
        if (loaded()) {
            HUD_OFFSET_X.set(Math.max(-2000, Math.min(2000, x)));
            HUD_OFFSET_Y.set(Math.max(-2000, Math.min(2000, y)));
            saveIfLoaded();
        }
    }

    public static void setHudOrientation(final HudLayoutMath.Orientation orientation) {
        if (loaded() && orientation != null) {
            HUD_ORIENTATION.set(orientation);
            saveIfLoaded();
        }
    }

    public static void resetHudPosition() {
        setHudOffset(0, 0);
    }

    /** 0 = Classic (opaque vertical), 1 = Glass (translucent horizontal + shadow), 2 = Minimal (compact, active-only). */
    public static void applyHudPreset(final int preset) {
        if (!loaded()) {
            return;
        }
        HUD_ENABLED.set(true);
        switch (preset) {
            case 1 -> {
                HUD_COMPACT.set(false);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.HORIZONTAL);
                HUD_BACKGROUND_OPACITY.set(28);
                HUD_TEXT_SHADOW.set(true);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(true);
                HUD_MAX_CHIPS.set(5);
            }
            case 2 -> {
                HUD_COMPACT.set(true);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
                HUD_BACKGROUND_OPACITY.set(35);
                HUD_TEXT_SHADOW.set(true);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(false);
                HUD_MAX_CHIPS.set(4);
            }
            default -> {
                HUD_COMPACT.set(false);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
                HUD_BACKGROUND_OPACITY.set(88);
                HUD_TEXT_SHADOW.set(false);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(true);
                HUD_MAX_CHIPS.set(4);
            }
        }
        HUD_SHOW_SURGES.set(true);
        HUD_SHOW_COOLDOWNS.set(true);
        HUD_SHOW_STANCES.set(true);
        saveIfLoaded();
    }

    /** 0 = Solid (opaque void backdrop), 1 = Glass (62% panels + live world), 2 = Lite (low-GPU, no FX/vignette). */
    public static void applyInterfacePreset(final int preset) {
        if (!loaded()) {
            return;
        }
        switch (preset) {
            case 1 -> {
                UI_MENU_OPACITY.set(62);
                UI_TRANSPARENT_BACKDROP.set(true);
                UI_ATMOSPHERE_FX.set(true);
                UI_TREE_VIGNETTE.set(true);
            }
            case 2 -> {
                UI_MENU_OPACITY.set(92);
                UI_TRANSPARENT_BACKDROP.set(false);
                UI_ATMOSPHERE_FX.set(false);
                UI_TREE_VIGNETTE.set(false);
            }
            default -> {
                UI_MENU_OPACITY.set(96);
                UI_TRANSPARENT_BACKDROP.set(false);
                UI_ATMOSPHERE_FX.set(true);
                UI_TREE_VIGNETTE.set(true);
            }
        }
        saveIfLoaded();
    }

    /** Restores every HUD & Interface preference to factory defaults in one TOML write. */
    public static void resetAllPreferences() {
        if (!loaded()) {
            return;
        }
        HUD_ENABLED.set(true);
        HUD_ANCHOR.set(HudLayoutMath.Anchor.BOTTOM_RIGHT);
        HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
        HUD_SCALE.set(1.0D);
        HUD_COMPACT.set(false);
        HUD_SHOW_READY_COOLDOWNS.set(true);
        HUD_BACKGROUND_OPACITY.set(88);
        HUD_TEXT_SHADOW.set(false);
        HUD_SHOW_TIMERS.set(true);
        HUD_SHOW_PROGRESS.set(true);
        HUD_MAX_CHIPS.set(4);
        HUD_SHOW_SURGES.set(true);
        HUD_SHOW_COOLDOWNS.set(true);
        HUD_SHOW_STANCES.set(true);
        HUD_HIDE_IN_DEBUG.set(true);
        HUD_OFFSET_X.set(0);
        HUD_OFFSET_Y.set(0);
        UI_MENU_OPACITY.set(96);
        UI_TRANSPARENT_BACKDROP.set(false);
        UI_ATMOSPHERE_FX.set(true);
        UI_TREE_VIGNETTE.set(true);
        UI_REDUCED_MOTION.set(false);
        UI_REMEMBER_CAMERA.set(true);
        UI_TREE_LABELS.set(true);
        saveIfLoaded();
    }
}
