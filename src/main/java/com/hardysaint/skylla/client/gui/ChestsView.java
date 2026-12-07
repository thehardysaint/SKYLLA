package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.tree.StarfieldMath;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v0.2.0 Rune Chests: rich tier selector cards, scissored exact odds breakdown, responsive layout,
 * and an animated constellation-style reveal celebration with a one-click jump to inspect unlocked runes.
 */
public final class ChestsView implements MenuView {
    private static final int CHEST_OPEN_CLIENT_COOLDOWN_TICKS = 6;
    private static final long REVEAL_ANIM_MS = 3_400L;
    private static final int ODDS_ROW_STEP = 13;

    private record OddsRow(
            @Nullable ResourceLocation icon, Component text, int color,
            boolean owned, @Nullable String rightTag, int rightColor) {
    }

    private final RuneMenuScreen host;
    private Rect area = new Rect(0, 0, 0, 0);
    private Rect selectorRect = new Rect(0, 0, 0, 0);
    private Rect detailRect = new Rect(0, 0, 0, 0);
    private boolean horizontalTiers;
    private List<S2CSyncEconomyPacket.ChestTierInfo> tiers = List.of();
    @Nullable
    private ResourceLocation selectedTierId;

    private RuneMenuButton openButton;
    @Nullable
    private RuneMenuButton inspectRevealButton;
    private int cooldownTicks;

    private double tierScroll;
    private double oddsScroll;
    private double maxOddsScroll;
    private int oddsTop;
    private int oddsBottom;
    private List<OddsRow> oddsRows = List.of();
    private String oddsKey = "";

    private final Map<ResourceLocation, ResourceLocation> resolvedIcons = new HashMap<>();
    @Nullable
    private S2CChestOpenedPacket animatedReveal;
    @Nullable
    private S2CChestOpenedPacket lastSeenRevealPacket;
    private long revealStartMs;
    private boolean revealSoundPlayed;

    public ChestsView(final RuneMenuScreen host) {
        this.host = host;
    }

    @Override
    public void init(final RuneMenuScreen hostScreen, final Rect contentArea) {
        this.area = contentArea;
        horizontalTiers = area.w() < 350;
        refreshTiers();

        if (horizontalTiers) {
            int selH = 40;
            selectorRect = new Rect(area.x(), area.y(), area.w(), selH);
            detailRect = new Rect(area.x(), area.y() + selH + 4, area.w(), area.h() - selH - 4);
        } else {
            int selW = Math.max(136, Math.min(196, (int) (area.w() * 0.32)));
            selectorRect = new Rect(area.x(), area.y(), selW, area.h());
            detailRect = new Rect(area.x() + selW + 4, area.y(), area.w() - selW - 4, area.h());
        }

        openButton = host.addViewWidget(new RuneMenuButton(
                detailRect.x() + 8, detailRect.bottom() - 25, Math.max(40, detailRect.w() - 16), 18,
                Component.empty(), RuneTheme.COIN_GOLD, this::openSelectedChest));
        layoutRevealButton();
        oddsKey = "";
    }

    private void layoutRevealButton() {
        if (inspectRevealButton == null) {
            inspectRevealButton = host.addViewWidget(new RuneMenuButton(
                    0, 0, 74, 14, Component.translatable("gui.skylla.chest.inspect_rune"),
                    RuneTheme.STATUS_ACTIVE, () -> {
                        if (animatedReveal != null && animatedReveal.runeUnlocked() && animatedReveal.runeId() != null) {
                            ResourceLocation runeId = animatedReveal.runeId();
                            dismissReveal();
                            host.focusTreeNode(runeId, true);
                        }
                    }).tooltip(Component.translatable("gui.skylla.chest.inspect_rune.tip")));
        } else {
            host.ensureViewWidget(inspectRevealButton);
        }
        boolean show = isRevealAnimating() && animatedReveal != null && animatedReveal.runeUnlocked()
                && detailRect.h() >= 120;
        inspectRevealButton.visible = show;
        if (show) {
            int bw = Math.min(96, Math.max(60, detailRect.w() - 24));
            inspectRevealButton.setBounds(detailRect.centerX() - bw / 2, openButton.getY() - 20, bw, 14);
        }
    }

