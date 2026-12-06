package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.GuiDraw;
import com.hardysaint.skylla.client.gui.RuneTheme;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Client ability HUD supporting all four screen corners, 0.75x–1.50x crisp scaling, compact icon-only
 * chips with cooldown arcs, and optional hiding of off-cooldown Aegis. Zero per-tick network traffic:
 * Aegis counts down from event-driven syncs and Bloodrush reads local vanilla potion effects.
 */
public final class SkyllaHudOverlay {
    private static final int FULL_W = HudLayoutMath.BASE_CHIP_W;
    private static final int FULL_H = HudLayoutMath.BASE_CHIP_H;
    private static final int COMPACT_S = HudLayoutMath.COMPACT_CHIP_SIZE;

    private static boolean wasAegisCooling;
    private static long aegisReadyFlashAtMs;

    private SkyllaHudOverlay() {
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
        boolean requireActivation = economy.requireActivation();
        long now = mc.level.getGameTime();

        Integer aegisTicks = null;
        if (profile.isEffectivelyActive(SkyllaRunes.AEGIS_ID, requireActivation)
                && economy.isRuneEnabled(SkyllaRunes.AEGIS_ID)
                && ClientRuneStatusCache.isSynced()) {
            long rem = ClientRuneStatusCache.remainingAegisCooldownTicks(now);
            if (rem > 0L) {
                wasAegisCooling = true;
            } else if (wasAegisCooling) {
                wasAegisCooling = false;
                aegisReadyFlashAtMs = Util.getMillis();
            }
            if (rem > 0L || SkyllaClientConfig.hudShowReadyAegis()) {
                aegisTicks = (int) Math.min(Integer.MAX_VALUE, rem);
            }
        } else {
            wasAegisCooling = false;
        }

        Integer surgeTicks = null;
        if (profile.isEffectivelyActive(SkyllaRunes.BLOODRUSH_ID, requireActivation)
                && economy.isRuneEnabled(SkyllaRunes.BLOODRUSH_ID)) {
            int surge = HudStatusMath.surgeRemainingTicks(
                    mc.player.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED),
                    mc.player.getEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST),
                    tuning.bloodrushSpeedAmplifier(),
                    tuning.bloodrushStrengthAmplifier(),
                    tuning.bloodrushDurationTicks());
            if (surge > 0) {
                surgeTicks = surge;
            }
        }

        int stack = (aegisTicks != null ? 1 : 0) + (surgeTicks != null ? 1 : 0);
        if (stack == 0) {
            return;
        }

        boolean compact = SkyllaClientConfig.hudCompact();
        HudLayoutMath.Placement placement = HudLayoutMath.compute(
                event.getWindow().getGuiScaledWidth(),
                event.getWindow().getGuiScaledHeight(),
                SkyllaClientConfig.hudAnchor(),
                SkyllaClientConfig.hudOffsetX(),
                SkyllaClientConfig.hudOffsetY(),
                SkyllaClientConfig.hudScale(),
                stack,
                compact);
        float scale = placement.scale();

        GuiGraphics g = event.getGuiGraphics();
        long sinceFlash = Util.getMillis() - aegisReadyFlashAtMs;
        boolean flashReady = !SkyllaClientConfig.reducedMotion() && sinceFlash >= 0L && sinceFlash < 900L
                && ((sinceFlash / 150L) % 2L == 0L);

        int index = 0;
        if (aegisTicks != null) {
            RuneDefinition def = RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElse(null);
            if (def != null) {
                boolean ready = aegisTicks == 0;
                Component label = ready
                        ? Component.translatable("gui.skylla.hud.ready")
                        : Component.literal(HudStatusMath.formatSeconds(aegisTicks));
                double fraction = ready
                        ? 1.0D
                        : HudStatusMath.progressFraction(aegisTicks, tuning.aegisCooldownTicks());
                drawChip(g, mc, def.icon(), label, placement, index++, scale, compact,
                        flashReady ? RuneTheme.TEXT_PRIMARY : ready ? RuneTheme.STATUS_ACTIVE : RuneTheme.COIN_GOLD,
                        fraction);
            }
        }
        if (surgeTicks != null) {
            RuneDefinition def = RuneRegistry.get(SkyllaRunes.BLOODRUSH_ID).orElse(null);
            if (def != null) {
                double fraction = HudStatusMath.progressFraction(
                        surgeTicks, tuning.bloodrushDurationTicks());
                drawChip(g, mc, def.icon(),
                        Component.literal(HudStatusMath.formatSeconds(surgeTicks)),
                        placement, index, scale, compact, 0xFFFF7A52, fraction);
            }
        }
    }

    private static void drawChip(
            final GuiGraphics g,
            final Minecraft mc,
            final ResourceLocation icon,
            final Component label,
            final HudLayoutMath.Placement placement,
            final int index,
            final float scale,
            final boolean compact,
            final int color,
            final double fraction) {
        int px = placement.x();
        int py = placement.chipY(index);
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        if (!compact) {
            g.fill(-1, -1, FULL_W + 1, FULL_H + 1, 0xAA08060D);
            g.fill(0, 0, FULL_W, FULL_H, RuneTheme.BORDER_MID);
            g.fill(1, 1, FULL_W - 1, FULL_H - 1, 0xE61A1624);
            g.fill(1, 1, 2, FULL_H - 1, color);
            RuneTheme.drawRuneIcon16(g, icon, 3, 2);
            GuiDraw.drawTrimmed(g, mc.font, label, 22, 4, FULL_W - 24, color, false);
            GuiDraw.progressBar(g, 22, 15, FULL_W - 25, 2, fraction, color, RuneTheme.BORDER_MID);
        } else {
            g.fill(-1, -1, COMPACT_S + 1, COMPACT_S + 1, 0xAA08060D);
            g.fill(0, 0, COMPACT_S, COMPACT_S, RuneTheme.BORDER_MID);
            g.fill(1, 1, COMPACT_S - 1, COMPACT_S - 1, 0xE6181422);
            RuneTheme.drawRuneIcon16(g, icon, 4, 3);
            g.flush();
            double sweep = Math.max(0.0D, Math.min(1.0D, fraction)) * Math.PI * 2.0D;
            if (fraction < 0.999D) {
                GuiDraw.octagonOutline(g, 12.0F, 11.0F, 9.0F, 1.2F, 0xAA3A324E);
            }
            if (sweep > 0.05D) {
                GuiDraw.arc(g, 12.0F, 11.0F, 9.0F, -Math.PI / 2.0D, -Math.PI / 2.0D + sweep, 12, 1.4F, color);
            }
            String timer = label.getString();
            int tw = mc.font.width(timer);
            g.fill((COMPACT_S - tw) / 2 - 1, 15, (COMPACT_S + tw) / 2 + 1, 23, 0xCC0A0810);
            g.drawString(mc.font, timer, (COMPACT_S - tw) / 2, 15, color, false);
        }
        g.pose().popPose();
    }
}
