package com.hardysaint.skylla.client;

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
 * Client ability HUD supporting all four screen corners, 0.75x–1.50x crisp scaling, compact icon-only
 * chips with cooldown arcs, and optional display of ready cooldowns.
 *
 * <p>v0.2.2: per-game-tick memoization of effective loadout & live entries (zero per-frame list/sort/
 * set/Component allocations at 120+ FPS), sub-tick continuous countdowns &amp; drain sweeps, spring-eased
 * chip entrance/reflow/exit, and smooth per-family ready pulse rings (honoring Reduced Motion).</p>
 */
public final class SkyllaHudOverlay {
    private static final int FULL_W = HudLayoutMath.BASE_CHIP_W;
    private static final int FULL_H = HudLayoutMath.BASE_CHIP_H;
    private static final int COMPACT_S = HudLayoutMath.COMPACT_CHIP_SIZE;
    private static final int MAX_CHIPS = 4;
    private static final int MAX_TRACKED_CHIPS = 8;
    private static final long READY_PULSE_MS = 800L;

    private static final String READY_PLAIN = Component.translatable("gui.skylla.hud.ready").getString();
    private static final String RAGE_PLAIN = Component.translatable("gui.skylla.hud.rage").getString();

    private static final Set<ResourceLocation> coolingFamilies = new HashSet<>();
    private static final Set<ResourceLocation> prevCoolingScratch = new HashSet<>();
    private static final Map<ResourceLocation, Long> readyPulseAtMs = new LinkedHashMap<>();
    private static final Map<ResourceLocation, ChipAnim> chipAnims = new LinkedHashMap<>();
    private static final List<ChipAnim> drawList = new ArrayList<>(MAX_TRACKED_CHIPS);

    // Per-tick memoization keys
    private static long memoProfileRevision = Long.MIN_VALUE;
    @Nullable
    private static ClientEconomySnapshot memoEconomy;
    private static boolean memoStatusSynced;
    private static boolean memoShowReady;
    @Nullable
    private static List<ResourceLocation> memoEffective;
    private static long memoGameTime = Long.MIN_VALUE;
    private static int memoHealthBits;
    private static int memoMaxHealthBits;
    private static List<RuneLiveStatus.Entry> memoEntries = List.of();

    private static final class ChipAnim {
        final ResourceLocation runeId;
        final UiAnimMath.Spring appear = new UiAnimMath.Spring(0.0F);
        final UiAnimMath.Spring ySpring;
        boolean present = true;
        RuneLiveStatus.Entry entry;

        ChipAnim(final ResourceLocation runeId, final RuneLiveStatus.Entry entry, final float initialY) {
            this.runeId = runeId;
            this.entry = entry;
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
        memoEconomy = null;
        memoEffective = null;
        memoGameTime = Long.MIN_VALUE;
        memoEntries = List.of();
    }

