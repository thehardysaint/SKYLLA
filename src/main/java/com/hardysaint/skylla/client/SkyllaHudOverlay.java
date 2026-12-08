package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.gui.GuiDraw;
import com.hardysaint.skylla.client.gui.RuneIconAtlas;
import com.hardysaint.skylla.client.gui.RuneTheme;
import com.hardysaint.skylla.client.gui.RuneUiStateCache;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client ability HUD supporting all four screen corners, vertical/horizontal flow, 0.75x–1.50x crisp
 * scaling, full / minimal / compact chip modes, adjustable chrome opacity (down to fully transparent
 * floating icons), text shadow, per-kind filters, 1–8 chip cap with {@code +N} overflow, and F3 hiding.
 *
 * <p>v0.2.3 fixes: localized Ready/Rage labels now reload on language change (previously frozen in a
 * {@code static final String} at class load), same-tick cooldown sync packets invalidate the memo via
 * {@link ClientRuneStatusCache#revision()}, and horizontal rows spring smoothly along both axes.</p>
 */
public final class SkyllaHudOverlay {
    private static final int FULL_W = HudLayoutMath.BASE_CHIP_W;
    private static final int FULL_H = HudLayoutMath.BASE_CHIP_H;
    private static final int MINI_W = HudLayoutMath.MINIMAL_CHIP_W;
    private static final int COMPACT_S = HudLayoutMath.COMPACT_CHIP_SIZE;
    private static final int MAX_TRACKED_CHIPS = 10;
    private static final long READY_PULSE_MS = 800L;
    private static final ResourceLocation OVERFLOW_ID = Skylla.id("hud_overflow");

    private static final Set<ResourceLocation> coolingFamilies = new HashSet<>();
    private static final Set<ResourceLocation> prevCoolingScratch = new HashSet<>();
    private static final Map<ResourceLocation, Long> readyPulseAtMs = new LinkedHashMap<>();
    private static final Map<ResourceLocation, ChipAnim> chipAnims = new LinkedHashMap<>();
    private static final List<ChipAnim> drawList = new ArrayList<>(MAX_TRACKED_CHIPS);

    // Per-tick memoization keys
    private static long memoProfileRevision = Long.MIN_VALUE;
    private static long memoSyncRevision = Long.MIN_VALUE;
    @Nullable
    private static ClientEconomySnapshot memoEconomy;
    private static boolean memoStatusSynced;
    private static boolean memoShowReady;
    private static int memoKindMask = -1;
    @Nullable
    private static List<ResourceLocation> memoEffective;
    private static long memoGameTime = Long.MIN_VALUE;
    private static int memoHealthBits;
    private static int memoMaxHealthBits;
    private static List<RuneLiveStatus.Entry> memoEntries = List.of();

    private static final class ChipAnim {
        final ResourceLocation key;
        final UiAnimMath.Spring appear = new UiAnimMath.Spring(0.0F);
        final UiAnimMath.Spring xSpring;
        final UiAnimMath.Spring ySpring;
        boolean present = true;
        @Nullable
        RuneLiveStatus.Entry entry;
        int hiddenCount;
        @Nullable
        ResourceLocation familyId;

        ChipAnim(final ResourceLocation key, @Nullable final RuneLiveStatus.Entry entry,
                 final float initialX, final float initialY) {
            this.key = key;
            this.entry = entry;
            this.xSpring = new UiAnimMath.Spring(initialX);
            this.ySpring = new UiAnimMath.Spring(initialY);
        }
    }

    private SkyllaHudOverlay() {
    }

    /** Clears all transient HUD springs, pulses, and memoized entries (logout / world leave). */
    public static void resetAnimations() {
        coolingFamilies.clear();
        prevCoolingScratch.clear();
        readyPulseAtMs.clear();
        chipAnims.clear();
        drawList.clear();
        memoProfileRevision = Long.MIN_VALUE;
        memoSyncRevision = Long.MIN_VALUE;
        memoEconomy = null;
        memoEffective = null;
        memoGameTime = Long.MIN_VALUE;
        memoKindMask = -1;
        memoEntries = List.of();
    }

    public static String readyLabel(final boolean compact) {
        return ClientLang.tr(compact ? "gui.skylla.hud.ready.short" : "gui.skylla.hud.ready");
    }

    public static String rageLabel(final boolean compact) {
        return ClientLang.tr(compact ? "gui.skylla.hud.rage.short" : "gui.skylla.hud.rage");
    }

    private static long lastOverlayErrorMs = -20_000L;

    @SubscribeEvent
    public static void onRenderOverlay(final RenderGuiOverlayEvent.Post event) {
        if (!VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id())) {
            return;
        }
        try {
            renderOverlay(event);
        } catch (RuntimeException ex) {
            // Forge logs uncaught overlay-listener exceptions EVERY frame (hundreds of stack traces/s),
            // which itself freezes the client. Restore any scissor state & log at most once per 10s.
            GuiDraw.unwindScissor(event.getGuiGraphics());
            long nowMs = Util.getMillis();
            if (nowMs - lastOverlayErrorMs >= 10_000L || nowMs < lastOverlayErrorMs) {
                lastOverlayErrorMs = nowMs;
                Skylla.LOGGER.error("SKYLLA ability HUD render error (throttled to 1/10s)", ex);
            }
        }
    }

    private static void renderOverlay(final RenderGuiOverlayEvent.Post event) {
        if (!SkyllaClientConfig.hudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null
                || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        if (SkyllaClientConfig.hudHideInDebug() && mc.options.renderDebug) {
            return;
        }
        ClientRuneSnapshot profile = ClientProfileCache.get();
        if (profile.revision() < 0L) {
            return;
        }
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        AbilityTuning tuning = economy.displayTuning();
        long now = mc.level.getGameTime();
        boolean reduced = SkyllaClientConfig.reducedMotion();
        boolean paused = mc.isPaused();
        float partialTick = paused ? 0.0F : mc.getFrameTime();
        double dt = UiClock.dt();

        List<RuneLiveStatus.Entry> all = collectMemoized(mc, profile, economy, tuning, now);
        long nowMs = Util.getMillis();

        if (all.isEmpty() || !SkyllaClientConfig.hudShowCooldowns()) {
            coolingFamilies.clear();
            readyPulseAtMs.clear();
        } else {
            prevCoolingScratch.clear();
            prevCoolingScratch.addAll(coolingFamilies);
            coolingFamilies.clear();
            for (RuneLiveStatus.Entry e : all) {
                if (e.kind() != RuneLiveStatus.Kind.COOLDOWN) {
                    continue;
                }
                if (!e.ready()) {
                    coolingFamilies.add(e.familyId());
                    readyPulseAtMs.remove(e.familyId());
                }
            }
            for (ResourceLocation fam : prevCoolingScratch) {
                if (!coolingFamilies.contains(fam)
                        && ClientRuneStatusCache.remainingCooldownTicks(fam, now) <= 0L
                        && ClientRuneStatusCache.totalCooldownTicks(fam) > 0L) {
                    readyPulseAtMs.put(fam, nowMs);
                }
            }
        }
        if (!readyPulseAtMs.isEmpty()) {
            readyPulseAtMs.values().removeIf(t -> nowMs - t > READY_PULSE_MS + 200L);
        }

        boolean compact = SkyllaClientConfig.hudCompact();
        boolean showTimers = SkyllaClientConfig.hudShowTimers();
        HudLayoutMath.Anchor anchor = SkyllaClientConfig.hudAnchor();
        HudLayoutMath.Orientation orientation = SkyllaClientConfig.hudOrientation();
        int maxChips = SkyllaClientConfig.hudMaxChips();
        int visibleStatuses = HudLayoutMath.visibleStatusSlots(all.size(), maxChips);
        int hidden = HudLayoutMath.hiddenStatusCount(all.size(), maxChips);
        int chipCount = visibleStatuses + (hidden > 0 ? 1 : 0);
        if (chipCount == 0 && chipAnims.isEmpty()) {
            return;
        }
        HudLayoutMath.Placement placement = HudLayoutMath.compute(
                event.getWindow().getGuiScaledWidth(),
                event.getWindow().getGuiScaledHeight(),
                anchor,
                SkyllaClientConfig.hudOffsetX(),
                SkyllaClientConfig.hudOffsetY(),
                SkyllaClientConfig.hudScale(),
                Math.max(1, chipCount),
                compact,
                !showTimers,
                orientation);
        float scale = placement.scale();

        for (ChipAnim anim : chipAnims.values()) {
            anim.present = false;
        }
        for (int i = 0; i < chipCount; i++) {
            boolean overflow = hidden > 0 && i == chipCount - 1;
            RuneLiveStatus.Entry entry = overflow ? null : all.get(i);
            ResourceLocation key = overflow ? OVERFLOW_ID : entry.runeId();
            float targetX = placement.chipX(i);
            float targetY = placement.chipY(i);
            ChipAnim anim = chipAnims.get(key);
            if (anim == null) {
                if (chipAnims.size() >= MAX_TRACKED_CHIPS) {
                    evictOldestAbsent();
                }
                anim = new ChipAnim(key, entry, targetX, targetY);
                if (reduced) {
                    anim.appear.snap(1.0F);
                }
                chipAnims.put(key, anim);
            }
            anim.entry = entry;
            anim.hiddenCount = overflow ? hidden : 0;
            anim.familyId = entry != null ? entry.familyId() : null;
            anim.present = true;
            if (reduced) {
                anim.xSpring.snap(targetX);
                anim.ySpring.snap(targetY);
                anim.appear.snap(1.0F);
            } else {
                anim.xSpring.step(targetX, 18.0F, dt);
                anim.ySpring.step(targetY, 18.0F, dt);
                anim.appear.step(1.0F, 16.0F, dt);
            }
        }

        drawList.clear();
        Iterator<ChipAnim> it = chipAnims.values().iterator();
        while (it.hasNext()) {
            ChipAnim anim = it.next();
            if (!anim.present) {
                if (reduced) {
                    it.remove();
                    continue;
                }
                anim.appear.step(0.0F, 20.0F, dt);
                if (anim.appear.value() < 0.015F && anim.appear.isSettled()) {
                    it.remove();
                    continue;
                }
            }
            drawList.add(anim);
        }

        GuiGraphics g = event.getGuiGraphics();
        double curGameTime = now + (double) partialTick;
        boolean slideFromX = !placement.horizontal();
        float slideSignX = anchor.isRight() ? 1.0F : -1.0F;
        float slideSignY = anchor.isBottom() ? 1.0F : -1.0F;
        ChipStyle style = ChipStyle.fromConfig();
        for (ChipAnim anim : drawList) {
            float appear = Math.max(0.0F, Math.min(1.0F, anim.appear.value()));
            if (appear <= 0.01F) {
                continue;
            }
            float slide = (1.0F - UiAnimMath.easeOutCubic(appear)) * 14.0F * scale;
            float px = anim.xSpring.value() + (slideFromX ? slide * slideSignX : 0.0F);
            float py = anim.ySpring.value() + (slideFromX ? 0.0F : slide * slideSignY);

            if (anim.entry == null) {
                String overflowLabel = "+" + Math.max(0, anim.hiddenCount);
                drawChip(g, mc.font, null, overflowLabel, px, py, scale, compact, !showTimers,
                        RuneTheme.TEXT_SECONDARY, 1.0D, appear, 0.0F, style);
                continue;
            }
            RuneDefinition def = RuneRegistry.get(anim.key).orElse(null);
            if (def == null) {
                continue;
            }
            RuneLiveStatus.Entry entry = anim.entry;
            double smoothRem = smoothRemaining(entry, partialTick, paused, curGameTime);
            boolean isReady = entry.ready() || (entry.kind() == RuneLiveStatus.Kind.COOLDOWN && smoothRem <= 0.0D);
            String label = labelFor(entry, isReady, smoothRem, compact);
            double fraction = switch (entry.kind()) {
                case STANCE -> entry.fraction();
                case SURGE -> HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
                case COOLDOWN -> isReady ? 1.0D
                        : HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
            };

            float pulse = 0.0F;
            Long pulseStart = anim.familyId != null ? readyPulseAtMs.get(anim.familyId) : null;
            if (pulseStart != null && !reduced) {
                long age = nowMs - pulseStart;
                if (age >= 0L && age < READY_PULSE_MS) {
                    pulse = 1.0F - (float) age / (float) READY_PULSE_MS;
                }
            }
            int color = colorFor(entry, def, isReady, pulse);
            ResourceLocation icon = RuneUiStateCache.checkedIcon(def.icon());
            drawChip(g, mc.font, icon, label, px, py, scale, compact, !showTimers,
                    color, fraction, appear, pulse, style);
        }
    }

    /** Resolved per-frame HUD style (opacity, shadows, progress visibility). */
    public record ChipStyle(float chromeAlpha, boolean textShadow, boolean showProgress) {
        public static ChipStyle fromConfig() {
            return new ChipStyle(
                    HudLayoutMath.opacityFactor(SkyllaClientConfig.hudBackgroundOpacity()),
                    SkyllaClientConfig.hudTextShadow(),
                    SkyllaClientConfig.hudShowProgress());
        }
    }

    private static List<RuneLiveStatus.Entry> collectMemoized(
            final Minecraft mc,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy,
            final AbilityTuning tuning,
            final long now) {
        boolean statusSynced = ClientRuneStatusCache.isSynced();
        long syncRev = ClientRuneStatusCache.revision();
        boolean showReady = SkyllaClientConfig.hudShowReadyCooldowns();
        int kindMask = SkyllaClientConfig.hudKindMask();
        if (memoEffective == null || profile.revision() != memoProfileRevision
                || economy != memoEconomy) {
            memoEffective = RuneLoadout.resolveEffective(
                    profile.ownedRunes(), profile.activeRunes(), economy.requireActivation(),
                    id -> RuneRegistry.contains(id) && economy.isRuneEnabled(id));
            memoGameTime = Long.MIN_VALUE;
        }
        float health = mc.player.getHealth();
        float maxHealth = mc.player.getMaxHealth();
        int hb = Float.floatToRawIntBits(health);
        int mhb = Float.floatToRawIntBits(maxHealth);
        if (now == memoGameTime && hb == memoHealthBits && mhb == memoMaxHealthBits
                && profile.revision() == memoProfileRevision && economy == memoEconomy
                && statusSynced == memoStatusSynced && syncRev == memoSyncRevision
                && showReady == memoShowReady && kindMask == memoKindMask) {
            return memoEntries;
        }
        memoProfileRevision = profile.revision();
        memoEconomy = economy;
        memoStatusSynced = statusSynced;
        memoSyncRevision = syncRev;
        memoShowReady = showReady;
        memoKindMask = kindMask;
        memoGameTime = now;
        memoHealthBits = hb;
        memoMaxHealthBits = mhb;
        memoEntries = RuneLiveStatus.collect(
                memoEffective,
                tuning,
                statusSynced,
                now,
                mc.player::getEffect,
                health,
                maxHealth,
                showReady,
                kindMask);
        return memoEntries;
    }

    private static void evictOldestAbsent() {
        Iterator<ResourceLocation> it = chipAnims.keySet().iterator();
        while (it.hasNext()) {
            ResourceLocation id = it.next();
            if (!chipAnims.get(id).present) {
                it.remove();
                return;
            }
        }
        if (!chipAnims.isEmpty()) {
            ResourceLocation first = chipAnims.keySet().iterator().next();
            chipAnims.remove(first);
        }
    }

    private static double smoothRemaining(
            final RuneLiveStatus.Entry entry,
            final float partialTick,
            final boolean paused,
            final double curGameTime) {
        if (entry.ready()) {
            return 0.0D;
        }
        if (entry.kind() == RuneLiveStatus.Kind.COOLDOWN) {
            return ClientRuneStatusCache.remainingCooldownPartial(entry.familyId(), curGameTime);
        }
        if (entry.kind() == RuneLiveStatus.Kind.SURGE) {
            return UiAnimMath.smoothRemainingTicks(entry.remainingTicks(), partialTick, paused);
        }
        return entry.remainingTicks();
    }

    private static String labelFor(
            final RuneLiveStatus.Entry entry,
            final boolean ready,
            final double smoothRem,
            final boolean compact) {
        return switch (entry.kind()) {
            case STANCE -> rageLabel(compact);
            case SURGE -> HudStatusMath.formatSecondsContinuous(smoothRem);
            case COOLDOWN -> ready ? readyLabel(compact) : HudStatusMath.formatSecondsContinuous(smoothRem);
        };
    }

    private static int colorFor(
            final RuneLiveStatus.Entry entry,
            final RuneDefinition def,
            final boolean ready,
            final float pulse) {
        if (entry.kind() == RuneLiveStatus.Kind.STANCE) {
            return 0xFFFF6B4A;
        }
        if (entry.kind() == RuneLiveStatus.Kind.SURGE) {
            return RuneTheme.opaque(def.accentColor());
        }
        if (ready) {
            return RuneTheme.mixRgb(RuneTheme.STATUS_ACTIVE, RuneTheme.TEXT_PRIMARY, pulse);
        }
        return RuneTheme.COIN_GOLD;
    }

    /**
     * Shared chip renderer used by both the in-world HUD and the live WYSIWYG preview in Settings.
     * When {@code icon == null}, renders an overflow {@code +N} chip with a centered label.
     */
    public static void drawChip(
            final GuiGraphics g,
            final Font font,
            @Nullable final ResourceLocation icon,
            final String label,
            final float px,
            final float py,
            final float scale,
            final boolean compact,
            final boolean minimal,
            final int color,
            final double fraction,
            final float alphaScale,
            final float pulse,
            final ChipStyle style) {
        if (!(alphaScale > 0.01F) || !Float.isFinite(alphaScale)
                || !(scale > 0.05F) || scale > 4.0F || !Float.isFinite(px + py + scale + pulse)
                || !Double.isFinite(fraction)) {
            return;
        }
        g.pose().pushPose();
        try {
            g.pose().translate(px, py, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            drawChipLocal(g, font, icon, label, scale, compact, minimal, color, fraction, alphaScale, pulse, style);
        } finally {
            g.pose().popPose();
        }
    }

    private static void drawChipLocal(
            final GuiGraphics g,
            final Font font,
            @Nullable final ResourceLocation icon,
            final String label,
            final float scale,
            final boolean compact,
            final boolean minimal,
            final int color,
            final double fraction,
            final float alphaScale,
            final float pulse,
            final ChipStyle style) {
        int chipW = compact ? COMPACT_S : minimal ? MINI_W : FULL_W;
        int chipH = compact ? COMPACT_S : FULL_H;
        int scaledColor = RuneTheme.scaleAlpha(color, alphaScale);
        float chrome = alphaScale * style.chromeAlpha();
        boolean hasChrome = chrome > 0.005F;
        int border = RuneTheme.scaleAlpha(
                pulse > 0.01F ? RuneTheme.mixRgb(RuneTheme.BORDER_MID, color, pulse) : RuneTheme.BORDER_MID, chrome);
        if (pulse > 0.01F && !SkyllaClientConfig.reducedMotion()) {
            float spread = (1.0F - pulse) * 10.0F;
            float size = chipW + spread * 2.0F;
            GuiDraw.softGlowAdditive(g, chipW * 0.5F, chipH * 0.5F, size,
                    RuneTheme.withAlphaF(color, 0.45F * pulse * alphaScale));
        }

        if (hasChrome) {
            GuiDraw.rect(g, -1, -1, chipW + 1, chipH + 1, RuneTheme.scaleAlpha(0xAA08060D, chrome));
            GuiDraw.rect(g, 0, 0, chipW, chipH, border);
            GuiDraw.rect(g, 1, 1, chipW - 1, chipH - 1,
                    RuneTheme.scaleAlpha(compact ? 0xE6181422 : 0xE61A1624, chrome));
        }

        if (!compact) {
            if (icon != null) {
                if (hasChrome) {
                    GuiDraw.rect(g, 1, 1, 2, FULL_H - 1, RuneTheme.scaleAlpha(color, alphaScale * Math.max(0.35F, style.chromeAlpha())));
                }
                int iconY = minimal ? (FULL_H - 16) / 2 : 2;
                RuneIconAtlas.drawTinted(g, icon, 3, iconY, 16.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, alphaScale));
                if (minimal) {
                    if (style.showProgress()) {
                        GuiDraw.progressBarF(g, 21, 8, MINI_W - 23, 4, fraction, scaledColor,
                                RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                    }
                } else {
                    drawHudText(g, font, label, 22, 4, FULL_W - 24, scaledColor, style.textShadow());
                    if (style.showProgress()) {
                        GuiDraw.progressBarF(g, 22, 15, FULL_W - 25, 2, fraction, scaledColor,
                                RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                    }
                }
            } else {
                // Overflow "+N" chip: centered count, no rune icon.
                int cy = style.showProgress() && !minimal ? 3 : (FULL_H - 8) / 2;
                drawHudText(g, font, label, 0, cy, chipW, scaledColor, style.textShadow());
                if (style.showProgress()) {
                    GuiDraw.rect(g, 6, FULL_H - 4, chipW - 6, FULL_H - 3,
                            RuneTheme.scaleAlpha(RuneTheme.BORDER_LIGHT, alphaScale));
                }
            }
        } else {
            if (icon != null) {
                RuneIconAtlas.drawTinted(g, icon, 4, 3, 16.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, alphaScale));
            } else {
                int tw = font.width(label);
                drawHudText(g, font, label, (COMPACT_S - tw) / 2, 6, tw + 2, scaledColor, true);
            }
            if (style.showProgress() && icon != null) {
                double sweep = Math.max(0.0D, Math.min(1.0D, fraction)) * Math.PI * 2.0D;
                if (fraction < 0.999D) {
                    GuiDraw.octagonOutline(g, 12.0F, 11.0F, 9.0F, 1.2F,
                            RuneTheme.scaleAlpha(0xAA3A324E, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                }
                if (sweep > 0.02D) {
                    int segs = Math.max(2, (int) Math.ceil(sweep / (Math.PI / 8.0D)));
                    GuiDraw.arc(g, 12.0F, 11.0F, 9.0F, -Math.PI / 2.0D, -Math.PI / 2.0D + sweep, segs, 1.4F, scaledColor);
                }
            }
            if (icon != null && !minimal) {
                int tw = font.width(label);
                int tx = (COMPACT_S - tw) / 2;
                if (hasChrome) {
                    GuiDraw.rect(g, tx - 1, 15, tx + tw + 1, 23, RuneTheme.scaleAlpha(0xCC0A0810, chrome));
                }
                drawHudText(g, font, label, tx, 15, tw + 1, scaledColor, style.textShadow() || !hasChrome);
            }
        }
    }

    private static void drawHudText(
            final GuiGraphics g, final Font font, final String text,
            final int x, final int y, final int maxW, final int color, final boolean shadow) {
        GuiDraw.drawTrimmed(g, font, text, x, y, maxW, color, shadow);
    }
}
