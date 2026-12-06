package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.RuneTheme;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Compact client HUD above the right end of the hotbar showing active Aegis readiness/cooldown and
 * active Bloodrush surge time. Zero per-tick network traffic: Aegis counts down from event-driven syncs
 * and Bloodrush reads local vanilla potion effects.
 */
public final class SkyllaHudOverlay {
    private static final int CHIP_W = 68;
    private static final int CHIP_H = 20;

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
            aegisTicks = (int) Math.min(Integer.MAX_VALUE, rem);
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

        if (aegisTicks == null && surgeTicks == null) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        int screenW = event.getWindow().getGuiScaledWidth();
        int screenH = event.getWindow().getGuiScaledHeight();
        int x = Math.max(4, Math.min(screenW - CHIP_W - 4, screenW - CHIP_W - 8 + SkyllaClientConfig.hudOffsetX()));
        int baseY = screenH - 44 + SkyllaClientConfig.hudOffsetY();

        int stack = (aegisTicks != null ? 1 : 0) + (surgeTicks != null ? 1 : 0);
        int y = Math.max(4, baseY - (stack - 1) * (CHIP_H + 2));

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
                drawChip(g, mc, def.icon(), label, x, y,
                        ready ? RuneTheme.STATUS_ACTIVE : RuneTheme.COIN_GOLD, fraction);
                y += CHIP_H + 2;
            }
        }
        if (surgeTicks != null) {
            RuneDefinition def = RuneRegistry.get(SkyllaRunes.BLOODRUSH_ID).orElse(null);
            if (def != null) {
                double fraction = HudStatusMath.progressFraction(
                        surgeTicks, tuning.bloodrushDurationTicks());
                drawChip(g, mc, def.icon(),
                        Component.literal(HudStatusMath.formatSeconds(surgeTicks)).withStyle(ChatFormatting.RED),
                        x, y, 0xFFFF7A52, fraction);
            }
        }
    }

    private static void drawChip(
            final GuiGraphics g,
            final Minecraft mc,
            final net.minecraft.resources.ResourceLocation icon,
            final Component label,
            final int x,
            final int y,
            final int color,
            final double fraction) {
        g.fill(x, y, x + CHIP_W, y + CHIP_H, 0xCC0D0B12);
        g.fill(x + 1, y + 1, x + CHIP_W - 1, y + CHIP_H - 1, 0xCC1D1A26);
        RuneTheme.drawRuneIcon16(g, icon, x + 2, y + 2);
        g.drawString(mc.font, label, x + 21, y + 4, color, false);
        int barW = CHIP_W - 24;
        g.fill(x + 21, y + 15, x + 21 + barW, y + 17, RuneTheme.BORDER_MID);
        int filled = (int) Math.round(barW * fraction);
        if (filled > 0) {
            g.fill(x + 21, y + 15, x + 21 + filled, y + 17, color);
        }
    }
}
