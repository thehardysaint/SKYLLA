package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.GuiDraw;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client ability HUD supporting all four screen corners, 0.75x–1.50x crisp scaling, compact icon-only
 * chips with cooldown arcs, and optional display of ready cooldowns.
 *
 * <p>v0.2.1: resolves up to four live chips across <em>all</em> active rune families — timed surges
 * (Bloodrush, Reaper, Frenzy, Tailwind), Berserker rage stance, and family cooldowns (Aegis, Undying,
 * Tempest, Soulbolt, Sunder, Wither). Zero per-tick network traffic.</p>
 */
public final class SkyllaHudOverlay {
    private static final int FULL_W = HudLayoutMath.BASE_CHIP_W;
    private static final int FULL_H = HudLayoutMath.BASE_CHIP_H;
    private static final int COMPACT_S = HudLayoutMath.COMPACT_CHIP_SIZE;
    private static final int MAX_CHIPS = 4;

    private static final Set<ResourceLocation> coolingFamilies = new HashSet<>();
    private static long readyFlashAtMs = Long.MIN_VALUE;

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
        long now = mc.level.getGameTime();

        List<ResourceLocation> effective = RuneLoadout.resolveEffective(
                profile.ownedRunes(), profile.activeRunes(), economy.requireActivation(),
                id -> RuneRegistry.contains(id) && economy.isRuneEnabled(id));
        List<RuneLiveStatus.Entry> all = RuneLiveStatus.collect(
                effective,
                tuning,
                ClientRuneStatusCache.isSynced(),
                now,
                mc.player::getEffect,
                mc.player.getHealth(),
                mc.player.getMaxHealth(),
                SkyllaClientConfig.hudShowReadyCooldowns());
        if (all.isEmpty()) {
            coolingFamilies.clear();
            return;
        }
        List<RuneLiveStatus.Entry> chips = all.size() > MAX_CHIPS ? all.subList(0, MAX_CHIPS) : all;

        // Flash once when any tracked family cooldown finishes.
        Set<ResourceLocation> nowCooling = new HashSet<>();
        boolean becameReady = false;
        for (RuneLiveStatus.Entry e : all) {
            if (e.kind() != RuneLiveStatus.Kind.COOLDOWN) {
                continue;
            }
            if (!e.ready()) {
                nowCooling.add(e.familyId());
            } else if (coolingFamilies.remove(e.familyId())) {
                becameReady = true;
            }
        }
        coolingFamilies.clear();
        coolingFamilies.addAll(nowCooling);
        if (becameReady) {
            readyFlashAtMs = Util.getMillis();
        }
        long sinceFlash = Util.getMillis() - readyFlashAtMs;
        boolean flashReady = !SkyllaClientConfig.reducedMotion() && sinceFlash >= 0L && sinceFlash < 900L
                && ((sinceFlash / 150L) % 2L == 0L);

        boolean compact = SkyllaClientConfig.hudCompact();
        HudLayoutMath.Placement placement = HudLayoutMath.compute(
                event.getWindow().getGuiScaledWidth(),
                event.getWindow().getGuiScaledHeight(),
                SkyllaClientConfig.hudAnchor(),
                SkyllaClientConfig.hudOffsetX(),
                SkyllaClientConfig.hudOffsetY(),
                SkyllaClientConfig.hudScale(),
                chips.size(),
                compact);
        float scale = placement.scale();
        GuiGraphics g = event.getGuiGraphics();

        for (int i = 0; i < chips.size(); i++) {
            RuneLiveStatus.Entry entry = chips.get(i);
            RuneDefinition def = RuneRegistry.get(entry.runeId()).orElse(null);
            if (def == null) {
                continue;
            }
            Component label = labelFor(entry);
            int color = colorFor(entry, def, flashReady);
            ResourceLocation icon = RuneUiStateCache.checkedIcon(def.icon());
            drawChip(g, mc, icon, label, placement, i, scale, compact, color, entry.fraction());
        }
    }

    private static Component labelFor(final RuneLiveStatus.Entry entry) {
        return switch (entry.kind()) {
            case STANCE -> Component.translatable("gui.skylla.hud.rage");
            case SURGE -> Component.literal(HudStatusMath.formatSeconds(entry.remainingTicks()));
            case COOLDOWN -> entry.ready()
                    ? Component.translatable("gui.skylla.hud.ready")
                    : Component.literal(HudStatusMath.formatSeconds(entry.remainingTicks()));
        };
    }

    private static int colorFor(
            final RuneLiveStatus.Entry entry, final RuneDefinition def, final boolean flashReady) {
        if (entry.kind() == RuneLiveStatus.Kind.STANCE) {
            return 0xFFFF6B4A;
        }
        if (entry.kind() == RuneLiveStatus.Kind.SURGE) {
            return RuneTheme.opaque(def.accentColor());
        }
        if (entry.ready()) {
            return flashReady ? RuneTheme.TEXT_PRIMARY : RuneTheme.STATUS_ACTIVE;
        }
        return RuneTheme.COIN_GOLD;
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
