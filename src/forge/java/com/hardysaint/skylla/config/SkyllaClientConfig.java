package com.hardysaint.skylla.config;

import com.hardysaint.skylla.client.HudLayoutMath;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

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
    private static final ForgeConfigSpec.EnumValue<HudLayoutMath.Skin> HUD_SKIN;
    private static final ForgeConfigSpec.BooleanValue HUD_PROC_FLASHES;
    private static final ForgeConfigSpec.BooleanValue HUD_RARITY_RIMS;
    private static final ForgeConfigSpec.EnumValue<HudLayoutMath.WalletMode> HUD_WALLET;

    private static final ForgeConfigSpec.BooleanValue UI_REDUCED_MOTION;
    private static final ForgeConfigSpec.BooleanValue UI_REMEMBER_CAMERA;
    private static final ForgeConfigSpec.BooleanValue UI_TREE_LABELS;
    private static final ForgeConfigSpec.IntValue UI_MENU_OPACITY;
    private static final ForgeConfigSpec.BooleanValue UI_TRANSPARENT_BACKDROP;
    private static final ForgeConfigSpec.BooleanValue UI_ATMOSPHERE_FX;
    private static final ForgeConfigSpec.BooleanValue UI_TREE_VIGNETTE;

    @Nullable
    private static ModConfig clientConfig;

    /**
     * Immutable read view so hot render paths (e.g. {@code RuneTheme.surfaceAlpha} on every panel bevel)
     * never walk NightConfig maps per primitive. Rebuilt once after load/reload or any local setter.
     */
    private record ReadCache(
            boolean hudEnabled,
            int hudOffsetX,
            int hudOffsetY,
            HudLayoutMath.Anchor hudAnchor,
            HudLayoutMath.Orientation hudOrientation,
            double hudScale,
            boolean hudCompact,
            boolean hudShowReadyCooldowns,
            int hudBackgroundOpacity,
            boolean hudTextShadow,
            boolean hudShowTimers,
            boolean hudShowProgress,
            int hudMaxChips,
            boolean hudShowSurges,
            boolean hudShowCooldowns,
            boolean hudShowStances,
            boolean hudHideInDebug,
            HudLayoutMath.Skin hudSkin,
            boolean hudProcFlashes,
            boolean hudRarityRims,
            HudLayoutMath.WalletMode hudWallet,
            int hudKindMask,
            boolean reducedMotion,
            boolean rememberCamera,
            boolean treeLabels,
            int menuOpacity,
            boolean transparentBackdrop,
            boolean atmosphereFx,
            boolean treeVignette) {
    }

    @Nullable
    private static volatile ReadCache readCache;
    private static volatile boolean readCacheDirty = true;
    private static boolean readCacheLoaded;
    /** 250 ms quiet window coalesces scroll-wheel / drag bursts into a single TOML write. */
    private static final long SAVE_DEBOUNCE_NANOS = 250_000_000L;
    private static volatile boolean savePending;
    private static volatile long saveDeadlineNanos;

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
                .comment("Maximum visible HUD chips (1..16). Additional active statuses collapse into a '+N' overflow chip;"
                        + " holding the HUD Details key temporarily expands overflow.")
                .defineInRange("maxChips", 6, HudLayoutMath.MIN_MAX_CHIPS, HudLayoutMath.MAX_MAX_CHIPS);
        HUD_SKIN = builder
                .comment("HUD chip visual skin: ABYSSAL (obsidian glass + accent bar), PRISM (light underline ribbon),"
                        + " or RELIC (double-beveled frame with keystone gems).")
                .defineEnum("skin", HudLayoutMath.Skin.ABYSSAL);
        HUD_PROC_FLASHES = builder
                .comment("Flash chip rims & a soft rarity-colored bloom when the server confirms a rune proc.")
                .define("procFlashes", true);
        HUD_RARITY_RIMS = builder
                .comment("Tint chip rims by lineage rarity (Relic VI & Transcendent VII get ascended double frames).")
                .define("rarityRims", true);
        HUD_WALLET = builder
                .comment("Coins & Resonance micro-pill beside the HUD: OFF, ON_CHANGE (6s after balance change / hold Details), ALWAYS.")
                .defineEnum("wallet", HudLayoutMath.WalletMode.ON_CHANGE);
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
        invalidateReadCache();
    }

    /** Mod-bus hook for external TOML edits / ConfigFileTypeHandler reloads and initial load. */
    public static void onConfigEvent(final ModConfigEvent event) {
        if (event != null && event.getConfig().getSpec() == CLIENT_SPEC) {
            // Disk state changed underneath us: drop any stale debounced write before rebuilding the read cache.
            savePending = false;
            invalidateReadCache();
        }
    }

    public static void invalidateReadCache() {
        readCacheDirty = true;
    }

    /**
     * Coalesces rapid continuous edits (mouse-wheel steppers, HUD preview drags, nudge buttons) into one
     * TOML write after {@link #SAVE_DEBOUNCE_NANOS} of quiet time. In-memory values &amp; {@link ReadCache}
     * update immediately so the live HUD preview never waits for the disk.
     */
    private static void scheduleSave() {
        invalidateReadCache();
        if (loaded()) {
            savePending = true;
            saveDeadlineNanos = System.nanoTime() + SAVE_DEBOUNCE_NANOS;
        }
    }

    /** Client-tick pump: flushes a quiet debounced preference write at most once per burst. */
    public static void tickPendingSave() {
        if (savePending && System.nanoTime() - saveDeadlineNanos >= 0L) {
            saveIfLoaded();
        }
    }

    /** Forces any pending debounced edit to disk immediately (popover close, menu close, disconnect). */
    public static void flushPendingSave() {
        if (savePending) {
            saveIfLoaded();
        }
    }

    private static boolean loaded() {
        return CLIENT_SPEC.isLoaded();
    }

    private static ReadCache reads() {
        ReadCache cached = readCache;
        boolean loadedNow = CLIENT_SPEC.isLoaded();
        if (cached != null && !readCacheDirty && readCacheLoaded == loadedNow) {
            return cached;
        }
        return rebuildReadCache(loadedNow);
    }

    private static synchronized ReadCache rebuildReadCache(final boolean loadedNow) {
        ReadCache cached = readCache;
        if (cached != null && !readCacheDirty && readCacheLoaded == loadedNow) {
            return cached;
        }
        boolean surges = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_SURGES.get());
        boolean cooldowns = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_COOLDOWNS.get());
        boolean stances = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_STANCES.get());
        ReadCache built = new ReadCache(
                !loadedNow || Boolean.TRUE.equals(HUD_ENABLED.get()),
                loadedNow ? HUD_OFFSET_X.get() : 0,
                loadedNow ? HUD_OFFSET_Y.get() : 0,
                loadedNow ? HUD_ANCHOR.get() : HudLayoutMath.Anchor.BOTTOM_RIGHT,
                loadedNow ? HUD_ORIENTATION.get() : HudLayoutMath.Orientation.VERTICAL,
                HudLayoutMath.snapScale(loadedNow ? HUD_SCALE.get() : 1.0D),
                loadedNow && Boolean.TRUE.equals(HUD_COMPACT.get()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_READY_COOLDOWNS.get()),
                HudLayoutMath.clampHudOpacityPercent(loadedNow ? HUD_BACKGROUND_OPACITY.get() : 88),
                loadedNow && Boolean.TRUE.equals(HUD_TEXT_SHADOW.get()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_TIMERS.get()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_PROGRESS.get()),
                HudLayoutMath.clampMaxChips(loadedNow ? HUD_MAX_CHIPS.get() : 6),
                surges,
                cooldowns,
                stances,
                !loadedNow || Boolean.TRUE.equals(HUD_HIDE_IN_DEBUG.get()),
                loadedNow ? HUD_SKIN.get() : HudLayoutMath.Skin.ABYSSAL,
                !loadedNow || Boolean.TRUE.equals(HUD_PROC_FLASHES.get()),
                !loadedNow || Boolean.TRUE.equals(HUD_RARITY_RIMS.get()),
                loadedNow ? HUD_WALLET.get() : HudLayoutMath.WalletMode.ON_CHANGE,
                HudLayoutMath.kindMask(surges, cooldowns, stances),
                loadedNow && Boolean.TRUE.equals(UI_REDUCED_MOTION.get()),
                !loadedNow || Boolean.TRUE.equals(UI_REMEMBER_CAMERA.get()),
                !loadedNow || Boolean.TRUE.equals(UI_TREE_LABELS.get()),
                HudLayoutMath.clampMenuOpacityPercent(loadedNow ? UI_MENU_OPACITY.get() : 96),
                loadedNow && Boolean.TRUE.equals(UI_TRANSPARENT_BACKDROP.get()),
                !loadedNow || Boolean.TRUE.equals(UI_ATMOSPHERE_FX.get()),
                !loadedNow || Boolean.TRUE.equals(UI_TREE_VIGNETTE.get()));
        readCacheLoaded = loadedNow;
        readCache = built;
        readCacheDirty = false;
        return built;
    }

    private static void saveIfLoaded() {
        invalidateReadCache();
        savePending = false;
        ModConfig cfg = clientConfig;
        if (loaded() && cfg != null && cfg.getConfigData() != null) {
            cfg.save();
        }
    }

    public static boolean hudEnabled() {
        return reads().hudEnabled();
    }

    public static int hudOffsetX() {
        return reads().hudOffsetX();
    }

    public static int hudOffsetY() {
        return reads().hudOffsetY();
    }

    public static HudLayoutMath.Anchor hudAnchor() {
        return reads().hudAnchor();
    }

    public static HudLayoutMath.Orientation hudOrientation() {
        return reads().hudOrientation();
    }

    public static double hudScale() {
        return reads().hudScale();
    }

    public static boolean hudCompact() {
        return reads().hudCompact();
    }

    public static boolean hudShowReadyCooldowns() {
        return reads().hudShowReadyCooldowns();
    }

    public static int hudBackgroundOpacity() {
        return reads().hudBackgroundOpacity();
    }

    public static boolean hudTextShadow() {
        return reads().hudTextShadow();
    }

    public static boolean hudShowTimers() {
        return reads().hudShowTimers();
    }

    public static boolean hudShowProgress() {
        return reads().hudShowProgress();
    }

    public static int hudMaxChips() {
        return reads().hudMaxChips();
    }

    public static boolean hudShowSurges() {
        return reads().hudShowSurges();
    }

    public static boolean hudShowCooldowns() {
        return reads().hudShowCooldowns();
    }

    public static boolean hudShowStances() {
        return reads().hudShowStances();
    }

    public static boolean hudHideInDebug() {
        return reads().hudHideInDebug();
    }

    public static HudLayoutMath.Skin hudSkin() {
        return reads().hudSkin();
    }

    public static boolean hudProcFlashes() {
        return reads().hudProcFlashes();
    }

    public static boolean hudRarityRims() {
        return reads().hudRarityRims();
    }

    public static HudLayoutMath.WalletMode hudWalletMode() {
        return reads().hudWallet();
    }

    /** Bitmask for {@link com.hardysaint.skylla.client.RuneLiveStatus} kind filtering (O(1) memo key). */
    public static int hudKindMask() {
        return reads().hudKindMask();
    }

    public static boolean reducedMotion() {
        return reads().reducedMotion();
    }

    public static boolean rememberCamera() {
        return reads().rememberCamera();
    }

    public static boolean treeLabels() {
        return reads().treeLabels();
    }

    public static int menuOpacity() {
        return reads().menuOpacity();
    }

    public static boolean transparentBackdrop() {
        return reads().transparentBackdrop();
    }

    public static boolean atmosphereFx() {
        return reads().atmosphereFx();
    }

    public static boolean treeVignette() {
        return reads().treeVignette();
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
            double snapped = HudLayoutMath.snapScale(value);
            if (Double.compare(snapped, reads().hudScale()) == 0) {
                return;
            }
            HUD_SCALE.set(snapped);
            scheduleSave();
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
            int clamped = HudLayoutMath.clampHudOpacityPercent(percent);
            if (clamped == reads().hudBackgroundOpacity()) {
                return;
            }
            HUD_BACKGROUND_OPACITY.set(clamped);
            scheduleSave();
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
            int clamped = HudLayoutMath.clampMaxChips(count);
            if (clamped == reads().hudMaxChips()) {
                return;
            }
            HUD_MAX_CHIPS.set(clamped);
            scheduleSave();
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

    public static void cycleHudSkin() {
        if (loaded()) {
            HUD_SKIN.set(hudSkin().next());
            saveIfLoaded();
        }
    }

    public static void setHudSkin(final HudLayoutMath.Skin skin) {
        if (loaded() && skin != null) {
            HUD_SKIN.set(skin);
            saveIfLoaded();
        }
    }

    public static void setHudProcFlashes(final boolean value) {
        if (loaded()) {
            HUD_PROC_FLASHES.set(value);
            saveIfLoaded();
        }
    }

    public static void setHudRarityRims(final boolean value) {
        if (loaded()) {
            HUD_RARITY_RIMS.set(value);
            saveIfLoaded();
        }
    }

    public static void cycleHudWalletMode() {
        if (loaded()) {
            HUD_WALLET.set(hudWalletMode().next());
            saveIfLoaded();
        }
    }

    public static void setHudWalletMode(final HudLayoutMath.WalletMode mode) {
        if (loaded() && mode != null) {
            HUD_WALLET.set(mode);
            saveIfLoaded();
        }
    }

    /** Nudges HUD offset by (dx, dy) GUI pixels, clamped to [-2000, 2000], saved once (no-op drags skip disk writes). */
    public static void nudgeHudOffset(final int dx, final int dy) {
        if (loaded()) {
            ReadCache cur = reads();
            int nx = Math.max(-2000, Math.min(2000, cur.hudOffsetX() + dx));
            int ny = Math.max(-2000, Math.min(2000, cur.hudOffsetY() + dy));
            if (nx == cur.hudOffsetX() && ny == cur.hudOffsetY()) {
                return;
            }
            HUD_OFFSET_X.set(nx);
            HUD_OFFSET_Y.set(ny);
            scheduleSave();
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
            int clamped = HudLayoutMath.clampMenuOpacityPercent(percent);
            if (clamped == reads().menuOpacity()) {
                return;
            }
            UI_MENU_OPACITY.set(clamped);
            scheduleSave();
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
            int nx = Math.max(-2000, Math.min(2000, x));
            int ny = Math.max(-2000, Math.min(2000, y));
            ReadCache cur = reads();
            if (nx == cur.hudOffsetX() && ny == cur.hudOffsetY()) {
                return;
            }
            HUD_OFFSET_X.set(nx);
            HUD_OFFSET_Y.set(ny);
            scheduleSave();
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

    /**
     * 0 = Classic (Abyssal vertical), 1 = Glass (Prism translucent horizontal + shadow),
     * 2 = Minimal (compact active-only), 3 = Ascendant (Relic double-frame, rarity rims, 10 chips, wallet).
     */
    public static void applyHudPreset(final int preset) {
        if (!loaded()) {
            return;
        }
        HUD_ENABLED.set(true);
        HUD_PROC_FLASHES.set(true);
        HUD_RARITY_RIMS.set(true);
        switch (preset) {
            case 1 -> {
                HUD_SKIN.set(HudLayoutMath.Skin.PRISM);
                HUD_COMPACT.set(false);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.HORIZONTAL);
                HUD_BACKGROUND_OPACITY.set(30);
                HUD_TEXT_SHADOW.set(true);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(true);
                HUD_MAX_CHIPS.set(8);
                HUD_WALLET.set(HudLayoutMath.WalletMode.ON_CHANGE);
            }
            case 2 -> {
                HUD_SKIN.set(HudLayoutMath.Skin.PRISM);
                HUD_COMPACT.set(true);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
                HUD_BACKGROUND_OPACITY.set(35);
                HUD_TEXT_SHADOW.set(true);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(false);
                HUD_MAX_CHIPS.set(6);
                HUD_WALLET.set(HudLayoutMath.WalletMode.OFF);
            }
            case 3 -> {
                HUD_SKIN.set(HudLayoutMath.Skin.RELIC);
                HUD_COMPACT.set(false);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
                HUD_BACKGROUND_OPACITY.set(78);
                HUD_TEXT_SHADOW.set(true);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(true);
                HUD_MAX_CHIPS.set(10);
                HUD_WALLET.set(HudLayoutMath.WalletMode.ALWAYS);
            }
            default -> {
                HUD_SKIN.set(HudLayoutMath.Skin.ABYSSAL);
                HUD_COMPACT.set(false);
                HUD_ORIENTATION.set(HudLayoutMath.Orientation.VERTICAL);
                HUD_BACKGROUND_OPACITY.set(88);
                HUD_TEXT_SHADOW.set(false);
                HUD_SHOW_TIMERS.set(true);
                HUD_SHOW_PROGRESS.set(true);
                HUD_SHOW_READY_COOLDOWNS.set(true);
                HUD_MAX_CHIPS.set(6);
                HUD_WALLET.set(HudLayoutMath.WalletMode.ON_CHANGE);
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
        HUD_MAX_CHIPS.set(6);
        HUD_SKIN.set(HudLayoutMath.Skin.ABYSSAL);
        HUD_PROC_FLASHES.set(true);
        HUD_RARITY_RIMS.set(true);
        HUD_WALLET.set(HudLayoutMath.WalletMode.ON_CHANGE);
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
