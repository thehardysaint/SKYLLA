package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import com.hardysaint.skylla.economy.SellConfirmationPolicy;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * v0.2.0 Runic Exchange (Sell): crisp 9x4 main-inventory grid, once-per-tick cached valuation
 * (instead of scanning all 36 slots multiple times per frame), responsive side-by-side or stacked layout,
 * and two-step confirmation before bulk-selling enchanted gear on servers that allow it.
 */
public final class SellView implements MenuView {
    private static final int SLOT_STEP = 18;

    private final RuneMenuScreen host;
    private Rect area = new Rect(0, 0, 0, 0);
    private Rect gridPanel = new Rect(0, 0, 0, 0);
    private Rect quotePanel = new Rect(0, 0, 0, 0);
    private int gridX;
    private int gridY;
    private boolean compact;

    private RuneMenuButton sellOneButton;
    private RuneMenuButton sellStackButton;
    private RuneMenuButton sellAllButton;
    private int selectedSlot = -1;

    // Recomputed ONLY when the 36-slot fingerprint, economy snapshot, or gamemode actually changes.
    private long cachedTotalPayout;
    private double displayedPayout;
    private int cachedSellableItems;
    private int cachedEnchantedStacks;
    private final boolean[] slotSellable = new boolean[36];
    private final SaleQuote[] slotQuotes = new SaleQuote[36];
    private long lastInvFingerprint = Long.MIN_VALUE;
    @javax.annotation.Nullable
    private ClientEconomySnapshot lastSummaryEconomy;
    private boolean lastCanSell;

    private Component summaryItemsComp = Component.empty();
    private Component summaryCoinsComp = Component.empty();
    private String summaryCompactCoins = "0c";
    private long summaryBuiltItems = -1L;
    private long summaryBuiltPayout = -1L;

    // Selected-slot quote block cache
    private int quoteSlot = -1;
    private ItemStack quoteStackRef = ItemStack.EMPTY;
    private int quoteCount = -1;
    private int quoteDamage = -1;
    @javax.annotation.Nullable
    private ClientEconomySnapshot quoteEconomy;
    @javax.annotation.Nullable
    private SelectedQuote cachedSelectedQuote;

    private record SelectedQuote(
            SaleQuote quote, Component countComp, List<Component> lines, int color, boolean compactMode) {
    }

    // Button state key
    private long btnPayout = Long.MIN_VALUE;
    private int btnSelectedSlot = -2;
    private boolean btnSelectedSellable;
    private boolean btnArmed;
    private boolean btnCanSell;
    @javax.annotation.Nullable
    private ClientEconomySnapshot btnEconomy;

    private static final Component HINT_CLICK = Component.translatable("gui.skylla.sell.hint_click");
    private static final Component HINT_SHIFT = Component.translatable("gui.skylla.sell.hint_shift");
    private static final Component MAIN_INV_NOTE = Component.translatable("gui.skylla.sell.main_inventory_note");
    private static final Component RULE_ENCH_BLOCKED = Component.translatable("gui.skylla.sell.rule_enchanted");
    private static final Component RULE_ENCH_ALLOWED = Component.translatable("gui.skylla.sell.rule_enchanted_allowed");
    private static final Component RULE_DURABILITY = Component.translatable("gui.skylla.sell.rule_durability");
    private static final Component SYNCING = Component.translatable("gui.skylla.syncing");
    private static final Component DISABLED_LONG = Component.translatable("gui.skylla.sell.disabled_long");
    private static final Component CREATIVE_BLOCKED = Component.translatable("message.skylla.sell.creative_blocked");
    private static final Component SELECT_PROMPT = Component.translatable("gui.skylla.sell.select_prompt");

    private long confirmArmedAtMs = -1L;
    private long confirmArmedPayout;

    public SellView(final RuneMenuScreen host) {
        this.host = host;
    }