    @SubscribeEvent
    public static void onRenderOverlay(final RenderGuiOverlayEvent.Post event) {
        if (!VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id()) || !SkyllaClientConfig.hudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null
                || mc.options.hideGui || mc.player.isSpectator()) {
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

        if (all.isEmpty()) {
            coolingFamilies.clear();
            readyPulseAtMs.clear();
        } else {
            // Reuse scratch sets instead of allocating two HashSets per frame. Any family that was
            // cooling last observation and is no longer cooling (and whose synced timer truly expired)
            // pulses — even if ready chips are hidden or the rune was unequipped after expiry.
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
        HudLayoutMath.Anchor anchor = SkyllaClientConfig.hudAnchor();
        int chipCount = Math.min(MAX_CHIPS, all.size());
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
                compact);
        float scale = placement.scale();

        // Mark tracked chips present/absent and assign target Y slots.
        for (ChipAnim anim : chipAnims.values()) {
            anim.present = false;
        }
        for (int i = 0; i < chipCount; i++) {
            RuneLiveStatus.Entry entry = all.get(i);
            float targetY = placement.chipY(i);
            ChipAnim anim = chipAnims.get(entry.runeId());
            if (anim == null) {
                if (chipAnims.size() >= MAX_TRACKED_CHIPS) {
                    evictOldestAbsent();
                }
                anim = new ChipAnim(entry.runeId(), entry, targetY);
                if (reduced) {
                    anim.appear.snap(1.0F);
                }
                chipAnims.put(entry.runeId(), anim);
            }
            anim.entry = entry;
            anim.present = true;
            if (reduced) {
                anim.ySpring.snap(targetY);
                anim.appear.snap(1.0F);
            } else {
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
        int slideDir = anchor.isRight() ? 1 : -1;
        for (ChipAnim anim : drawList) {
            RuneDefinition def = RuneRegistry.get(anim.runeId).orElse(null);
            if (def == null) {
                continue;
            }
            RuneLiveStatus.Entry entry = anim.entry;
            double smoothRem = smoothRemaining(entry, partialTick, paused, curGameTime);
            boolean isReady = entry.ready() || (entry.kind() == RuneLiveStatus.Kind.COOLDOWN && smoothRem <= 0.0D);
            String label = labelFor(entry, isReady, smoothRem);
            double fraction = switch (entry.kind()) {
                case STANCE -> entry.fraction();
                case SURGE -> HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
                case COOLDOWN -> isReady ? 1.0D
                        : HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
            };

            float pulse = 0.0F;
            Long pulseStart = readyPulseAtMs.get(entry.familyId());
            if (pulseStart != null && !reduced) {
                long age = nowMs - pulseStart;
                if (age >= 0L && age < READY_PULSE_MS) {
                    pulse = 1.0F - (float) age / (float) READY_PULSE_MS;
                }
            }
            int color = colorFor(entry, def, isReady, pulse);
            ResourceLocation icon = RuneUiStateCache.checkedIcon(def.icon());
            float appear = Math.max(0.0F, Math.min(1.0F, anim.appear.value()));
            float slideX = (1.0F - UiAnimMath.easeOutCubic(appear)) * 14.0F * slideDir * scale;
            drawChip(g, mc, icon, label, placement.x() + slideX, anim.ySpring.value(),
                    scale, compact, color, fraction, appear, pulse);
        }
    }

    private static List<RuneLiveStatus.Entry> collectMemoized(
            final Minecraft mc,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy,
            final AbilityTuning tuning,
            final long now) {
        boolean statusSynced = ClientRuneStatusCache.isSynced();
        boolean showReady = SkyllaClientConfig.hudShowReadyCooldowns();
        if (memoEffective == null || profile.revision() != memoProfileRevision
                || economy != memoEconomy || statusSynced != memoStatusSynced) {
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
                && statusSynced == memoStatusSynced && showReady == memoShowReady) {
            return memoEntries;
        }
        memoProfileRevision = profile.revision();
        memoEconomy = economy;
        memoStatusSynced = statusSynced;
        memoShowReady = showReady;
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
                showReady);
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
            final RuneLiveStatus.Entry entry, final boolean ready, final double smoothRem) {
        return switch (entry.kind()) {
            case STANCE -> RAGE_PLAIN;
            case SURGE -> HudStatusMath.formatSecondsContinuous(smoothRem);
            case COOLDOWN -> ready ? READY_PLAIN : HudStatusMath.formatSecondsContinuous(smoothRem);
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

    private static void drawChip(
            final GuiGraphics g,
            final Minecraft mc,
            final ResourceLocation icon,
            final String label,
            final float px,
            final float py,
            final float scale,
            final boolean compact,
            final int color,
            final double fraction,
            final float alphaScale,
            final float pulse) {
        if (alphaScale <= 0.01F) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        int scaledColor = RuneTheme.scaleAlpha(color, alphaScale);
        int border = RuneTheme.scaleAlpha(
                pulse > 0.01F ? RuneTheme.mixRgb(RuneTheme.BORDER_MID, color, pulse) : RuneTheme.BORDER_MID, alphaScale);
        if (pulse > 0.01F) {
            float spread = (1.0F - pulse) * 10.0F;
            float size = (compact ? COMPACT_S : FULL_W) + spread * 2.0F;
            GuiDraw.softGlowAdditive(g, (compact ? COMPACT_S : FULL_W) * 0.5F,
                    (compact ? COMPACT_S : FULL_H) * 0.5F, size,
                    RuneTheme.withAlphaF(color, 0.45F * pulse * alphaScale));
        }

        if (!compact) {
            GuiDraw.rect(g, -1, -1, FULL_W + 1, FULL_H + 1, RuneTheme.scaleAlpha(0xAA08060D, alphaScale));
            GuiDraw.rect(g, 0, 0, FULL_W, FULL_H, border);
            GuiDraw.rect(g, 1, 1, FULL_W - 1, FULL_H - 1, RuneTheme.scaleAlpha(0xE61A1624, alphaScale));
            GuiDraw.rect(g, 1, 1, 2, FULL_H - 1, scaledColor);
            RuneIconAtlas.drawTinted(g, icon, 3, 2, 16.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, alphaScale));
            GuiDraw.drawTrimmed(g, mc.font, label, 22, 4, FULL_W - 24, scaledColor, false);
            GuiDraw.progressBarF(g, 22, 15, FULL_W - 25, 2, fraction, scaledColor,
                    RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, alphaScale));
        } else {
            GuiDraw.rect(g, -1, -1, COMPACT_S + 1, COMPACT_S + 1, RuneTheme.scaleAlpha(0xAA08060D, alphaScale));
            GuiDraw.rect(g, 0, 0, COMPACT_S, COMPACT_S, border);
            GuiDraw.rect(g, 1, 1, COMPACT_S - 1, COMPACT_S - 1, RuneTheme.scaleAlpha(0xE6181422, alphaScale));
            RuneIconAtlas.drawTinted(g, icon, 4, 3, 16.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, alphaScale));
            double sweep = Math.max(0.0D, Math.min(1.0D, fraction)) * Math.PI * 2.0D;
            if (fraction < 0.999D) {
                GuiDraw.octagonOutline(g, 12.0F, 11.0F, 9.0F, 1.2F,
                        RuneTheme.scaleAlpha(0xAA3A324E, alphaScale));
            }
            if (sweep > 0.02D) {
                int segs = Math.max(2, (int) Math.ceil(sweep / (Math.PI / 8.0D)));
                GuiDraw.arc(g, 12.0F, 11.0F, 9.0F, -Math.PI / 2.0D, -Math.PI / 2.0D + sweep, segs, 1.4F, scaledColor);
            }
            int tw = mc.font.width(label);
            GuiDraw.rect(g, (COMPACT_S - tw) / 2 - 1, 15, (COMPACT_S + tw) / 2 + 1, 23,
                    RuneTheme.scaleAlpha(0xCC0A0810, alphaScale));
            g.drawString(mc.font, label, (COMPACT_S - tw) / 2, 15, scaledColor, false);
        }
        g.pose().popPose();
    }
}
