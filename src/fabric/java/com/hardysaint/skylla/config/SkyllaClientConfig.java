package com.hardysaint.skylla.config;

import com.hardysaint.skylla.client.HudLayoutMath;

import javax.annotation.Nullable;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Local client preferences (HUD placement/scale/opacity/filters &amp; constellation UI transparency,
 * atmosphere &amp; accessibility). Fabric implementation: same static API and same TOML keys as the
 * Forge version, persisted directly to {@code config/skylla-client.toml}. Safe defaults are returned
 * before the file has loaded.
 *
 * <p>v0.2.3 adds transparent HUD/menu opacity controls, horizontal &amp; minimal HUD layouts, overflow
 * count, per-kind filters, text shadows, F3 hiding, live world backdrop, and atmosphere toggles.
 * Existing v0.2.2 TOML files load unchanged — new keys are inserted with their defaults.</p>
 */
public final class SkyllaClientConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("skylla");

    /** Same keys and defaults as the Forge config spec, so an existing TOML keeps working. */
    private static final Map<String, Object> DEFAULTS = new LinkedHashMap<>();

    private static volatile Map<String, Object> values = Map.of();
    private static volatile boolean loaded;

    static {
        DEFAULTS.put("hud_enabled", true);
        DEFAULTS.put("hud_offset_x", 0, -2000, 2000);
        DEFAULTS.put("hud_offset_y", 0, -2000, 2000);
        DEFAULTS.put("hud_anchor", HudLayoutMath.Anchor.BOTTOM_RIGHT);
        DEFAULTS.put("hud_orientation", HudLayoutMath.Orientation.VERTICAL);
        DEFAULTS.put("hud_scale", 1.0D, HudLayoutMath.MIN_SCALE, HudLayoutMath.MAX_SCALE);
        DEFAULTS.put("hud_compact", false);
        DEFAULTS.put("hud_show_ready_cooldowns", true);
        DEFAULTS.put("hud_background_opacity", 88,
                        HudLayoutMath.MIN_HUD_OPACITY_PERCENT, HudLayoutMath.MAX_HUD_OPACITY_PERCENT);
        DEFAULTS.put("hud_text_shadow", false);
        DEFAULTS.put("hud_show_timers", true);
        DEFAULTS.put("hud_show_progress", true);
        DEFAULTS.put("hud_max_chips", 6, HudLayoutMath.MIN_MAX_CHIPS, HudLayoutMath.MAX_MAX_CHIPS);
        DEFAULTS.put("hud_show_surges", true);
        DEFAULTS.put("hud_show_cooldowns", true);
        DEFAULTS.put("hud_show_stances", true);
        DEFAULTS.put("hud_hide_in_debug", true);
        DEFAULTS.put("hud_skin", HudLayoutMath.Skin.ABYSSAL);
        DEFAULTS.put("hud_proc_flashes", true);
        DEFAULTS.put("hud_rarity_rims", true);
        DEFAULTS.put("hud_wallet", HudLayoutMath.WalletMode.ON_CHANGE);
        DEFAULTS.put("ui_reduced_motion", false);
        DEFAULTS.put("ui_remember_camera", true);
        DEFAULTS.put("ui_tree_labels", true);
        DEFAULTS.put("ui_menu_opacity", 96,
                        HudLayoutMath.MIN_MENU_OPACITY_PERCENT, HudLayoutMath.MAX_MENU_OPACITY_PERCENT);
        DEFAULTS.put("ui_transparent_backdrop", false);
        DEFAULTS.put("ui_atmosphere_fx", true);
        DEFAULTS.put("ui_tree_vignette", true);
    }

    /** Reads config/skylla-client.toml into the value map; absent keys keep their documented default. */
    public static synchronized void register() {
        Path file = configFile();
        Map<String, Object> parsed = new LinkedHashMap<>();
        try {
            if (Files.exists(file)) {
                for (String rawLine : Files.readAllLines(file)) {
                    String line = rawLine.strip();
                    int eq = line.indexOf('=');
                    if (eq <= 0 || line.startsWith("#") || line.startsWith("[")) {
                        continue;
                    }
                    parsed.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
                }
            }
        } catch (IOException ex) {
            LOGGER.warn("Could not read {}; using defaults: {}", file, ex.getMessage());
        }
        values = Map.copyOf(new LinkedHashMap<>(DEFAULTS) {{
            putAll(parsed);
        }});
        loaded = true;
        invalidateReadCache();
    }

    /** Re-reads the file after an external edit, discarding any pending write. */
    public static synchronized void reload() {
        savePending = false;
        String previous = String.valueOf(values);
        register();
        if (!previous.equals(String.valueOf(values))) {
            LOGGER.debug("SKYLLA client preferences reloaded from disk");
        }
    }

    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("skylla-client.toml");
    }

    private static void put(final String key, final Object value) {
        Map<String, Object> mutable = new LinkedHashMap<>(values.isEmpty() ? DEFAULTS : values);
        if (java.util.Objects.equals(mutable.get(key), value)) {
            return;
        }
        mutable.put(key, value);
        values = Map.copyOf(mutable);
        markDirty();
    }

    /**
     * Marks a debounced write as pending and drops the read cache so the next getter rebuilds from the new
     * values. The write itself happens from the client tick pump, which coalesces scroll-wheel bursts.
     */
    private static void markDirty() {
        invalidateReadCache();
        if (loaded) {
            savePending = true;
            saveDeadlineNanos = System.nanoTime() + SAVE_DEBOUNCE_NANOS;
        }
    }

    /** Writes pending values to disk. Called from the client tick pump and on menu close. */
    private static void saveIfLoaded() {
        invalidateReadCache();
        savePending = false;
        if (!loaded) {
            return;
        }
        Path file = configFile();
        StringBuilder sb = new StringBuilder("# SKYLLA client preferences (Fabric)\n");
        values.forEach((k, v) -> sb.append(k).append(" = ").append(v).append('\n'));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString());
        } catch (IOException ex) {
            LOGGER.warn("Could not write {}: {}", file, ex.getMessage());
        }
    }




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


    private SkyllaClientConfig() {
    }



    public static void invalidateReadCache() {
        readCacheDirty = true;
    }

    /**
     * Coalesces rapid continuous edits (mouse-wheel steppers, HUD preview drags, nudge buttons) into one
     * TOML write after {@link #SAVE_DEBOUNCE_NANOS} of quiet time. In-memory values &amp; {@link ReadCache}
     * update immediately so the live HUD preview never waits for the disk.
     */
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
        return loaded;
    }

    private static ReadCache reads() {
        ReadCache cached = readCache;
        boolean loadedNow = loaded;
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
        boolean surges = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_SURGES());
        boolean cooldowns = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_COOLDOWNS());
        boolean stances = !loadedNow || Boolean.TRUE.equals(HUD_SHOW_STANCES());
        ReadCache built = new ReadCache(
                !loadedNow || Boolean.TRUE.equals(HUD_ENABLED()),
                loadedNow ? HUD_OFFSET_X() : 0,
                loadedNow ? HUD_OFFSET_Y() : 0,
                loadedNow ? HUD_ANCHOR() : HudLayoutMath.Anchor.BOTTOM_RIGHT,
                loadedNow ? HUD_ORIENTATION() : HudLayoutMath.Orientation.VERTICAL,
                HudLayoutMath.snapScale(loadedNow ? HUD_SCALE() : 1.0D),
                loadedNow && Boolean.TRUE.equals(HUD_COMPACT()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_READY_COOLDOWNS()),
                HudLayoutMath.clampHudOpacityPercent(loadedNow ? HUD_BACKGROUND_OPACITY() : 88),
                loadedNow && Boolean.TRUE.equals(HUD_TEXT_SHADOW()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_TIMERS()),
                !loadedNow || Boolean.TRUE.equals(HUD_SHOW_PROGRESS()),
                HudLayoutMath.clampMaxChips(loadedNow ? HUD_MAX_CHIPS() : 6),
                surges,
                cooldowns,
                stances,
                !loadedNow || Boolean.TRUE.equals(HUD_HIDE_IN_DEBUG()),
                loadedNow ? HUD_SKIN() : HudLayoutMath.Skin.ABYSSAL,
                !loadedNow || Boolean.TRUE.equals(HUD_PROC_FLASHES()),
                !loadedNow || Boolean.TRUE.equals(HUD_RARITY_RIMS()),
                loadedNow ? HUD_WALLET() : HudLayoutMath.WalletMode.ON_CHANGE,
                HudLayoutMath.kindMask(surges, cooldowns, stances),
                loadedNow && Boolean.TRUE.equals(UI_REDUCED_MOTION()),
                !loadedNow || Boolean.TRUE.equals(UI_REMEMBER_CAMERA()),
                !loadedNow || Boolean.TRUE.equals(UI_TREE_LABELS()),
                HudLayoutMath.clampMenuOpacityPercent(loadedNow ? UI_MENU_OPACITY() : 96),
                loadedNow && Boolean.TRUE.equals(UI_TRANSPARENT_BACKDROP()),
                !loadedNow || Boolean.TRUE.equals(UI_ATMOSPHERE_FX()),
                !loadedNow || Boolean.TRUE.equals(UI_TREE_VIGNETTE()));
        readCacheLoaded = loadedNow;
        readCache = built;
        readCacheDirty = false;
        return built;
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
            put("hud_enabled", value);
            saveIfLoaded();
        }
    }

    public static void cycleHudAnchor() {
        if (loaded()) {
            put("hud_anchor", hudAnchor().next());
            saveIfLoaded();
        }
    }

    public static void cycleHudOrientation() {
        if (loaded()) {
            put("hud_orientation", hudOrientation().next());
            saveIfLoaded();
        }
    }

    public static void setHudScale(final double value) {
        if (loaded()) {
            double snapped = HudLayoutMath.snapScale(value);
            if (Double.compare(snapped, reads().hudScale()) == 0) {
                return;
            }
            put("hud_scale", snapped);
            markDirty();
        }
    }

    public static void setHudCompact(final boolean value) {
        if (loaded()) {
            put("hud_compact", value);
            saveIfLoaded();
        }
    }

    public static void setHudShowReadyCooldowns(final boolean value) {
        if (loaded()) {
            put("hud_show_ready_cooldowns", value);
            saveIfLoaded();
        }
    }

    public static void setHudBackgroundOpacity(final int percent) {
        if (loaded()) {
            int clamped = HudLayoutMath.clampHudOpacityPercent(percent);
            if (clamped == reads().hudBackgroundOpacity()) {
                return;
            }
            put("hud_background_opacity", clamped);
            markDirty();
        }
    }

    public static void setHudTextShadow(final boolean value) {
        if (loaded()) {
            put("hud_text_shadow", value);
            saveIfLoaded();
        }
    }

    public static void setHudShowTimers(final boolean value) {
        if (loaded()) {
            put("hud_show_timers", value);
            saveIfLoaded();
        }
    }

    public static void setHudShowProgress(final boolean value) {
        if (loaded()) {
            put("hud_show_progress", value);
            saveIfLoaded();
        }
    }

    public static void setHudMaxChips(final int count) {
        if (loaded()) {
            int clamped = HudLayoutMath.clampMaxChips(count);
            if (clamped == reads().hudMaxChips()) {
                return;
            }
            put("hud_max_chips", clamped);
            markDirty();
        }
    }

    public static void setHudShowSurges(final boolean value) {
        if (loaded()) {
            put("hud_show_surges", value);
            saveIfLoaded();
        }
    }

    public static void setHudShowCooldowns(final boolean value) {
        if (loaded()) {
            put("hud_show_cooldowns", value);
            saveIfLoaded();
        }
    }

    public static void setHudShowStances(final boolean value) {
        if (loaded()) {
            put("hud_show_stances", value);
            saveIfLoaded();
        }
    }

    public static void setHudHideInDebug(final boolean value) {
        if (loaded()) {
            put("hud_hide_in_debug", value);
            saveIfLoaded();
        }
    }

    public static void cycleHudSkin() {
        if (loaded()) {
            put("hud_skin", hudSkin().next());
            saveIfLoaded();
        }
    }

    public static void setHudSkin(final HudLayoutMath.Skin skin) {
        if (loaded() && skin != null) {
            put("hud_skin", skin);
            saveIfLoaded();
        }
    }

    public static void setHudProcFlashes(final boolean value) {
        if (loaded()) {
            put("hud_proc_flashes", value);
            saveIfLoaded();
        }
    }

    public static void setHudRarityRims(final boolean value) {
        if (loaded()) {
            put("hud_rarity_rims", value);
            saveIfLoaded();
        }
    }

    public static void cycleHudWalletMode() {
        if (loaded()) {
            put("hud_wallet", hudWalletMode().next());
            saveIfLoaded();
        }
    }

    public static void setHudWalletMode(final HudLayoutMath.WalletMode mode) {
        if (loaded() && mode != null) {
            put("hud_wallet", mode);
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
            put("hud_offset_x", nx);
            put("hud_offset_y", ny);
            markDirty();
        }
    }

    public static void setReducedMotion(final boolean value) {
        if (loaded()) {
            put("ui_reduced_motion", value);
            saveIfLoaded();
        }
    }

    public static void setRememberCamera(final boolean value) {
        if (loaded()) {
            put("ui_remember_camera", value);
            saveIfLoaded();
        }
    }

    public static void setTreeLabels(final boolean value) {
        if (loaded()) {
            put("ui_tree_labels", value);
            saveIfLoaded();
        }
    }

    public static void setMenuOpacity(final int percent) {
        if (loaded()) {
            int clamped = HudLayoutMath.clampMenuOpacityPercent(percent);
            if (clamped == reads().menuOpacity()) {
                return;
            }
            put("ui_menu_opacity", clamped);
            markDirty();
        }
    }

    public static void setTransparentBackdrop(final boolean value) {
        if (loaded()) {
            put("ui_transparent_backdrop", value);
            saveIfLoaded();
        }
    }

    public static void setAtmosphereFx(final boolean value) {
        if (loaded()) {
            put("ui_atmosphere_fx", value);
            saveIfLoaded();
        }
    }

    public static void setTreeVignette(final boolean value) {
        if (loaded()) {
            put("ui_tree_vignette", value);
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
            put("hud_offset_x", nx);
            put("hud_offset_y", ny);
            markDirty();
        }
    }

    public static void setHudOrientation(final HudLayoutMath.Orientation orientation) {
        if (loaded() && orientation != null) {
            put("hud_orientation", orientation);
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
        put("hud_enabled", true);
        put("hud_proc_flashes", true);
        put("hud_rarity_rims", true);
        switch (preset) {
            case 1 -> {
                put("hud_skin", HudLayoutMath.Skin.PRISM);
                put("hud_compact", false);
                put("hud_orientation", HudLayoutMath.Orientation.HORIZONTAL);
                put("hud_background_opacity", 30);
                put("hud_text_shadow", true);
                put("hud_show_timers", true);
                put("hud_show_progress", true);
                put("hud_show_ready_cooldowns", true);
                put("hud_max_chips", 8);
                put("hud_wallet", HudLayoutMath.WalletMode.ON_CHANGE);
            }
            case 2 -> {
                put("hud_skin", HudLayoutMath.Skin.PRISM);
                put("hud_compact", true);
                put("hud_orientation", HudLayoutMath.Orientation.VERTICAL);
                put("hud_background_opacity", 35);
                put("hud_text_shadow", true);
                put("hud_show_timers", true);
                put("hud_show_progress", true);
                put("hud_show_ready_cooldowns", false);
                put("hud_max_chips", 6);
                put("hud_wallet", HudLayoutMath.WalletMode.OFF);
            }
            case 3 -> {
                put("hud_skin", HudLayoutMath.Skin.RELIC);
                put("hud_compact", false);
                put("hud_orientation", HudLayoutMath.Orientation.VERTICAL);
                put("hud_background_opacity", 78);
                put("hud_text_shadow", true);
                put("hud_show_timers", true);
                put("hud_show_progress", true);
                put("hud_show_ready_cooldowns", true);
                put("hud_max_chips", 10);
                put("hud_wallet", HudLayoutMath.WalletMode.ALWAYS);
            }
            default -> {
                put("hud_skin", HudLayoutMath.Skin.ABYSSAL);
                put("hud_compact", false);
                put("hud_orientation", HudLayoutMath.Orientation.VERTICAL);
                put("hud_background_opacity", 88);
                put("hud_text_shadow", false);
                put("hud_show_timers", true);
                put("hud_show_progress", true);
                put("hud_show_ready_cooldowns", true);
                put("hud_max_chips", 6);
                put("hud_wallet", HudLayoutMath.WalletMode.ON_CHANGE);
            }
        }
        put("hud_show_surges", true);
        put("hud_show_cooldowns", true);
        put("hud_show_stances", true);
        saveIfLoaded();
    }

    /** 0 = Solid (opaque void backdrop), 1 = Glass (62% panels + live world), 2 = Lite (low-GPU, no FX/vignette). */
    public static void applyInterfacePreset(final int preset) {
        if (!loaded()) {
            return;
        }
        switch (preset) {
            case 1 -> {
                put("ui_menu_opacity", 62);
                put("ui_transparent_backdrop", true);
                put("ui_atmosphere_fx", true);
                put("ui_tree_vignette", true);
            }
            case 2 -> {
                put("ui_menu_opacity", 92);
                put("ui_transparent_backdrop", false);
                put("ui_atmosphere_fx", false);
                put("ui_tree_vignette", false);
            }
            default -> {
                put("ui_menu_opacity", 96);
                put("ui_transparent_backdrop", false);
                put("ui_atmosphere_fx", true);
                put("ui_tree_vignette", true);
            }
        }
        saveIfLoaded();
    }

    /** Restores every HUD & Interface preference to factory defaults in one TOML write. */
    public static void resetAllPreferences() {
        if (!loaded()) {
            return;
        }
        put("hud_enabled", true);
        put("hud_anchor", HudLayoutMath.Anchor.BOTTOM_RIGHT);
        put("hud_orientation", HudLayoutMath.Orientation.VERTICAL);
        put("hud_scale", 1.0D);
        put("hud_compact", false);
        put("hud_show_ready_cooldowns", true);
        put("hud_background_opacity", 88);
        put("hud_text_shadow", false);
        put("hud_show_timers", true);
        put("hud_show_progress", true);
        put("hud_max_chips", 6);
        put("hud_skin", HudLayoutMath.Skin.ABYSSAL);
        put("hud_proc_flashes", true);
        put("hud_rarity_rims", true);
        put("hud_wallet", HudLayoutMath.WalletMode.ON_CHANGE);
        put("hud_show_surges", true);
        put("hud_show_cooldowns", true);
        put("hud_show_stances", true);
        put("hud_hide_in_debug", true);
        put("hud_offset_x", 0);
        put("hud_offset_y", 0);
        put("ui_menu_opacity", 96);
        put("ui_transparent_backdrop", false);
        put("ui_atmosphere_fx", true);
        put("ui_tree_vignette", true);
        put("ui_reduced_motion", false);
        put("ui_remember_camera", true);
        put("ui_tree_labels", true);
        saveIfLoaded();
    }
}