    private void refreshTiers() {
        ClientEconomySnapshot economy = host.economy();
        tiers = economy.synced() ? economy.chestTiers() : List.of();
        if (tiers.isEmpty()) {
            selectedTierId = null;
        } else if (selectedTierId == null || tiers.stream().noneMatch(t -> t.id().equals(selectedTierId))) {
            selectedTierId = tiers.get(0).id();
        }
        tierScroll = Mth.clamp(tierScroll, 0.0D, maxTierScroll());
    }

    @Nullable
    private S2CSyncEconomyPacket.ChestTierInfo selectedTier() {
        if (selectedTierId == null) return null;
        for (S2CSyncEconomyPacket.ChestTierInfo t : tiers) {
            if (t.id().equals(selectedTierId)) return t;
        }
        return null;
    }

    private ResourceLocation chestIcon(final S2CSyncEconomyPacket.ChestTierInfo tier) {
        return resolvedIcons.computeIfAbsent(tier.id(), id -> {
            ResourceLocation preferred = tier.icon();
            return Minecraft.getInstance().getResourceManager().getResource(preferred).isPresent()
                    ? preferred : RuneTheme.UNKNOWN_RUNE_ICON;
        });
    }

    private double maxTierScroll() {
        if (horizontalTiers) {
            int w = tiers.size() * 130;
            return Math.max(0.0D, w - selectorRect.w());
        }
        int h = tiers.size() * 48;
        return Math.max(0.0D, h - selectorRect.h());
    }

    private void openSelectedChest() {
        S2CSyncEconomyPacket.ChestTierInfo tier = selectedTier();
        if (tier != null && cooldownTicks == 0) {
            SkyllaNetwork.CHANNEL.sendToServer(new C2SOpenChestPacket(tier.id()));
            cooldownTicks = CHEST_OPEN_CLIENT_COOLDOWN_TICKS;
        }
    }

    private boolean isRevealAnimating() {
        long window = SkyllaClientConfig.reducedMotion() ? REVEAL_ANIM_MS + 3_000L : REVEAL_ANIM_MS;
        return animatedReveal != null && Util.getMillis() - revealStartMs <= window;
    }

    private void dismissReveal() {
        animatedReveal = null;
        if (inspectRevealButton != null) inspectRevealButton.visible = false;
    }