    @Override
    public void init(final RuneMenuScreen hostScreen, final Rect contentArea) {
        this.area = contentArea;
        confirmArmedAtMs = -1L;
        int gridPixelW = 9 * SLOT_STEP;
        int gridPixelH = 4 * SLOT_STEP + 4;
        compact = area.w() < gridPixelW + 172;

        sellOneButton = host.addViewWidget(new RuneMenuButton(0, 0, 40, 17,
                Component.translatable("gui.skylla.sell.one"), RuneTheme.COIN_GOLD,
                () -> sendSell(C2SSellItemsPacket.Mode.SELL_ONE, selectedSlot)));
        sellStackButton = host.addViewWidget(new RuneMenuButton(0, 0, 40, 17,
                Component.translatable("gui.skylla.sell.stack"), RuneTheme.COIN_GOLD,
                () -> sendSell(C2SSellItemsPacket.Mode.SELL_STACK, selectedSlot)));
        sellAllButton = host.addViewWidget(new RuneMenuButton(0, 0, 40, 18,
                Component.translatable("gui.skylla.sell.all"), RuneTheme.COIN_GOLD, this::onSellAllPressed));

        if (!compact) {
            gridPanel = new Rect(area.x(), area.y(), gridPixelW + 12, area.h());
            quotePanel = new Rect(gridPanel.right() + 4, area.y(), Math.max(120, area.right() - gridPanel.right() - 4), area.h());
            gridX = gridPanel.x() + 6;
            gridY = gridPanel.y() + 8;

            int pad = 8;
            int allY = quotePanel.bottom() - pad - 18;
            sellAllButton.setBounds(quotePanel.x() + pad, allY, quotePanel.w() - pad * 2, 18);
            int pairW = Math.max(24, (quotePanel.w() - pad * 2 - 4) / 2);
            sellOneButton.setBounds(quotePanel.x() + pad, allY - 21, pairW, 17);
            sellStackButton.setBounds(quotePanel.x() + pad + pairW + 4, allY - 21,
                    Math.max(24, quotePanel.w() - pad * 2 - pairW - 4), 17);
        } else {
            gridPanel = new Rect(area.x(), area.y(), area.w(), Math.min(area.h(), gridPixelH + 14));
            gridX = area.x() + Math.max(2, (area.w() - gridPixelW) / 2);
            gridY = gridPanel.y() + 7;
            int qy = gridPanel.bottom() + 3;
            quotePanel = new Rect(area.x(), qy, area.w(), Math.max(40, area.bottom() - qy));

            int pad = 6;
            int allY = quotePanel.bottom() - pad - 18;
            sellAllButton.setBounds(quotePanel.x() + pad, allY, quotePanel.w() - pad * 2, 18);
            int pairW = Math.max(24, (quotePanel.w() - pad * 2 - 4) / 2);
            sellOneButton.setBounds(quotePanel.x() + pad, allY - 20, pairW, 16);
            sellStackButton.setBounds(quotePanel.x() + pad + pairW + 4, allY - 20,
                    Math.max(24, quotePanel.w() - pad * 2 - pairW - 4), 16);
        }
        lastInvFingerprint = Long.MIN_VALUE;
        displayedPayout = cachedTotalPayout;
        recomputeSummary(host.economy());
        displayedPayout = cachedTotalPayout;
        btnEconomy = null;
    }

    private boolean canPlayerSell(final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        if (!economy.synced() || !economy.sellingEnabled() || mc.player == null) {
            return false;
        }
        return !(mc.player.isSpectator() || (mc.player.isCreative() && !economy.allowCreative()));
    }

    private void recomputeSummary(final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        boolean canSell = canPlayerSell(economy);
        long fp = 1469598103934665603L;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player != null ? mc.player.getInventory().getItem(i) : ItemStack.EMPTY;
            if (s.isEmpty()) {
                fp = (fp ^ 0L) * 1099511628211L;
            } else {
                long v = System.identityHashCode(s.getItem());
                v = v * 31L + s.getCount();
                v = v * 31L + s.getDamageValue();
                v = v * 31L + System.identityHashCode(s.getTag());
                v = v * 31L + (s.isEnchanted() ? 1L : 0L);
                fp = (fp ^ v) * 1099511628211L;
            }
        }
        if (fp == lastInvFingerprint && economy == lastSummaryEconomy && canSell == lastCanSell) {
            // Confirmation window can still expire while inventory is untouched.
            if (confirmArmedAtMs >= 0L && !SellConfirmationPolicy.isConfirmArmed(
                    confirmArmedAtMs, Util.getMillis(), confirmArmedPayout, cachedTotalPayout)) {
                confirmArmedAtMs = -1L;
            }
            return;
        }
        lastInvFingerprint = fp;
        lastSummaryEconomy = economy;
        lastCanSell = canSell;

