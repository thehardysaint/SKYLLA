package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.gui.GuiDraw;
import com.hardysaint.skylla.client.gui.RuneIconAtlas;
import com.hardysaint.skylla.client.gui.RuneTheme;
import com.hardysaint.skylla.client.gui.RuneUiStateCache;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.network.packet.S2CRuneProcPacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.ability.RuneGaugeMath;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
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
 * Overhauled client ability HUD (v0.3.0): all four screen corners, vertical/horizontal flow,
 * 0.75x–1.50x crisp quarter-step scaling, full / minimal / compact chips, three visual skins
 * ({@link HudLayoutMath.Skin#ABYSSAL}, {@link HudLayoutMath.Skin#PRISM}, {@link HudLayoutMath.Skin#RELIC}),
 * server-authoritative rarity-colored proc flashes, Tempo stack &amp; Rewind heart-bank gauges,
 * ascended keystone double-rims, 1–16 chip cap with {@code +N} overflow (and a category summary when
 * all chips are hidden), hold-for-details expansion + family labels, and a Coins / Resonance micro-pill.
 *
 * <p>Every per-tick collection is memoized on profile/economy/status-cache revisions + health bits +
 * game time; wallet deltas &amp; flashes never allocate on unchanged frames.</p>
 */
public final class SkyllaHudOverlay {
    private static final int FULL_W = HudLayoutMath.BASE_CHIP_W;
    private static final int FULL_H = HudLayoutMath.BASE_CHIP_H;
    private static final int MINI_W = HudLayoutMath.MINIMAL_CHIP_W;
    private static final int COMPACT_S = HudLayoutMath.COMPACT_CHIP_SIZE;
    private static final int MAX_TRACKED_CHIPS = 24;
    private static final long READY_PULSE_MS = 800L;
    private static final ResourceLocation OVERFLOW_ID = Skylla.id("hud_overflow");
    private static final ResourceLocation SUMMARY_ID = Skylla.id("hud_summary");

    private static final Set<ResourceLocation> coolingFamilies = new HashSet<>();
    private static final Set<ResourceLocation> prevCoolingScratch = new HashSet<>();
    private static final Map<ResourceLocation, Long> readyPulseAtMs = new LinkedHashMap<>();
    private static final Map<ResourceLocation, ChipAnim> chipAnims = new LinkedHashMap<>();
    private static final List<ChipAnim> drawList = new ArrayList<>(MAX_TRACKED_CHIPS);

    // Wallet micro-pill tracking (profile revision + exact balances, never rounded values)
    private static long walletProfileRevision = Long.MIN_VALUE;
    private static long lastWalletCoins = Long.MIN_VALUE;
    private static long lastWalletResonance = Long.MIN_VALUE;
    private static long walletChangeAtMs = Long.MIN_VALUE;
    private static long walletCoinDelta;
    private static long walletResDelta;
    private static final UiAnimMath.Spring walletSpring = new UiAnimMath.Spring(0.0F);
    private static final UiAnimMath.Spring detailSpring = new UiAnimMath.Spring(0.0F);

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

    /** Clears all transient HUD springs, pulses, wallet deltas, and memoized entries (logout / world leave). */
    public static void resetAnimations() {
        coolingFamilies.clear();
        prevCoolingScratch.clear();
        readyPulseAtMs.clear();
        chipAnims.clear();
        drawList.clear();
        walletProfileRevision = Long.MIN_VALUE;
        lastWalletCoins = Long.MIN_VALUE;
        lastWalletResonance = Long.MIN_VALUE;
        walletChangeAtMs = Long.MIN_VALUE;
        walletCoinDelta = 0L;
        walletResDelta = 0L;
        walletSpring.snap(0.0F);
        detailSpring.snap(0.0F);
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
        long nowMs = Util.getMillis();
        boolean reduced = SkyllaClientConfig.reducedMotion();
        boolean paused = mc.isPaused();
        float partialTick = paused ? 0.0F : mc.getFrameTime();
        double dt = UiClock.dt();
        boolean detailsHeld = SkyllaKeyBindings.HUD_DETAILS.isDown();

        // Wallet change detection (first synced snapshot establishes baseline without a fake delta).
        if (profile.revision() != walletProfileRevision) {
            boolean hadBaseline = walletProfileRevision != Long.MIN_VALUE;
            long prevCoins = lastWalletCoins;
            long prevRes = lastWalletResonance;
            walletProfileRevision = profile.revision();
            lastWalletCoins = profile.runicCoins();
            lastWalletResonance = profile.resonance();
            if (hadBaseline && (prevCoins != lastWalletCoins || prevRes != lastWalletResonance)) {
                walletCoinDelta = prevCoins != Long.MIN_VALUE ? lastWalletCoins - prevCoins : 0L;
                walletResDelta = prevRes != Long.MIN_VALUE ? lastWalletResonance - prevRes : 0L;
                walletChangeAtMs = nowMs;
            }
        }

        List<RuneLiveStatus.Entry> all = collectMemoized(mc, profile, economy, tuning, now);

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
        int configuredMax = SkyllaClientConfig.hudMaxChips();
        int effectiveMax = detailsHeld ? HudLayoutMath.MAX_MAX_CHIPS : configuredMax;
        int visibleStatuses = HudLayoutMath.visibleStatusSlots(all.size(), effectiveMax);
        int hidden = HudLayoutMath.hiddenStatusCount(all.size(), effectiveMax);
        // When maxChips == 1 with multiple live statuses, the single slot becomes a compact kind summary.
        boolean summaryOnly = configuredMax == 1 && all.size() > 1 && !detailsHeld;
        if (summaryOnly) {
            visibleStatuses = 0;
        }
        int chipCount = summaryOnly ? 1 : visibleStatuses + (hidden > 0 ? 1 : 0);
        if (reduced) {
            detailSpring.snap(detailsHeld ? 1.0F : 0.0F);
        } else {
            detailSpring.step(detailsHeld ? 1.0F : 0.0F, 16.0F, dt);
        }

        int screenW = event.getWindow().getGuiScaledWidth();
        int screenH = event.getWindow().getGuiScaledHeight();
        HudLayoutMath.Placement placement = HudLayoutMath.compute(
                screenW,
                screenH,
                anchor,
                SkyllaClientConfig.hudOffsetX(),
                SkyllaClientConfig.hudOffsetY(),
                SkyllaClientConfig.hudScale(),
                Math.max(1, chipCount),
                compact,
                !showTimers,
                orientation);
        float scale = placement.scale();
        ChipStyle style = ChipStyle.fromConfig();
        GuiGraphics g = event.getGuiGraphics();

        // Wallet micro-pill sits inward of the chip stack (or at the default anchor if no chips are shown).
        boolean walletWanted = HudLayoutMath.walletVisible(
                SkyllaClientConfig.hudWalletMode(), detailsHeld, true,
                nowMs, walletChangeAtMs, HudLayoutMath.WALLET_HOLD_MS);
        if (reduced) {
            walletSpring.snap(walletWanted ? 1.0F : 0.0F);
        } else {
            walletSpring.step(walletWanted ? 1.0F : 0.0F, 16.0F, dt);
        }
        float walletAf = Math.max(0.0F, Math.min(1.0F, walletSpring.value()));
        if (walletAf > 0.015F) {
            int minCols = walletContentMinWidth(mc.font, profile, nowMs);
            int[] wr = HudLayoutMath.walletRect(placement, Math.max(1, chipCount), anchor,
                    screenW, screenH, minCols);
            if (wr != null) {
                drawWalletPill(g, mc.font, profile, wr, scale, anchor, nowMs, walletAf, style);
            }
        }

        if (chipCount == 0 && chipAnims.isEmpty()) {
            return;
        }

        for (ChipAnim anim : chipAnims.values()) {
            anim.present = false;
        }
        if (chipCount > 0) {
            for (int i = 0; i < chipCount; i++) {
                boolean overflow = !summaryOnly && hidden > 0 && i == chipCount - 1;
                RuneLiveStatus.Entry entry = summaryOnly || overflow ? null : all.get(i);
                ResourceLocation key = summaryOnly ? SUMMARY_ID : overflow ? OVERFLOW_ID : entry.runeId();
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
                anim.hiddenCount = summaryOnly ? all.size() : overflow ? hidden : 0;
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

        double curGameTime = now + (double) partialTick;
        boolean slideFromX = !placement.horizontal();
        float slideSignX = anchor.isRight() ? 1.0F : -1.0F;
        float slideSignY = anchor.isBottom() ? 1.0F : -1.0F;
        float detailAmount = Math.max(0.0F, Math.min(1.0F, detailSpring.value()));

        for (ChipAnim anim : drawList) {
            float appear = Math.max(0.0F, Math.min(1.0F, anim.appear.value()));
            if (appear <= 0.01F) {
                continue;
            }
            float slide = (1.0F - UiAnimMath.easeOutCubic(appear)) * 14.0F * scale;
            float px = anim.xSpring.value() + (slideFromX ? slide * slideSignX : 0.0F);
            float py = anim.ySpring.value() + (slideFromX ? 0.0F : slide * slideSignY);

            if (anim.entry == null) {
                if (SUMMARY_ID.equals(anim.key)) {
                    String summary = summaryLabel(all);
                    drawChip(g, mc.font, null, summary, px, py, scale, compact, !showTimers,
                            RuneTheme.TEXT_PRIMARY, 1.0D, appear, 0.0F, null, 0, 0, null, 0, style);
                } else {
                    String overflowLabel = "+" + Math.max(0, anim.hiddenCount);
                    drawChip(g, mc.font, null, overflowLabel, px, py, scale, compact, !showTimers,
                            RuneTheme.TEXT_SECONDARY, 1.0D, appear, 0.0F, null, 0, 0, null, 0, style);
                }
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
                case COOLDOWN -> isReady ? 1.0D
                        : HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
                default -> HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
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

            // Server-confirmed proc flash (independent of world particle & actionbar settings).
            float proc = 0.0F;
            int procCol = color;
            if (style.procFlashes() && anim.familyId != null) {
                long procTick = ClientRuneStatusCache.recentProcTick(anim.familyId);
                if (procTick >= 0L) {
                    double strength = HudStatusMath.procFlashStrength(
                            procTick, curGameTime, S2CRuneProcPacket.PULSE_WINDOW_TICKS);
                    if (strength > 0.0D) {
                        proc = (float) strength;
                        int order = ClientRuneStatusCache.recentProcRarityOrder(anim.familyId);
                        procCol = RuneTheme.opaque(RuneRarity.fromSortOrder(Math.max(0, order)).accentColor());
                    }
                }
            }

            ResourceLocation icon = RuneUiStateCache.checkedIcon(def.icon());
            int rarityCol = style.rarityRims() ? RuneTheme.opaque(def.rarity().accentColor()) : 0;
            String badge = null;
            int badgeCol = 0;
            if (entry.value() > 0) {
                if (entry.kind() == RuneLiveStatus.Kind.STACKS) {
                    badge = RuneGaugeMath.formatStacks(entry.value(), entry.maxValue(), compact);
                    badgeCol = entry.value() >= entry.maxValue() && entry.maxValue() > 0
                            ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.ACCENT_RELIC;
                } else if (entry.kind() == RuneLiveStatus.Kind.BANK) {
                    badge = RuneGaugeMath.formatHearts(entry.value());
                    badgeCol = RuneTheme.RESONANCE_AQUA;
                }
            }
            String detailName = detailAmount > 0.02F && icon != null
                    ? Component.translatable(def.translationKey()).getString() : null;
            float bump = HudLayoutMath.procScaleBump(proc, reduced);
            float cx = px + placement.width() * 0.5F;
            float cy = py + placement.height() * 0.5F;
            float bw = placement.width() * bump;
            float bh = placement.height() * bump;
            drawChip(g, mc.font, icon, label, cx - bw * 0.5F, cy - bh * 0.5F, scale * bump,
                    compact, !showTimers, color, fraction, appear, pulse, procCol, proc, rarityCol,
                    badge, badgeCol, style);
            if (detailName != null) {
                drawFamilyCaption(g, mc.font, detailName, px, py, placement.width(), placement.height(),
                        placement, anchor, appear * detailAmount, color, def.rarity());
            }
        }
    }

    /** Resolved per-frame HUD style (opacity, shadows, progress visibility, skin, flashes, rarity rims). */
    public record ChipStyle(
            float chromeAlpha,
            boolean textShadow,
            boolean showProgress,
            HudLayoutMath.Skin skin,
            boolean procFlashes,
            boolean rarityRims) {

        public ChipStyle(final float chromeAlpha, final boolean textShadow, final boolean showProgress) {
            this(chromeAlpha, textShadow, showProgress, HudLayoutMath.Skin.ABYSSAL, true, true);
        }

        public static ChipStyle fromConfig() {
            return new ChipStyle(
                    HudLayoutMath.opacityFactor(SkyllaClientConfig.hudBackgroundOpacity()),
                    SkyllaClientConfig.hudTextShadow(),
                    SkyllaClientConfig.hudShowProgress(),
                    SkyllaClientConfig.hudSkin(),
                    SkyllaClientConfig.hudProcFlashes(),
                    SkyllaClientConfig.hudRarityRims());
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
        if (entry.kind() == RuneLiveStatus.Kind.STACKS || entry.kind() == RuneLiveStatus.Kind.BANK) {
            return ClientRuneStatusCache.gaugeWindowPartial(entry.familyId(), curGameTime);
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
            case STACKS -> smoothRem > 0.05D
                    ? HudStatusMath.formatSecondsContinuous(smoothRem)
                    : RuneGaugeMath.formatStacks(entry.value(), entry.maxValue(), compact);
            case BANK -> smoothRem > 0.05D
                    ? HudStatusMath.formatSecondsContinuous(smoothRem)
                    : RuneGaugeMath.formatHearts(entry.value());
            case SURGE -> HudStatusMath.formatSecondsContinuous(smoothRem);
            case COOLDOWN -> ready ? readyLabel(compact) : HudStatusMath.formatSecondsContinuous(smoothRem);
        };
    }

    /** Single-slot summary when maxChips == 1: e.g. {@code "2⚡ 1⏳ 5"}, allocated at most once per tick. */
    private static String summaryLabel(final List<RuneLiveStatus.Entry> all) {
        int surges = 0;
        int cds = 0;
        int stances = 0;
        for (RuneLiveStatus.Entry e : all) {
            switch (e.kind()) {
                case SURGE, STACKS -> surges++;
                case COOLDOWN -> { if (!e.ready()) cds++; }
                case BANK -> cds++;
                case STANCE -> stances++;
            }
        }
        StringBuilder sb = new StringBuilder(12);
        if (surges > 0) sb.append(surges).append('⚡');
        if (cds > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(cds).append('⏳');
        }
        if (stances > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(stances).append('♦');
        }
        if (sb.length() == 0) {
            int ready = 0;
            for (RuneLiveStatus.Entry e : all) {
                if (e.ready()) ready++;
            }
            sb.append(ready > 0 ? ready + "✓" : String.valueOf(all.size()));
        }
        return sb.toString();
    }

    private static int colorFor(
            final RuneLiveStatus.Entry entry,
            final RuneDefinition def,
            final boolean ready,
            final float pulse) {
        if (entry.kind() == RuneLiveStatus.Kind.STANCE) {
            return 0xFFFF6B4A;
        }
        if (entry.kind() == RuneLiveStatus.Kind.STACKS) {
            return entry.value() >= entry.maxValue() && entry.maxValue() > 0
                    ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.opaque(def.accentColor());
        }
        if (entry.kind() == RuneLiveStatus.Kind.BANK) {
            return RuneTheme.RESONANCE_AQUA;
        }
        if (entry.kind() == RuneLiveStatus.Kind.SURGE) {
            return RuneTheme.opaque(def.accentColor());
        }
        if (ready) {
            return RuneTheme.mixRgb(RuneTheme.STATUS_ACTIVE, RuneTheme.TEXT_PRIMARY, pulse);
        }
        return RuneTheme.COIN_GOLD;
    }

    private static int walletContentMinWidth(final Font font, final ClientRuneSnapshot profile, final long nowMs) {
        int w = font.width(CoinFormat.compact(profile.runicCoins())) + 10;
        if (profile.resonance() > 0L || walletResDelta != 0L) {
            w += font.width(CoinFormat.compact(profile.resonance())) + 18;
        }
        long age = nowMs - walletChangeAtMs;
        boolean deltaLive = walletChangeAtMs != Long.MIN_VALUE && (age < 0L || age <= HudLayoutMath.WALLET_HOLD_MS);
        if (deltaLive) {
            if (walletCoinDelta != 0L) w += font.width(CoinFormat.signedDelta(walletCoinDelta)) + 6;
            if (walletResDelta != 0L) w += font.width(CoinFormat.signedDelta(walletResDelta)) + 6;
        }
        return w + 8;
    }

    private static void drawWalletPill(
            final GuiGraphics g,
            final Font font,
            final ClientRuneSnapshot profile,
            final int[] r,
            final float scale,
            final HudLayoutMath.Anchor anchor,
            final long nowMs,
            final float af,
            final ChipStyle style) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        int h = r[3];
        float chrome = af * style.chromeAlpha();
        g.pose().pushPose();
        try {
            float slide = (1.0F - UiAnimMath.easeOutCubic(af)) * 4.0F * scale;
            // Translate only the slide delta: all x/y below stay in absolute GUI coordinates.
            g.pose().translate(0.0F, anchor.isBottom() ? slide : -slide, 0.0F);
            int edge = RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, chrome);
            if (style.rarityRims()) {
                edge = RuneTheme.scaleAlpha(RuneTheme.mixRgb(RuneTheme.COIN_GOLD, RuneTheme.RESONANCE_AQUA, 0.45F),
                        Math.max(af * 0.35F, chrome * 0.85F));
            }
            if (chrome > 0.01F) {
                int bg = switch (style.skin()) {
                    case PRISM -> 0xD8182030;
                    case RELIC -> 0xEA18121C;
                    case ABYSSAL -> 0xE6141020;
                };
                GuiDraw.rect(g, x, y, x + w, y + h, edge);
                if (w >= 3 && h >= 3) {
                    GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + h - 1, RuneTheme.scaleAlpha(bg, chrome));
                }
                if (style.skin() == HudLayoutMath.Skin.RELIC && w >= 20 && h >= 11) {
                    GuiDraw.rect(g, x + 2, y + 2, x + w - 2, y + 3, RuneTheme.scaleAlpha(RuneTheme.COIN_GOLD, af * 0.35F));
                }
            }
            int ty = y + Math.max(2, (h - 8) / 2);
            int tx = x + 5;
            int maxTextW = Math.max(8, w - 10);
            // Center compactly when there is spare room; left-align (trimmed) on very narrow screens.
            int contentW = Math.min(maxTextW, walletContentMinWidth(font, profile, nowMs) - 8);
            if (contentW < maxTextW - 4) {
                tx = x + (w - contentW) / 2;
            }
            tx = drawWalletText(g, font, "◆", tx, ty, maxTextW, RuneTheme.scaleAlpha(RuneTheme.COIN_GOLD, af), style);
            tx = drawWalletText(g, font, CoinFormat.compact(profile.runicCoins()), tx + 2, ty, x + w - 3 - tx,
                    RuneTheme.scaleAlpha(RuneTheme.TEXT_PRIMARY, af), style);

            long age = nowMs - walletChangeAtMs;
            boolean deltaLive = walletChangeAtMs != Long.MIN_VALUE
                    && (age < 0L || age <= HudLayoutMath.WALLET_HOLD_MS);
            if (deltaLive && walletCoinDelta != 0L) {
                int dc = walletCoinDelta > 0L ? RuneTheme.STATUS_ACTIVE : RuneTheme.DANGER;
                tx = drawWalletText(g, font, CoinFormat.signedDelta(walletCoinDelta), tx + 4, ty, x + w - 3 - tx,
                        RuneTheme.scaleAlpha(dc, af), style);
            }
            boolean showRes = profile.resonance() > 0L || (deltaLive && walletResDelta != 0L);
            if (showRes && tx + 14 < x + w - 3) {
                tx = drawWalletText(g, font, "✦", tx + 6, ty, x + w - 3 - tx,
                        RuneTheme.scaleAlpha(RuneTheme.RESONANCE_AQUA, af), style);
                tx = drawWalletText(g, font, CoinFormat.compact(profile.resonance()), tx + 2, ty, x + w - 3 - tx,
                        RuneTheme.scaleAlpha(RuneTheme.RESONANCE_AQUA, af), style);
                if (deltaLive && walletResDelta != 0L && tx + 12 < x + w - 3) {
                    int dc = walletResDelta > 0L ? RuneTheme.RESONANCE_AQUA : RuneTheme.DANGER;
                    drawWalletText(g, font, CoinFormat.signedDelta(walletResDelta), tx + 4, ty, x + w - 3 - tx,
                            RuneTheme.scaleAlpha(dc, af), style);
                }
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static int drawWalletText(
            final GuiGraphics g, final Font font, final String text,
            final int x, final int y, final int maxW, final int color, final ChipStyle style) {
        if (maxW <= 2) {
            return x;
        }
        GuiDraw.drawTrimmed(g, font, text, x, y, maxW, color, style.textShadow());
        return x + Math.min(maxW, font.width(text));
    }

    private static boolean hasRim(final ChipStyle style, final RuneRarity rarity) {
        return style.rarityRims() && rarity != null && rarity.sortOrder() >= RuneRarity.RARE.sortOrder();
    }

    private static void drawFamilyCaption(
            final GuiGraphics g,
            final Font font,
            final String name,
            final float px,
            final float py,
            final int chipW,
            final int chipH,
            final HudLayoutMath.Placement placement,
            final HudLayoutMath.Anchor anchor,
            final float af,
            final int color,
            final RuneRarity rarity) {
        g.pose().pushPose();
        try {
            g.pose().translate(px, py, 0.0F);
            g.pose().scale(placement.scale(), placement.scale(), 1.0F);
            boolean right = anchor.isRight();
            float sc = Math.max(0.25F, placement.scale());
            int baseW = Math.max(24, Math.round(chipW / sc));
            int baseH = Math.max(10, Math.round(chipH / sc));
            int maxW = baseW + 18;
            String trimmed = font.plainSubstrByWidth(name, maxW);
            int tw = font.width(trimmed);
            int x = right ? Math.max(0, baseW - tw) : 0;
            int y = anchor.isBottom() ? -10 : baseH + 1;
            if (placement.horizontal()) {
                x = Math.max(0, (baseW - tw) / 2);
            }
            int col = rarity.isKeystone() ? RuneTheme.opaque(rarity.accentColor()) : color;
            GuiDraw.drawTrimmed(g, font, trimmed, x, y, maxW, RuneTheme.scaleAlpha(col, af * 0.9F), true);
        } finally {
            g.pose().popPose();
        }
    }

    /** v0.2.x-compatible chip draw overload (no proc/rarity rim overrides). */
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
        drawChip(g, font, icon, label, px, py, scale, compact, minimal, color, fraction,
                alphaScale, pulse, null, 0.0F, 0, null, 0, style);
    }

    /**
     * Shared chip renderer used by both the in-world HUD and the live WYSIWYG preview in Settings.
     * When {@code icon == null}, renders an overflow {@code +N} / summary chip with a centered label.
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
            @Nullable final Integer procColor,
            final float procStrength,
            final int rarityColor,
            @Nullable final String badge,
            final int badgeColor,
            final ChipStyle style) {
        if (!(alphaScale > 0.01F) || !Float.isFinite(alphaScale)
                || !(scale > 0.05F) || scale > 4.0F
                || !Float.isFinite(px + py + scale + pulse + procStrength)
                || !Double.isFinite(fraction)) {
            return;
        }
        g.pose().pushPose();
        try {
            g.pose().translate(px, py, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            drawChipLocal(g, font, icon, label, compact, minimal, color, fraction,
                    alphaScale, pulse, procColor, procStrength, rarityColor, badge, badgeColor, style);
        } finally {
            g.pose().popPose();
        }
    }

    private static void drawChipLocal(
            final GuiGraphics g,
            final Font font,
            @Nullable final ResourceLocation icon,
            final String label,
            final boolean compact,
            final boolean minimal,
            final int color,
            final double fraction,
            final float alphaScale,
            final float pulse,
            @Nullable final Integer procColor,
            final float procStrength,
            final int rarityColor,
            @Nullable final String badge,
            final int badgeColor,
            final ChipStyle style) {
        int chipW = compact ? COMPACT_S : minimal ? MINI_W : FULL_W;
        int chipH = compact ? COMPACT_S : FULL_H;
        int scaledColor = RuneTheme.scaleAlpha(color, alphaScale);
        float chrome = alphaScale * style.chromeAlpha();
        boolean hasChrome = chrome > 0.005F;
        HudLayoutMath.Skin skin = style.skin() == null ? HudLayoutMath.Skin.ABYSSAL : style.skin();
        boolean ascended = rarityColor != 0
                && ((rarityColor & 0xFFFFFF) == RuneRarity.RELIC.accentColor()
                || (rarityColor & 0xFFFFFF) == RuneRarity.TRANSCENDENT.accentColor());

        int baseBorder = switch (skin) {
            case PRISM -> RuneTheme.BORDER_LIGHT;
            case RELIC -> 0xFF6E5668;
            case ABYSSAL -> RuneTheme.BORDER_MID;
        };
        if (rarityColor != 0) {
            baseBorder = RuneTheme.mixRgb(baseBorder, rarityColor, ascended ? 0.85F : 0.55F);
        }
        int rimCol = pulse > 0.01F ? RuneTheme.mixRgb(baseBorder, color, pulse) : baseBorder;
        if (procStrength > 0.01F && procColor != null) {
            rimCol = RuneTheme.mixRgb(rimCol, procColor, Math.min(1.0F, procStrength * 1.15F));
        }
        int border = RuneTheme.scaleAlpha(rimCol, Math.max(chrome, rarityColor != 0 ? alphaScale * 0.45F : 0.0F));

        // Ready pulse + server-confirmed proc bloom (additive, outside chip bounds).
        if (pulse > 0.01F && !SkyllaClientConfig.reducedMotion()) {
            float spread = (1.0F - pulse) * 10.0F;
            GuiDraw.softGlowAdditive(g, chipW * 0.5F, chipH * 0.5F, chipW + spread * 2.0F,
                    RuneTheme.withAlphaF(color, 0.45F * pulse * alphaScale));
        }
        if (procStrength > 0.01F && procColor != null && !SkyllaClientConfig.reducedMotion()) {
            float spread = 6.0F + (1.0F - procStrength) * 12.0F;
            GuiDraw.softGlowAdditive(g, chipW * 0.5F, chipH * 0.5F, chipW + spread * 2.0F,
                    RuneTheme.withAlphaF(procColor, (ascended ? 0.55F : 0.38F) * procStrength * alphaScale));
        }

        if (hasChrome) {
            switch (skin) {
                case PRISM -> {
                    GuiDraw.rect(g, 0, 0, chipW, chipH, RuneTheme.scaleAlpha(0xE6202838, chrome));
                    GuiDraw.rect(g, 0, chipH - 1, chipW, chipH, border);
                    GuiDraw.rect(g, 0, 0, chipW, 1, RuneTheme.scaleAlpha(rimCol, chrome * 0.35F));
                }
                case RELIC -> {
                    GuiDraw.rect(g, -1, -1, chipW + 1, chipH + 1, RuneTheme.scaleAlpha(0xB808060D, chrome));
                    GuiDraw.rect(g, 0, 0, chipW, chipH, border);
                    GuiDraw.rect(g, 1, 1, chipW - 1, chipH - 1, RuneTheme.scaleAlpha(0xEC1B1422, chrome));
                    GuiDraw.outline(g, 2, 2, chipW - 4, chipH - 4,
                            RuneTheme.scaleAlpha(ascended && rarityColor != 0 ? rarityColor : RuneTheme.BORDER_MID,
                                    chrome * (ascended ? 0.75F : 0.45F)));
                }
                case ABYSSAL -> {
                    GuiDraw.rect(g, -1, -1, chipW + 1, chipH + 1, RuneTheme.scaleAlpha(0xAA08060D, chrome));
                    GuiDraw.rect(g, 0, 0, chipW, chipH, border);
                    GuiDraw.rect(g, 1, 1, chipW - 1, chipH - 1,
                            RuneTheme.scaleAlpha(compact ? 0xE6181422 : 0xE61A1624, chrome));
                }
            }
        } else if (procStrength > 0.02F && procColor != null) {
            // Chromeless HUD still gets a crisp transient proc outline so flashes never vanish at 0% opacity.
            GuiDraw.outline(g, -1, -1, chipW + 2, chipH + 2,
                    RuneTheme.scaleAlpha(procColor, alphaScale * procStrength * 0.85F));
        }

        boolean hasBadge = badge != null && !badge.isEmpty() && badgeColor != 0 && icon != null;
        int badgeW = hasBadge ? font.width(badge) : 0;
        int badgeX = hasBadge ? Math.max(1, chipW - badgeW - 3) : chipW;

        if (!compact) {
            if (icon != null) {
                if (hasChrome && skin != HudLayoutMath.Skin.PRISM) {
                    GuiDraw.rect(g, 1, 1, 2, FULL_H - 1,
                            RuneTheme.scaleAlpha(color, alphaScale * Math.max(0.35F, style.chromeAlpha())));
                } else if (skin == HudLayoutMath.Skin.PRISM) {
                    GuiDraw.rect(g, 2, FULL_H - 2, chipW - 2, FULL_H - 1,
                            RuneTheme.scaleAlpha(color, alphaScale * 0.85F));
                }
                int iconY = minimal ? (FULL_H - 16) / 2 : 2;
                int tint = procStrength > 0.05F && procColor != null
                        ? RuneTheme.mixRgb(0xFFFFFFFF, procColor, procStrength * 0.45F) : 0xFFFFFFFF;
                RuneIconAtlas.drawTinted(g, icon, 3, iconY, 16.0F, RuneTheme.scaleAlpha(tint, alphaScale));
                if (ascended && rarityColor != 0) {
                    // Keystone gem pip on the lower-left of ascended frames.
                    GuiDraw.rect(g, 17, FULL_H - 4, 19, FULL_H - 2, RuneTheme.scaleAlpha(rarityColor, alphaScale));
                }
                if (minimal) {
                    if (style.showProgress()) {
                        GuiDraw.progressBarF(g, 21, 8, MINI_W - 23, 4, fraction, scaledColor,
                                RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                    }
                } else {
                    int timerW = hasBadge ? Math.max(10, badgeX - 23) : FULL_W - 24;
                    drawHudText(g, font, label, 22, 4, timerW, scaledColor, style.textShadow());
                    if (style.showProgress()) {
                        GuiDraw.progressBarF(g, 22, 15, FULL_W - 25, 2, fraction, scaledColor,
                                RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                    }
                }
            } else {
                // Overflow "+N" / summary chip: centered count, no rune icon.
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
                drawHudText(g, font, label, Math.max(1, (COMPACT_S - tw) / 2), 6, COMPACT_S - 2, scaledColor, true);
            }
            if (style.showProgress() && icon != null) {
                double sweep = Math.max(0.0D, Math.min(1.0D, fraction)) * Math.PI * 2.0D;
                if (fraction < 0.999D) {
                    GuiDraw.octagonOutline(g, 12.0F, 11.0F, 9.0F, 1.2F,
                            RuneTheme.scaleAlpha(0xAA3A324E, alphaScale * Math.max(0.30F, style.chromeAlpha())));
                }
                if (sweep > 0.02D) {
                    int segs = Math.max(2, (int) Math.ceil(sweep / (Math.PI / 8.0D)));
                    int ringCol = procStrength > 0.05F && procColor != null
                            ? RuneTheme.mixRgb(color, procColor, procStrength) : color;
                    GuiDraw.arc(g, 12.0F, 11.0F, 9.0F, -Math.PI / 2.0D, -Math.PI / 2.0D + sweep,
                            segs, 1.4F, RuneTheme.scaleAlpha(ringCol, alphaScale));
                }
            }
            if (icon != null && !minimal) {
                int tw = font.width(label);
                int tx = Math.max(1, (COMPACT_S - tw) / 2);
                if (hasChrome) {
                    GuiDraw.rect(g, tx - 1, 15, Math.min(COMPACT_S - 1, tx + tw + 1), 23,
                            RuneTheme.scaleAlpha(0xCC0A0810, chrome));
                }
                drawHudText(g, font, label, tx, 15, COMPACT_S - tx - 1, scaledColor, style.textShadow() || !hasChrome);
            }
        }
        if (hasBadge) {
            int by = compact ? 0 : 0;
            GuiDraw.rect(g, badgeX - 1, by, chipW - 1, by + 9,
                    RuneTheme.scaleAlpha(0xE6100C18, alphaScale * (hasChrome ? 0.95F : 0.80F)));
            g.drawString(font, badge, badgeX + 1, by + 1, RuneTheme.scaleAlpha(badgeColor, alphaScale), false);
        }
    }

    private static void drawHudText(
            final GuiGraphics g, final Font font, final String text,
            final int x, final int y, final int maxW, final int color, final boolean shadow) {
        GuiDraw.drawTrimmed(g, font, text, x, y, maxW, color, shadow);
    }
}