    @Override
    public void tick() {
        if (cooldownTicks > 0) cooldownTicks--;
        refreshTiers();

        ClientEconomyCache.ChestReveal latest = ClientEconomyCache.lastChestReveal();
        if (latest != null && !latest.packet().equals(lastSeenRevealPacket)) {
            lastSeenRevealPacket = latest.packet();
            // Follow the reveal's actual tier even if the user clicked another tier during the round-trip.
            if (tiers.stream().anyMatch(t -> t.id().equals(latest.packet().tierId()))) {
                selectedTierId = latest.packet().tierId();
            }
            if (selectedTierId != null && selectedTierId.equals(latest.packet().tierId())) {
                animatedReveal = latest.packet();
                revealStartMs = Util.getMillis();
                revealSoundPlayed = false;
            }
        }
        if (animatedReveal != null && !revealSoundPlayed) {
            revealSoundPlayed = true;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    animatedReveal.runeUnlocked() ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE
                            : SoundEvents.EXPERIENCE_ORB_PICKUP,
                    animatedReveal.runeUnlocked() ? 1.15F : 1.3F));
        }
        if (animatedReveal != null && !isRevealAnimating()) {
            dismissReveal();
        }
        updateOpenButton();
        layoutRevealButton();
    }

    private void updateOpenButton() {
        ClientEconomySnapshot economy = host.economy();
        ClientRuneSnapshot profile = host.profile();
        S2CSyncEconomyPacket.ChestTierInfo tier = selectedTier();
        openButton.active = false;
        if (!economy.synced() || profile.revision() < 0L) {
            openButton.setMessage(Component.translatable("gui.skylla.syncing"));
        } else if (!economy.chestsEnabled()) {
            openButton.setMessage(Component.translatable("gui.skylla.chest.disabled"));
        } else if (tier == null) {
            openButton.setMessage(Component.empty());
        } else if (!tier.enabled()) {
            openButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
        } else if (tier.effectiveTotalWeight(economy::isRuneEligibleForChests) <= 0L) {
            openButton.setMessage(Component.translatable("gui.skylla.chest.empty_table"));
        } else if (profile.runicCoins() < tier.price()) {
            openButton.setMessage(Component.translatable("gui.skylla.store.need_more",
                    CoinFormat.compact(tier.price() - profile.runicCoins())));
        } else if (cooldownTicks > 0) {
            openButton.setMessage(Component.translatable("gui.skylla.chest.opening"));
        } else {
            openButton.setMessage(tier.price() == 0L
                    ? Component.translatable("gui.skylla.chest.open_free")
                    : Component.translatable("gui.skylla.chest.open_for", CoinFormat.exact(tier.price())));
            openButton.active = true;
        }
    }

    @Override
    public Component headerSubtitle() {
        return Component.translatable("gui.skylla.chest.subtitle");
    }

    @Override
    public List<Component> footerHints() {
        return List.of(Component.translatable("gui.skylla.chest.hint"));
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        updateOpenButton();
        renderTierSelector(g, mouseX, mouseY);
        renderDetails(g, mouseX, mouseY);
    }

    private void renderTierSelector(final GuiGraphics g, final int mouseX, final int mouseY) {
        RuneTheme.drawInset(g, selectorRect.x(), selectorRect.y(), selectorRect.w(), selectorRect.h(),
                false, 0xFF100D18);
        ClientEconomySnapshot economy = host.economy();
        ClientRuneSnapshot profile = host.profile();
        Font font = host.uiFont();

        GuiDraw.withScissor(g, selectorRect.x() + 1, selectorRect.y() + 1,
                selectorRect.right() - 1, selectorRect.bottom() - 1, () -> {
            if (tiers.isEmpty()) {
                GuiDraw.drawTrimmed(g, font, Component.translatable(!economy.synced()
                                ? "gui.skylla.syncing" : "gui.skylla.chest.empty"),
                        selectorRect.x() + 8, selectorRect.y() + 8, selectorRect.w() - 16, RuneTheme.TEXT_MUTED);
            }
            for (int i = 0; i < tiers.size(); i++) {
                S2CSyncEconomyPacket.ChestTierInfo tier = tiers.get(i);
                int cw = horizontalTiers ? 126 : selectorRect.w() - (maxTierScroll() > 0.0D ? 7 : 4);
                int cx = horizontalTiers ? selectorRect.x() + 2 + i * 130 - (int) tierScroll : selectorRect.x() + 2;
                int cy = horizontalTiers ? selectorRect.y() + 2 : selectorRect.y() + 2 + i * 48 - (int) tierScroll;
                int ch = horizontalTiers ? selectorRect.h() - 4 : 45;
                if (cx + cw <= selectorRect.x() || cx >= selectorRect.right()
                        || cy + ch <= selectorRect.y() || cy >= selectorRect.bottom()) {
                    continue;
                }
                boolean sel = tier.id().equals(selectedTierId);
                boolean hov = GuiDraw.inside(mouseX, mouseY, cx, cy, cw, ch);
                int bg = sel ? RuneTheme.ROW_SELECTED : hov ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
                g.fill(cx, cy, cx + cw, cy + ch, sel ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.BORDER_MID);
                g.fill(cx + 1, cy + 1, cx + cw - 1, cy + ch - 1, bg);
                RuneTheme.drawRuneIcon32(g, chestIcon(tier), cx + 4, cy + (ch - 32) / 2);
                int tx = cx + 40;
                int tw = Math.max(16, cw - 44);
                int nameCol = tier.enabled() ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.TEXT_LOCKED;
                GuiDraw.drawTrimmed(g, font, Component.translatable(tier.translationKey()), tx, cy + 5, tw, nameCol);

                double runeChance = tier.effectiveRuneChancePercent(economy::isRuneEligibleForChests);
                String priceStr = CoinFormat.compact(tier.price()) + "c · "
                        + String.format(Locale.ROOT, "%.0f%%", runeChance);
                int priceCol = !tier.enabled() ? RuneTheme.TEXT_LOCKED
                        : profile.runicCoins() >= tier.price() ? RuneTheme.COIN_GOLD : RuneTheme.DANGER;
                GuiDraw.drawTrimmed(g, font, Component.literal(priceStr), tx, cy + 18, tw, priceCol);
                GuiDraw.progressBar(g, tx, cy + 31, tw, 3, runeChance / 100.0D,
                        tier.enabled() ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.STATUS_LOCKED,
                        RuneTheme.PANEL_INNER);
            }
        });

        if (maxTierScroll() > 0.0D && !horizontalTiers) {
            int barX = selectorRect.right() - 4;
            int contentH = tiers.size() * 48;
            g.fill(barX, selectorRect.y(), barX + 2, selectorRect.bottom(), RuneTheme.DIVIDER);
            int thumbH = Math.max(12, (int) ((long) selectorRect.h() * selectorRect.h() / Math.max(1, contentH)));
            int travel = Math.max(1, selectorRect.h() - thumbH);
            int thumbY = selectorRect.y() + (int) Math.round((tierScroll / maxTierScroll()) * travel);
            g.fill(barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }
    }

    private void rebuildOddsIfNeeded(final S2CSyncEconomyPacket.ChestTierInfo tier) {
        ClientEconomySnapshot economy = host.economy();
        ClientRuneSnapshot profile = host.profile();
        String key = tier.id() + "|" + profile.revision() + "|" + System.identityHashCode(economy);
        if (key.equals(oddsKey)) {
            return;
        }
        oddsKey = key;
        List<OddsRow> rows = new ArrayList<>();
        long total = tier.effectiveTotalWeight(economy::isRuneEligibleForChests);
        if (total > 0L) {
            for (var entry : tier.eligibleRuneWeights(economy::isRuneEligibleForChests).entrySet()) {
                RuneDefinition rune = RuneRegistry.get(entry.getKey()).orElse(null);
                if (rune == null) continue;
                boolean owned = profile.ownsEqualOrHigherTier(rune.id());
                String pct = String.format(Locale.ROOT, "%.1f%%", entry.getValue() * 100.0D / total);
                rows.add(new OddsRow(rune.icon(),
                        Component.translatable(rune.translationKey()),
                        RuneTheme.opaque(rune.rarity().accentColor()),
                        owned, pct, RuneTheme.TEXT_SECONDARY));
            }
            int[] weights = {tier.cashback0Weight(), tier.cashback20Weight(), tier.cashback50Weight()};
            int[] percents = {0, 20, 50};
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] <= 0) continue;
                String pct = String.format(Locale.ROOT, "%.1f%%", weights[i] * 100.0D / total);
                rows.add(new OddsRow(null,
                        Component.translatable("gui.skylla.chest.cashback_line",
                                percents[i], CoinFormat.exact(ChestService.percentOf(tier.price(), percents[i]))),
                        i == 0 ? RuneTheme.TEXT_MUTED : RuneTheme.COIN_GOLD,
                        false, pct, RuneTheme.TEXT_SECONDARY));
            }
        }
        oddsRows = List.copyOf(rows);
    }

    private void renderDetails(final GuiGraphics g, final int mouseX, final int mouseY) {
        RuneTheme.drawPanel(g, detailRect.x(), detailRect.y(), detailRect.w(), detailRect.h());
        Font font = host.uiFont();
        ClientEconomySnapshot economy = host.economy();
        ClientRuneSnapshot profile = host.profile();
        int x = detailRect.x() + 8;
        int w = detailRect.w() - 16;
        if (!economy.synced()) {
            GuiDraw.drawWrapped(g, font, Component.translatable("gui.skylla.syncing"), x, detailRect.y() + 10, w, openButton.getY(), RuneTheme.TEXT_MUTED);
            return;
        }
        if (!economy.chestsEnabled()) {
            GuiDraw.drawWrapped(g, font, Component.translatable("gui.skylla.chest.disabled_long"), x, detailRect.y() + 10, w, openButton.getY(), RuneTheme.TEXT_MUTED);
            return;
        }
        S2CSyncEconomyPacket.ChestTierInfo tier = selectedTier();
        if (tier == null) {
            GuiDraw.drawWrapped(g, font, Component.translatable("gui.skylla.chest.select_prompt"), x, detailRect.y() + 10, w, openButton.getY(), RuneTheme.TEXT_MUTED);
            return;
        }

        rebuildOddsIfNeeded(tier);
        int y = detailRect.y() + 7;
        RuneTheme.drawRuneIcon32(g, chestIcon(tier), x, y);
        g.renderOutline(x - 1, y - 1, 34, 34, RuneTheme.opaque(tier.accentColor()));
        int tx = x + 39;
        int tw = Math.max(20, w - 39);
        GuiDraw.drawTrimmed(g, font, Component.translatable(tier.translationKey()).withStyle(ChatFormatting.BOLD),
                tx, y + 1, tw, tier.enabled() ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.TEXT_LOCKED);
        GuiDraw.drawTrimmed(g, font, Component.translatable("gui.skylla.chest.price_line", CoinFormat.exact(tier.price())),
                tx, y + 12, tw, RuneTheme.COIN_GOLD);
        boolean afford = profile.runicCoins() >= tier.price();
        Component bal = afford
                ? Component.translatable("gui.skylla.store.balance_after", CoinFormat.exact(profile.runicCoins() - tier.price()))
                : Component.translatable("gui.skylla.store.missing", CoinFormat.exact(tier.price() - profile.runicCoins()));
        GuiDraw.drawTrimmed(g, font, bal, tx, y + 23, tw, afford ? RuneTheme.TEXT_SECONDARY : RuneTheme.DANGER);

        int divY = y + 37;
        g.fill(x, divY, x + w, divY + 1, RuneTheme.DIVIDER);

        boolean revealShowing = isRevealAnimating() && animatedReveal != null && detailRect.h() >= 130;
        int reserve = revealShowing ? (inspectRevealButton != null && inspectRevealButton.visible ? 92 : 74) : 0;
        int descBottom = openButton.getY() - 4 - reserve;
        int cy = GuiDraw.drawWrapped(g, font, Component.translatable(tier.descriptionKey()),
                x, divY + 4, w, Math.min(divY + 38, descBottom), RuneTheme.TEXT_SECONDARY);
        if (cy + 12 <= descBottom) {
            GuiDraw.drawTrimmed(g, font, Component.translatable("gui.skylla.chest.duplicate_rule",
                            tier.duplicateCashbackPercent(),
                            CoinFormat.exact(ChestService.percentOf(tier.price(), tier.duplicateCashbackPercent()))),
                    x, cy, w, RuneTheme.TEXT_MUTED);
            cy += 12;
        }

        oddsTop = Math.max(divY + 4, cy);
        oddsBottom = Math.max(oddsTop, descBottom);
        int contentH = oddsRows.size() * ODDS_ROW_STEP;
        maxOddsScroll = Math.max(0.0D, contentH - (oddsBottom - oddsTop));
        oddsScroll = Mth.clamp(oddsScroll, 0.0D, maxOddsScroll);

        boolean needsScroll = maxOddsScroll > 0.0D;
        GuiDraw.withScissor(g, detailRect.x() + 2, oddsTop, detailRect.right() - 2, oddsBottom, () -> {
            for (int i = 0; i < oddsRows.size(); i++) {
                int ry = oddsTop + i * ODDS_ROW_STEP - (int) oddsScroll;
                if (ry + ODDS_ROW_STEP <= oddsTop || ry >= oddsBottom) continue;
                OddsRow row = oddsRows.get(i);
                int ox = x;
                if (row.icon() != null) {
                    RuneTheme.drawRuneIcon16(g, row.icon(), x, ry - 2);
                    ox = x + 19;
                }
                int rightW = row.rightTag() != null ? font.width(row.rightTag()) + 4 : 0;
                GuiDraw.drawTrimmed(g, font, row.text(), ox, ry + 1,
                        Math.max(12, w - (ox - x) - rightW - (needsScroll ? 34 : 24) + 18), row.color());
                if (row.owned()) {
                    g.drawString(font, "✔", x + w - rightW - (needsScroll ? 14 : 10), ry + 1, RuneTheme.STATUS_OWNED, false);
                }
                if (row.rightTag() != null) {
                    g.drawString(font, row.rightTag(), x + w - (needsScroll ? 8 : 2) - font.width(row.rightTag()),
                            ry + 1, row.rightColor(), false);
                }
            }
        });
        if (needsScroll && oddsBottom > oddsTop) {
            int barX = detailRect.right() - 4;
            int trackH = oddsBottom - oddsTop;
            g.fill(barX, oddsTop, barX + 2, oddsBottom, RuneTheme.DIVIDER);
            int thumbH = Math.max(10, (int) ((long) trackH * trackH / Math.max(1, contentH)));
            int travel = Math.max(1, trackH - thumbH);
            int thumbY = oddsTop + (int) Math.round((oddsScroll / maxOddsScroll) * travel);
            g.fill(barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }

        if (revealShowing) {
            renderRevealCelebration(g, animatedReveal, openButton.getY() - reserve);
        }
    }

    private void renderRevealCelebration(final GuiGraphics g, final S2CChestOpenedPacket reveal, final int topY) {
        int h = openButton.getY() - 4 - topY;
        if (h < 40) {
            return;
        }
        boolean reduced = SkyllaClientConfig.reducedMotion();
        float t = reduced ? 1.0F : Mth.clamp((Util.getMillis() - revealStartMs) / 550.0F, 0.0F, 1.0F);
        float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        float ageSec = reduced ? 0.0F : (Util.getMillis() - revealStartMs) / 1000.0F;

        RuneDefinition rune = reveal.runeUnlocked() && reveal.runeId() != null
                ? RuneRegistry.get(reveal.runeId()).orElse(null) : null;
        int accent = rune != null ? RuneTheme.opaque(rune.rarity().accentColor())
                : reveal.runeUnlocked() ? RuneTheme.STATUS_ACTIVE
                : reveal.cashbackCoins() > 0L ? RuneTheme.COIN_GOLD : RuneTheme.BORDER_LIGHT;

        int x = detailRect.x() + 8;
        int w = detailRect.w() - 16;
        int cx = detailRect.centerX();
        int cy = topY + h / 2 - (inspectRevealButton != null && inspectRevealButton.visible ? 6 : 0);

        g.fill(x, topY, x + w, topY + h, 0xF0100C1A);
        g.renderOutline(x, topY, w, h, RuneTheme.withAlpha(accent, 200));

        GuiDraw.withScissor(g, x + 1, topY + 1, x + w - 1, topY + h - 1, () -> {
            GuiDraw.softGlow(g, cx, cy - 4, Math.max(w, h) * 1.1F * ease, RuneTheme.withAlpha(accent, 70));
            GuiDraw.octagonOutline(g, cx, cy - 4, 10.0F + 26.0F * ease, 1.4F,
                    RuneTheme.withAlpha(accent, (int) (220 * (1.1F - ease * 0.6F))));
            if (!reduced) {
                for (int i = 0; i < 10; i++) {
                    float ux = StarfieldMath.unit(i, 3, 17L);
                    float uy = StarfieldMath.unit(i, 9, 41L);
                    float ang = ux * (float) (Math.PI * 2.0D);
                    float dist = (12.0F + uy * Math.min(w * 0.4F, 60.0F)) * ease;
                    float py = cy - 4 + (float) Math.sin(ang) * dist * 0.55F - (ageSec * 9.0F % 12.0F);
                    float px = cx + (float) Math.cos(ang) * dist;
                    GuiDraw.glow(g, RuneTheme.TEX_SPARKLE, 16, px, py, 7.0F, RuneTheme.withAlpha(accent, 190));
                }
            }

            Font font = host.uiFont();
            if (reveal.runeUnlocked()) {
                ResourceLocation icon = rune != null ? rune.icon() : RuneTheme.UNKNOWN_RUNE_ICON;
                RuneTheme.drawRuneIcon32(g, icon, cx - 16, topY + 6);
                String title = Component.translatable("gui.skylla.chest.reveal_rune").getString();
                g.drawCenteredString(font, title, cx, topY + 41, RuneTheme.STATUS_ACTIVE);
                Component name = rune != null ? Component.translatable(rune.translationKey())
                        : reveal.runeId() != null ? Component.literal(reveal.runeId().toString()) : Component.literal("?");
                int nameCol = rune != null ? RuneTheme.opaque(rune.rarity().accentColor()) : RuneTheme.TEXT_PRIMARY;
                if (font.width(name) <= w - 12) {
                    g.drawCenteredString(font, name, cx, topY + 53, nameCol);
                } else {
                    GuiDraw.drawTrimmed(g, font, name, x + 6, topY + 53, w - 12, nameCol);
                }
            } else if (reveal.cashbackCoins() > 0L) {
                Component title = Component.translatable(reveal.duplicateRefund()
                        ? "gui.skylla.chest.reveal_duplicate" : "gui.skylla.chest.reveal_cashback", reveal.cashbackPercent());
                g.drawCenteredString(font, title, cx, topY + 14, RuneTheme.COIN_GOLD);
                Component coins = Component.translatable("gui.skylla.chest.reveal_coins", CoinFormat.exact(reveal.cashbackCoins()));
                g.drawCenteredString(font, coins, cx, topY + 30, RuneTheme.TEXT_PRIMARY);
            } else {
                g.drawCenteredString(font, Component.translatable("gui.skylla.chest.reveal_empty"), cx, topY + 14, RuneTheme.TEXT_MUTED);
                g.drawCenteredString(font, Component.translatable("gui.skylla.chest.reveal_empty_sub"), cx, topY + 30, RuneTheme.TEXT_SECONDARY);
            }
        });
    }

    @Override
    public void renderForeground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        if (!selectorRect.contains(mouseX, mouseY)) {
            return;
        }
        for (int i = 0; i < tiers.size(); i++) {
            S2CSyncEconomyPacket.ChestTierInfo tier = tiers.get(i);
            int cw = horizontalTiers ? 126 : selectorRect.w() - 4;
            int cx = horizontalTiers ? selectorRect.x() + 2 + i * 130 - (int) tierScroll : selectorRect.x() + 2;
            int cy = horizontalTiers ? selectorRect.y() + 2 : selectorRect.y() + 2 + i * 48 - (int) tierScroll;
            int ch = horizontalTiers ? selectorRect.h() - 4 : 45;
            if (!GuiDraw.inside(mouseX, mouseY, cx, cy, cw, ch)) continue;
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(tier.translationKey()).withStyle(s -> s.withColor(tier.accentColor())));
            lines.add(Component.translatable("gui.skylla.chest.tooltip_odds",
                    String.format(Locale.ROOT, "%.1f%%",
                            tier.effectiveRuneChancePercent(host.economy()::isRuneEligibleForChests)))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("gui.skylla.chest.price_line", CoinFormat.exact(tier.price()))
                    .withStyle(ChatFormatting.GOLD));
            g.renderComponentTooltip(host.uiFont(), lines, mouseX, mouseY);
            return;
        }
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (isRevealAnimating() && animatedReveal != null
                && GuiDraw.inside(mouseX, mouseY, detailRect.x(), oddsBottom, detailRect.w(),
                Math.max(0, openButton.getY() - oddsBottom))) {
            if (animatedReveal.runeUnlocked() && animatedReveal.runeId() != null
                    && inspectRevealButton != null && inspectRevealButton.visible) {
                // Let widget click handle the dedicated Inspect button; clicking the banner dismisses it.
            }
            if (inspectRevealButton == null || !GuiDraw.inside(mouseX, mouseY,
                    inspectRevealButton.getX(), inspectRevealButton.getY(),
                    inspectRevealButton.getWidth(), inspectRevealButton.getHeight())) {
                dismissReveal();
                return true;
            }
        }
        if (selectorRect.contains(mouseX, mouseY)) {
            for (int i = 0; i < tiers.size(); i++) {
                S2CSyncEconomyPacket.ChestTierInfo tier = tiers.get(i);
                int cw = horizontalTiers ? 126 : selectorRect.w() - (maxTierScroll() > 0.0D ? 7 : 4);
                int cx = horizontalTiers ? selectorRect.x() + 2 + i * 130 - (int) tierScroll : selectorRect.x() + 2;
                int cy = horizontalTiers ? selectorRect.y() + 2 : selectorRect.y() + 2 + i * 48 - (int) tierScroll;
                int ch = horizontalTiers ? selectorRect.h() - 4 : 45;
                if (GuiDraw.inside(mouseX, mouseY, cx, cy, cw, ch)) {
                    if (!tier.id().equals(selectedTierId)) {
                        selectedTierId = tier.id();
                        oddsScroll = 0.0D;
                        dismissReveal();
                        host.playUiClick(0.8F);
                    }
                    return true;
                }
            }
            return true;
        }
        return detailRect.contains(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (GuiDraw.inside(mouseX, mouseY, detailRect.x(), oddsTop, detailRect.w(), oddsBottom - oddsTop)
                && maxOddsScroll > 0.0D) {
            oddsScroll = Mth.clamp(oddsScroll - delta * ODDS_ROW_STEP, 0.0D, maxOddsScroll);
            return true;
        }
        if (selectorRect.contains(mouseX, mouseY)) {
            tierScroll = Mth.clamp(tierScroll - delta * 20.0D, 0.0D, maxTierScroll());
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (tiers.isEmpty()) return false;
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (openButton.active) openSelectedChest();
            return true;
        }
        int prevKey = horizontalTiers ? GLFW.GLFW_KEY_LEFT : GLFW.GLFW_KEY_UP;
        int nextKey = horizontalTiers ? GLFW.GLFW_KEY_RIGHT : GLFW.GLFW_KEY_DOWN;
        if (keyCode != prevKey && keyCode != nextKey) return false;
        int cur = 0;
        for (int i = 0; i < tiers.size(); i++) {
            if (tiers.get(i).id().equals(selectedTierId)) {
                cur = i;
                break;
            }
        }
        int next = Mth.clamp(cur + (keyCode == nextKey ? 1 : -1), 0, tiers.size() - 1);
        if (next != cur) {
            selectedTierId = tiers.get(next).id();
            oddsScroll = 0.0D;
            dismissReveal();
            host.playUiClick(0.8F);
        }
        return true;
    }
}