        cachedTotalPayout = 0L;
        cachedSellableItems = 0;
        cachedEnchantedStacks = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player != null ? mc.player.getInventory().getItem(i) : ItemStack.EMPTY;
            SaleQuote quote = stack.isEmpty() ? SaleQuote.rejected(SaleResult.EMPTY)
                    : economy.quote(stack, stack.getCount());
            slotQuotes[i] = quote;
            boolean sellable = quote.sellable();
            slotSellable[i] = sellable;
            if (sellable && canSell) {
                long payout = quote.stackPayout();
                cachedTotalPayout = payout > 0L && cachedTotalPayout > Long.MAX_VALUE - payout
                        ? Long.MAX_VALUE : cachedTotalPayout + payout;
                cachedSellableItems += quote.evaluatedCount();
                if (stack.isEnchanted()) {
                    cachedEnchantedStacks++;
                }
            }
        }
        if (!SellConfirmationPolicy.isConfirmArmed(
                confirmArmedAtMs, Util.getMillis(), confirmArmedPayout, cachedTotalPayout)) {
            confirmArmedAtMs = -1L;
        }
        if (cachedSellableItems != summaryBuiltItems || cachedTotalPayout != summaryBuiltPayout) {
            summaryBuiltItems = cachedSellableItems;
            summaryBuiltPayout = cachedTotalPayout;
            summaryItemsComp = Component.translatable("gui.skylla.sell.summary_items", cachedSellableItems);
            summaryCoinsComp = Component.translatable("gui.skylla.sell.summary_coins", CoinFormat.exact(cachedTotalPayout));
            summaryCompactCoins = CoinFormat.compact(cachedTotalPayout) + "c";
        }
        // Invalidate selected-quote cache if the selected stack changed in place.
        quoteCount = -1;
    }

    private void sendSell(final C2SSellItemsPacket.Mode mode, final int slot) {
        if (mode != C2SSellItemsPacket.Mode.SELL_ALL_VALUABLES && (slot < 0 || slot >= 36)) {
            return;
        }
        SkyllaNetwork.CHANNEL.sendToServer(new C2SSellItemsPacket(mode, slot));
        confirmArmedAtMs = -1L;
    }

    private void onSellAllPressed() {
        ClientEconomySnapshot economy = host.economy();
        recomputeSummary(economy);
        if (!canPlayerSell(economy) || cachedTotalPayout <= 0L) {
            return;
        }
        if (SellConfirmationPolicy.requiresConfirmation(cachedTotalPayout, cachedEnchantedStacks)) {
            long now = Util.getMillis();
            if (!SellConfirmationPolicy.isConfirmArmed(
                    confirmArmedAtMs, now, confirmArmedPayout, cachedTotalPayout)) {
                confirmArmedAtMs = now;
                confirmArmedPayout = cachedTotalPayout;
                host.showToast(Component.translatable("gui.skylla.sell.confirm_enchanted", cachedEnchantedStacks),
                        RuneTheme.WARNING);
                updateButtons();
                return;
            }
        }
        sendSell(C2SSellItemsPacket.Mode.SELL_ALL_VALUABLES, -1);
        updateButtons();
    }

    private void updateButtons() {
        ClientEconomySnapshot economy = host.economy();
        boolean canSell = canPlayerSell(economy);
        Minecraft mc = Minecraft.getInstance();
        boolean hasSelected = canSell && mc.player != null && selectedSlot >= 0 && selectedSlot < 36
                && slotSellable[selectedSlot] && !mc.player.getInventory().getItem(selectedSlot).isEmpty();
        boolean armed = SellConfirmationPolicy.isConfirmArmed(
                confirmArmedAtMs, Util.getMillis(), confirmArmedPayout, cachedTotalPayout);
        if (btnEconomy == economy && btnPayout == cachedTotalPayout && btnSelectedSlot == selectedSlot
                && btnSelectedSellable == hasSelected && btnArmed == armed && btnCanSell == canSell) {
            return;
        }
        btnEconomy = economy;
        btnPayout = cachedTotalPayout;
        btnSelectedSlot = selectedSlot;
        btnSelectedSellable = hasSelected;
        btnArmed = armed;
        btnCanSell = canSell;

        sellOneButton.active = hasSelected;
        sellStackButton.active = hasSelected;
        sellAllButton.setAccent(armed ? RuneTheme.DANGER : RuneTheme.COIN_GOLD);
        sellAllButton.active = canSell && cachedTotalPayout > 0L;
        if (!economy.synced()) {
            sellAllButton.setMessage(SYNCING);
        } else if (!economy.sellingEnabled()) {
            sellAllButton.setMessage(Component.translatable("gui.skylla.sell.disabled"));
        } else if (armed) {
            sellAllButton.setMessage(Component.translatable("gui.skylla.sell.confirm_button"));
            sellAllButton.active = true;
        } else {
            sellAllButton.setMessage(Component.translatable("gui.skylla.sell.all_for", CoinFormat.exact(cachedTotalPayout)));
        }
    }

    @Override
    public void tick() {
        ClientEconomySnapshot economy = host.economy();
        // Rescan once per tick (20 Hz); skips redundant scans if neither inventory nor economy changed.
        recomputeSummary(economy);
        updateButtons();
    }

    @Override
    public Component headerSubtitle() {
        return Component.translatable("gui.skylla.sell.subtitle");
    }

    @Override
    public List<Component> footerHints() {
        return List.of(
                Component.translatable("gui.skylla.sell.hint_click"),
                Component.translatable("gui.skylla.sell.hint_shift"));
    }

    private static int gridSlotIndex(final int row, final int col) {
        return row < 3 ? 9 + row * 9 + col : col;
    }

    private int slotCellY(final int row) {
        return gridY + row * SLOT_STEP + (row == 3 ? 4 : 0);
    }

    private int hoveredGridSlot(final double mouseX, final double mouseY) {
        for (int row = 0; row < 4; row++) {
            int cy = slotCellY(row);
            if (mouseY < cy || mouseY >= cy + SLOT_STEP) continue;
            for (int col = 0; col < 9; col++) {
                int cx = gridX + col * SLOT_STEP;
                if (mouseX >= cx && mouseX < cx + SLOT_STEP) {
                    return gridSlotIndex(row, col);
                }
            }
        }
        return -1;
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        recomputeSummary(host.economy());
        updateButtons();
        if (SkyllaClientConfig.reducedMotion()) {
            displayedPayout = cachedTotalPayout;
        } else {
            displayedPayout = UiAnimMath.damp(displayedPayout, cachedTotalPayout, 14.0F, UiClock.rawDt());
            if (Math.abs(displayedPayout - cachedTotalPayout) < 0.5D) {
                displayedPayout = cachedTotalPayout;
            }
        }
        RuneTheme.drawInset(g, gridPanel.x(), gridPanel.y(), gridPanel.w(), gridPanel.h(), false, 0xFF100D18);
        RuneTheme.drawPanel(g, quotePanel.x(), quotePanel.y(), quotePanel.w(), quotePanel.h());
        renderGrid(g, mouseX, mouseY);
        renderQuotePanel(g, mouseX, mouseY);
    }

    private void renderGrid(final GuiGraphics g, final int mouseX, final int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int hoveredSlot = hoveredGridSlot(mouseX, mouseY);
        for (int row = 0; row < 4; row++) {
            int cy = slotCellY(row);
            for (int col = 0; col < 9; col++) {
                int cx = gridX + col * SLOT_STEP;
                int slot = gridSlotIndex(row, col);
                ItemStack stack = mc.player != null ? mc.player.getInventory().getItem(slot) : ItemStack.EMPTY;
                boolean selected = slot == selectedSlot;
                boolean hovered = slot == hoveredSlot;
                boolean sellable = slotSellable[slot];

                int border = selected ? RuneTheme.COIN_GOLD
                        : hovered ? RuneTheme.BORDER_LIGHT : RuneTheme.BORDER_MID;
                int bg = selected ? RuneTheme.ROW_SELECTED : hovered ? RuneTheme.ROW_HOVER : 0xFF17131F;
                GuiDraw.rect(g, cx, cy, cx + SLOT_STEP, cy + SLOT_STEP, border);
                GuiDraw.rect(g, cx + 1, cy + 1, cx + SLOT_STEP - 1, cy + SLOT_STEP - 1, bg);

                if (!stack.isEmpty()) {
                    g.renderItem(stack, cx + 1, cy + 1);
                    g.renderItemDecorations(host.uiFont(), stack, cx + 1, cy + 1);
                    if (!sellable) {
                        GuiDraw.rect(g, cx + 1, cy + 1, cx + SLOT_STEP - 1, cy + SLOT_STEP - 1, 0x99100D16);
                    } else {
                        GuiDraw.rect(g, cx + SLOT_STEP - 4, cy + 2, cx + SLOT_STEP - 2, cy + 4, RuneTheme.COIN_GOLD);
                    }
                }
                if (selected) {
                    GuiDraw.outline(g, cx, cy, SLOT_STEP, SLOT_STEP, RuneTheme.COIN_GOLD);
                }
            }
        }

        if (compact) {
            return;
        }
        Font font = host.uiFont();
        int hintY = slotCellY(3) + SLOT_STEP + 7;
        int bottom = gridPanel.bottom() - 5;
        if (hintY + 10 > bottom) {
            return;
        }
        int w = gridPanel.w() - 12;
        int y = GuiDraw.drawWrapped(g, font, HINT_CLICK,
                gridPanel.x() + 6, hintY, w, bottom, RuneTheme.TEXT_SECONDARY);
        y = GuiDraw.drawWrapped(g, font, HINT_SHIFT,
                gridPanel.x() + 6, y, w, bottom, RuneTheme.TEXT_MUTED);
        y = GuiDraw.drawWrapped(g, font, MAIN_INV_NOTE,
                gridPanel.x() + 6, y + 2, w, bottom, RuneTheme.TEXT_MUTED);
        ClientEconomySnapshot economy = host.economy();
        if (economy.synced()) {
            Component rule = !economy.allowEnchanted() ? RULE_ENCH_BLOCKED : RULE_ENCH_ALLOWED;
            y = GuiDraw.drawWrapped(g, font, rule, gridPanel.x() + 6, y + 2, w, bottom,
                    economy.allowEnchanted() ? RuneTheme.WARNING : RuneTheme.TEXT_MUTED);
            if (economy.scaleByDurability() && economy.allowDamaged()) {
                GuiDraw.drawWrapped(g, font, RULE_DURABILITY,
                        gridPanel.x() + 6, y, w, bottom, RuneTheme.TEXT_MUTED);
            }
        }
    }

    private void renderQuotePanel(final GuiGraphics g, final int mouseX, final int mouseY) {
        ClientEconomySnapshot economy = host.economy();
        Minecraft mc = Minecraft.getInstance();
        Font font = host.uiFont();
        int x = quotePanel.x() + (compact ? 6 : 8);
        int w = quotePanel.w() - (compact ? 12 : 16);
        int y = quotePanel.y() + (compact ? 4 : 7);
        int bottom = sellOneButton.getY() - 5;

        if (!economy.synced()) {
            GuiDraw.drawWrapped(g, font, SYNCING, x, y + 4, w, bottom, RuneTheme.TEXT_MUTED);
        } else if (!economy.sellingEnabled()) {
            GuiDraw.drawWrapped(g, font, DISABLED_LONG, x, y + 4, w, bottom, RuneTheme.TEXT_MUTED);
        } else if (mc.player != null && (mc.player.isCreative() && !economy.allowCreative() || mc.player.isSpectator())) {
            GuiDraw.drawWrapped(g, font, CREATIVE_BLOCKED, x, y + 4, w, bottom, RuneTheme.DANGER);
        } else if (mc.player != null && selectedSlot >= 0 && selectedSlot < 36
                && !mc.player.getInventory().getItem(selectedSlot).isEmpty()) {
            ItemStack stack = mc.player.getInventory().getItem(selectedSlot);
            SelectedQuote sq = selectedQuoteFor(economy, stack, selectedSlot);
            if (compact) {
                g.renderItem(stack, x, y + 1);
                g.renderItemDecorations(font, stack, x, y + 1);
                GuiDraw.drawTrimmed(g, font, stack.getHoverName(), x + 20, y + 1, w - 20, RuneTheme.TEXT_PRIMARY);
                GuiDraw.drawTrimmed(g, font, sq.lines().get(0), x + 20, y + 11, w - 20, sq.color());
            } else {
                GuiDraw.rect(g, x, y, x + 36, y + 36, RuneTheme.PANEL_INNER);
                g.pose().pushPose();
                try {
                    g.pose().translate(x + 2, y + 2, 0.0F);
                    g.pose().scale(2.0F, 2.0F, 1.0F);
                    g.renderItem(stack, 0, 0);
                } finally {
                    g.pose().popPose();
                }
                g.renderItemDecorations(font, stack, x + 18, y + 18);
                GuiDraw.outline(g, x, y, 36, 36, RuneTheme.BORDER_MID);
                int ty = GuiDraw.drawWrapped(g, font, stack.getHoverName(), x + 41, y + 2, w - 41, y + 25, RuneTheme.TEXT_PRIMARY);
                GuiDraw.drawTrimmed(g, font, sq.countComp(), x + 41, Math.max(ty, y + 25), w - 41, RuneTheme.TEXT_MUTED);

                int qy = y + 42;
                for (int i = 0; i < sq.lines().size(); i++) {
                    int col = i == 1 && sq.quote().sellable() ? RuneTheme.COIN_BRIGHT
                            : i > 1 ? RuneTheme.TEXT_MUTED : sq.color();
                    qy = GuiDraw.drawWrapped(g, font, sq.lines().get(i), x, qy, w, bottom, col);
                }
            }
        } else {
            GuiDraw.drawWrapped(g, font, SELECT_PROMPT, x, y + 4, w, bottom, RuneTheme.TEXT_MUTED);
        }

        // Summary strip above Sell All (coins roll up smoothly while animating).
        int summaryY = sellAllButton.getY() - (compact ? 12 : 29);
        if (summaryY > bottom - 4) {
            GuiDraw.rect(g, x, summaryY - 4, x + w, summaryY - 3, RuneTheme.DIVIDER);
            long shown = Math.min(cachedTotalPayout, Math.max(0L, Math.round(displayedPayout)));
            if (compact) {
                String right = shown == cachedTotalPayout ? summaryCompactCoins : CoinFormat.compact(shown) + "c";
                GuiDraw.drawTrimmed(g, font, summaryItemsComp, x, summaryY,
                        w - font.width(right) - 6, RuneTheme.TEXT_SECONDARY);
                g.drawString(font, right, x + w - font.width(right), summaryY, RuneTheme.COIN_GOLD, false);
            } else {
                GuiDraw.drawTrimmed(g, font, summaryItemsComp, x, summaryY, w, RuneTheme.TEXT_SECONDARY);
                Component coins = shown == cachedTotalPayout ? summaryCoinsComp
                        : Component.translatable("gui.skylla.sell.summary_coins", CoinFormat.exact(shown));
                GuiDraw.drawTrimmed(g, font, coins, x, summaryY + 12, w, RuneTheme.COIN_GOLD);
            }
        }
    }

    private SelectedQuote selectedQuoteFor(
            final ClientEconomySnapshot economy, final ItemStack stack, final int slot) {
        if (cachedSelectedQuote != null && quoteSlot == slot && quoteStackRef == stack
                && quoteCount == stack.getCount() && quoteDamage == stack.getDamageValue()
                && quoteEconomy == economy && cachedSelectedQuote.compactMode() == compact) {
            return cachedSelectedQuote;
        }
        quoteSlot = slot;
        quoteStackRef = stack;
        quoteCount = stack.getCount();
        quoteDamage = stack.getDamageValue();
        quoteEconomy = economy;
        SaleQuote q = slotQuotes[slot] != null ? slotQuotes[slot] : economy.quote(stack, stack.getCount());
        Component countComp = Component.translatable("gui.skylla.sell.count", stack.getCount());
        List<Component> lines = new ArrayList<>(3);
        int color;
        if (q.sellable()) {
            color = RuneTheme.COIN_GOLD;
            if (compact) {
                lines.add(Component.translatable("gui.skylla.sell.tooltip_unit_stack",
                        CoinFormat.exact(q.unitPayout()), CoinFormat.exact(q.stackPayout())));
            } else {
                lines.add(Component.translatable("gui.skylla.sell.unit_value", CoinFormat.exact(q.unitPayout())));
                lines.add(Component.translatable("gui.skylla.sell.stack_value",
                        CoinFormat.exact(q.stackPayout()), q.evaluatedCount()));
                if (q.durabilityFactor() < 0.999D) {
                    lines.add(Component.translatable("gui.skylla.sell.durability_scaled",
                            (int) Math.round(q.durabilityFactor() * 100.0D)));
                }
            }
        } else {
            color = RuneTheme.DANGER;
            lines.add(Component.translatable(q.result().translationKey()));
        }
        cachedSelectedQuote = new SelectedQuote(q, countComp, List.copyOf(lines), color, compact);
        return cachedSelectedQuote;
    }

    @Override
    public void renderForeground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int slot = hoveredGridSlot(mouseX, mouseY);
        if (slot < 0) return;
        ItemStack stack = mc.player.getInventory().getItem(slot);
        if (stack.isEmpty()) return;

        ClientEconomySnapshot economy = host.economy();
        List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(mc, stack));
        lines.add(Component.empty());
        if (!economy.synced()) {
            lines.add(Component.translatable("gui.skylla.syncing").withStyle(ChatFormatting.GRAY));
        } else {
            SaleQuote quote = slotQuotes[slot] != null ? slotQuotes[slot] : economy.quote(stack, stack.getCount());
            if (quote.sellable()) {
                lines.add(Component.translatable("gui.skylla.sell.tooltip_unit_stack",
                        CoinFormat.exact(quote.unitPayout()), CoinFormat.exact(quote.stackPayout()))
                        .withStyle(ChatFormatting.GOLD));
                if (canPlayerSell(economy)) {
                    lines.add(Component.translatable("gui.skylla.sell.hint_shift").withStyle(ChatFormatting.DARK_GRAY));
                }
            } else {
                lines.add(Component.translatable(quote.result().translationKey()).withStyle(ChatFormatting.RED));
            }
        }
        g.renderTooltip(host.uiFont(), lines, stack.getTooltipImage(), stack, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        int slot = hoveredGridSlot(mouseX, mouseY);
        if (slot < 0) {
            return false;
        }
        ClientEconomySnapshot economy = host.economy();
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            selectedSlot = slot;
            if (canPlayerSell(economy) && slotSellable[slot]) {
                sendSell(C2SSellItemsPacket.Mode.SELL_ONE, slot);
            }
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (Screen.hasShiftDown() && canPlayerSell(economy) && slotSellable[slot]) {
                selectedSlot = slot;
                sendSell(C2SSellItemsPacket.Mode.SELL_STACK, slot);
            } else if (selectedSlot != slot) {
                selectedSlot = slot;
                host.playUiClick(0.65F);
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (selectedSlot >= 0 && sellStackButton.active) {
                sendSell(C2SSellItemsPacket.Mode.SELL_STACK, selectedSlot);
                return true;
            }
        }
        return false;
    }
}
