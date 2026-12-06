package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SKYLLA Rune Menu (opened with {@code L}, rebindable in Controls).
 *
 * <p>Features a scrollable collection, category filters (only implemented categories are shown),
 * undiscovered silhouettes that hide ability details, live server-synced Runic Coin balance, and
 * server-validated activation toggles. No placeholder tabs or fake buttons.</p>
 */
public final class RuneMenuScreen extends Screen {
    private static final int MAX_PANEL_W = 348;
    private static final int MAX_PANEL_H = 218;
    private static final int HEADER_H = 27;
    private static final int TABS_H = 20;
    private static final int ROW_H = 22;
    private static final int ACTION_H = 18;
    private static final double SCROLL_STEP = 14.0D;

    private record CategoryTab(@Nullable ResourceLocation categoryId, RuneMenuButton button) {
    }

    private final List<CategoryTab> categoryTabs = new ArrayList<>();
    private List<RuneDefinition> visibleRunes = List.of();

    @Nullable
    private ResourceLocation selectedCategory;
    @Nullable
    private ResourceLocation selectedRune;

    private RuneMenuButton actionButton;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int listX;
    private int listTop;
    private int listW;
    private int listH;
    private int scrollbarX;
    private int detailX;
    private int detailW;
    private int coinBoxX;
    private int coinBoxW;

    private double scrollOffset;
    private boolean draggingScrollbar;

    public RuneMenuScreen() {
        super(Component.translatable("screen.skylla.rune_menu"));
        List<RuneDefinition> all = RuneRegistry.all();
        this.selectedRune = all.isEmpty() ? null : all.get(0).id();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        panelW = Math.min(MAX_PANEL_W, this.width - 12);
        panelH = Math.min(MAX_PANEL_H, this.height - 12);
        left = (this.width - panelW) / 2;
        top = (this.height - panelH) / 2;

        listX = left + 8;
        listTop = top + HEADER_H + TABS_H + 8;
        listH = panelH - (HEADER_H + TABS_H + 16);
        listW = Math.max(104, Math.min(134, (panelW - 36) / 2));
        scrollbarX = listX + listW + 3;
        detailX = scrollbarX + 8;
        detailW = (left + panelW - 8) - detailX;

        closeButton();
        rebuildCategoryTabs();
        refreshVisibleRunes();

        int actionY = listTop + listH - ACTION_H;
        actionButton = addRenderableWidget(new RuneMenuButton(
                detailX, actionY, detailW, ACTION_H,
                Component.empty(),
                RuneTheme.ACCENT_PURPLE,
                this::onActionPressed));
    }

    private void closeButton() {
        addRenderableWidget(new RuneMenuButton(
                left + panelW - 18, top + 6, 13, 14,
                Component.literal("×"),
                RuneTheme.ACCENT_PURPLE,
                this::onClose));
    }

    private void rebuildCategoryTabs() {
        categoryTabs.clear();
        List<RuneCategory> categories = RuneCategories.all().stream()
                .filter(cat -> !RuneRegistry.byCategory(cat.id()).isEmpty())
                .toList();
        int count = categories.size() + 1;
        int totalW = panelW - 16;
        int gap = 4;
        int tabW = Math.max(36, (totalW - gap * (count - 1)) / count);
        int y = top + HEADER_H + 3;
        int x = left + 8;

        RuneMenuButton allButton = addRenderableWidget(new RuneMenuButton(
                x, y, tabW, 17,
                Component.translatable("gui.skylla.filter.all", RuneRegistry.size()),
                RuneTheme.ACCENT_PURPLE,
                () -> selectCategory(null)));
        categoryTabs.add(new CategoryTab(null, allButton));
        x += tabW + gap;

        for (RuneCategory category : categories) {
            int runeCount = RuneRegistry.byCategory(category.id()).size();
            RuneMenuButton tab = addRenderableWidget(new RuneMenuButton(
                    x, y, tabW, 17,
                    Component.translatable("gui.skylla.filter.category",
                            Component.translatable(category.translationKey()), runeCount),
                    category.accentColor(),
                    () -> selectCategory(category.id())));
            categoryTabs.add(new CategoryTab(category.id(), tab));
            x += tabW + gap;
        }
        updateTabHighlights();
    }

    private void selectCategory(@Nullable final ResourceLocation categoryId) {
        this.selectedCategory = categoryId;
        this.scrollOffset = 0.0D;
        refreshVisibleRunes();
        updateTabHighlights();
    }

    private void updateTabHighlights() {
        for (CategoryTab tab : categoryTabs) {
            boolean selected = tab.categoryId() == null
                    ? selectedCategory == null
                    : tab.categoryId().equals(selectedCategory);
            tab.button().setSelected(selected);
        }
    }

    private void refreshVisibleRunes() {
        visibleRunes = selectedCategory == null
                ? RuneRegistry.all()
                : RuneRegistry.byCategory(selectedCategory);
        if (visibleRunes.isEmpty()) {
            selectedRune = null;
        } else if (selectedRune == null || visibleRunes.stream().noneMatch(d -> d.id().equals(selectedRune))) {
            selectedRune = visibleRunes.get(0).id();
        }
        scrollOffset = Mth.clamp(scrollOffset, 0.0D, maxScroll());
    }

    @Nullable
    private RuneDefinition selectedDefinition() {
        return selectedRune == null ? null : RuneRegistry.get(selectedRune).orElse(null);
    }

    private double maxScroll() {
        return Math.max(0.0D, visibleRunes.size() * (double) ROW_H - listH);
    }

    private void onActionPressed() {
        RuneDefinition def = selectedDefinition();
        if (def == null) {
            return;
        }
        ClientRuneSnapshot snapshot = ClientProfileCache.get();
        if (snapshot.revision() < 0L || !snapshot.isOwned(def.id()) || !SkyllaConfig.requireActivation()) {
            return;
        }
        boolean nextActive = !snapshot.isExplicitlyActive(def.id());
        SkyllaNetwork.CHANNEL.sendToServer(new C2SSetRuneActivePacket(def.id(), nextActive));
    }

    private void updateActionButton(final ClientRuneSnapshot snapshot) {
        if (actionButton == null) {
            return;
        }
        RuneDefinition def = selectedDefinition();
        if (snapshot.revision() < 0L) {
            actionButton.setMessage(Component.translatable("gui.skylla.syncing"));
            actionButton.active = false;
        } else if (def == null) {
            actionButton.setMessage(Component.empty());
            actionButton.active = false;
        } else if (!snapshot.isDiscovered(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.undiscovered"));
            actionButton.active = false;
        } else if (!snapshot.isOwned(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.not_owned"));
            actionButton.active = false;
        } else if (!SkyllaConfig.requireActivation()) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.always_active"));
            actionButton.active = false;
        } else if (isLocallyKnownDisabled(def)) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
            actionButton.active = false;
        } else if (snapshot.isExplicitlyActive(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.action.deactivate"));
            actionButton.active = true;
        } else {
            actionButton.setMessage(Component.translatable("gui.skylla.action.activate"));
            actionButton.active = true;
        }
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        this.renderBackground(g);
        RuneTheme.drawPanel(g, left, top, panelW, panelH);

        ClientRuneSnapshot snapshot = ClientProfileCache.get();
        updateActionButton(snapshot);

        renderHeader(g, snapshot);
        // Renders category tabs, action button, and close button.
        super.render(g, mouseX, mouseY, partialTick);

        renderRuneList(g, snapshot, mouseX, mouseY);
        g.fill(detailX - 4, listTop, detailX - 3, listTop + listH, RuneTheme.DIVIDER);
        renderDetails(g, snapshot);
        renderTooltips(g, snapshot, mouseX, mouseY);
    }

    private void renderHeader(final GuiGraphics g, final ClientRuneSnapshot snapshot) {
        g.fill(left + 2, top + 2, left + panelW - 2, top + HEADER_H, RuneTheme.HEADER_BG);
        g.fill(left + 2, top + HEADER_H, left + panelW - 2, top + HEADER_H + 1, RuneTheme.BORDER_MID);

        g.drawString(this.font, Component.literal("SKYLLA").withStyle(ChatFormatting.BOLD),
                left + 10, top + 5, RuneTheme.ACCENT_PURPLE, true);

        Component progress = Component.translatable("gui.skylla.collection_progress",
                snapshot.ownedRunes().size(), RuneRegistry.size(), snapshot.activeRunes().size());
        g.drawString(this.font, progress, left + 10, top + 16, RuneTheme.TEXT_MUTED, false);

        Component coinsText = Component.translatable("gui.skylla.coins_short",
                String.format(Locale.ROOT, "%,d", Math.max(0L, snapshot.runicCoins())));
        int textW = this.font.width(coinsText);
        coinBoxW = textW + 14;
        coinBoxX = left + panelW - 22 - coinBoxW;
        int coinY = top + 7;
        g.fill(coinBoxX - 2, coinY - 2, coinBoxX + coinBoxW, coinY + 10, RuneTheme.PANEL_INNER);
        // Simple gold rune-coin glyph.
        g.fill(coinBoxX + 1, coinY + 1, coinBoxX + 5, coinY + 7, RuneTheme.COIN_GOLD);
        g.fill(coinBoxX + 2, coinY + 2, coinBoxX + 4, coinY + 6, 0xFF8A5A1D);
        g.drawString(this.font, coinsText, coinBoxX + 8, coinY, RuneTheme.COIN_GOLD, false);
    }

    private void renderRuneList(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final int mouseX,
            final int mouseY) {
        g.fill(listX, listTop, listX + listW, listTop + listH, RuneTheme.PANEL_INNER);

        boolean mouseInList = isInsideList(mouseX, mouseY);
        int hoveredIndex = mouseInList ? rowIndexAt(mouseY) : -1;

        g.enableScissor(listX, listTop, listX + listW, listTop + listH);
        if (visibleRunes.isEmpty()) {
            g.drawString(this.font, Component.translatable("gui.skylla.empty_category"),
                    listX + 4, listTop + 6, RuneTheme.TEXT_MUTED, false);
        }
        for (int i = 0; i < visibleRunes.size(); i++) {
            int rowY = listTop + i * ROW_H - (int) scrollOffset;
            if (rowY + ROW_H <= listTop || rowY >= listTop + listH) {
                continue;
            }
            RuneDefinition def = visibleRunes.get(i);
            boolean discovered = snapshot.isDiscovered(def.id());
            boolean selected = def.id().equals(selectedRune);
            boolean hovered = i == hoveredIndex;

            int bg = selected ? RuneTheme.ROW_SELECTED : hovered ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
            g.fill(listX + 1, rowY + 1, listX + listW - 1, rowY + ROW_H - 1, bg);
            if (selected) {
                int accent = discovered ? def.accentColor() : def.category().accentColor();
                g.fill(listX + 1, rowY + 1, listX + 3, rowY + ROW_H - 1, RuneTheme.opaque(accent));
            }

            RuneTheme.drawRuneIcon16(g, discovered ? def.icon() : RuneTheme.UNKNOWN_RUNE_ICON, listX + 4, rowY + 3);

            Component name = discovered
                    ? Component.translatable(def.translationKey())
                    : Component.translatable("gui.skylla.unknown_name");
            int nameColor = discovered ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
            int nameX = listX + 23;
            int maxNameW = listW - 34;
            if (this.font.width(name) > maxNameW) {
                String shortName = this.font.plainSubstrByWidth(name.getString(), Math.max(6, maxNameW - 6)) + "…";
                g.drawString(this.font, shortName, nameX, rowY + 7, nameColor, false);
            } else {
                g.drawString(this.font, name, nameX, rowY + 7, nameColor, false);
            }

            int statusColor = statusColor(snapshot, def.id());
            g.fill(listX + listW - 8, rowY + 9, listX + listW - 4, rowY + 13, statusColor);
        }
        g.disableScissor();

        // Scrollbar track & thumb
        g.fill(scrollbarX, listTop, scrollbarX + 2, listTop + listH, RuneTheme.DIVIDER);
        double max = maxScroll();
        if (max > 0.0D) {
            int thumbH = Math.max(12, (int) ((long) listH * listH / ((long) visibleRunes.size() * ROW_H)));
            int travel = listH - thumbH;
            int thumbY = listTop + (int) Math.round((scrollOffset / max) * travel);
            g.fill(scrollbarX - 1, thumbY, scrollbarX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }
    }

    private int statusColor(final ClientRuneSnapshot snapshot, final ResourceLocation id) {
        if (snapshot.isEffectivelyActive(id, SkyllaConfig.requireActivation())) {
            return RuneTheme.STATUS_ACTIVE;
        }
        if (snapshot.isOwned(id)) {
            return RuneTheme.STATUS_OWNED;
        }
        if (snapshot.isDiscovered(id)) {
            return RuneTheme.STATUS_DISCOVERED;
        }
        return RuneTheme.STATUS_LOCKED;
    }

    private void renderDetails(final GuiGraphics g, final ClientRuneSnapshot snapshot) {
        RuneDefinition def = selectedDefinition();
        if (def == null) {
            g.drawString(this.font, Component.translatable("gui.skylla.no_selection"),
                    detailX + 2, listTop + 6, RuneTheme.TEXT_MUTED, false);
            return;
        }

        boolean discovered = snapshot.isDiscovered(def.id());
        boolean owned = snapshot.isOwned(def.id());
        boolean active = snapshot.isEffectivelyActive(def.id(), SkyllaConfig.requireActivation());

        RuneTheme.drawRuneIcon32(g, discovered ? def.icon() : RuneTheme.UNKNOWN_RUNE_ICON, detailX + 1, listTop + 1);
        g.renderOutline(detailX, listTop, 34, 34, RuneTheme.BORDER_MID);

        int textX = detailX + 39;
        int textW = Math.max(20, detailW - 39);
        Component title = discovered
                ? Component.translatable(def.translationKey())
                : Component.translatable("gui.skylla.unknown_name");
        int titleColor = discovered ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
        drawTrimmed(g, title, textX, listTop + 1, textW, titleColor);

        Component rarity = discovered
                ? Component.translatable(def.rarity().translationKey())
                : Component.literal("???");
        drawTrimmed(g, rarity, textX, listTop + 12, textW,
                discovered ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_MUTED);

        drawTrimmed(g, Component.translatable(def.category().translationKey()),
                textX, listTop + 23, textW, RuneTheme.TEXT_SECONDARY);

        int dividerY = listTop + 37;
        g.fill(detailX, dividerY, detailX + detailW, dividerY + 1, RuneTheme.DIVIDER);

        int maxTextBottom = actionButton.getY() - 4;
        int y = dividerY + 5;

        Component statusLine = discovered
                ? Component.translatable(active ? "state.skylla.active"
                        : owned ? "state.skylla.inactive" : "state.skylla.discovered_only")
                : Component.translatable("gui.skylla.status.undiscovered");
        y = drawWrapped(g, statusLine, detailX + 1, y, detailW - 2, maxTextBottom,
                discovered ? statusColor(snapshot, def.id()) : RuneTheme.TEXT_LOCKED);
        y += 3;

        if (!discovered) {
            y = drawWrapped(g, Component.translatable("rune.skylla.unknown.desc"),
                    detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_SECONDARY);
            y += 4;
            // Server datapack overrides only exist locally when hosting an integrated server.
            String hintKey = Minecraft.getInstance().hasSingleplayerServer()
                    ? RuneMetadataService.discoveryHintKey(def)
                    : def.defaultDiscoveryHintKey();
            Component hint = Component.translatable("gui.skylla.discovery_hint",
                    Component.translatable(hintKey)).withStyle(ChatFormatting.ITALIC);
            drawWrapped(g, hint, detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_MUTED);
            return;
        }

        y = drawWrapped(g, Component.translatable(def.descriptionKey()),
                detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_PRIMARY);
        y += 4;

        if (SkyllaRunes.LIFESTEAL_ID.equals(def.id())) {
            y = drawWrapped(g, Component.translatable("gui.skylla.stat.lifesteal",
                            formatDecimal(SkyllaConfig.lifestealHealingPerHit())),
                    detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.STATUS_ACTIVE);
        } else if (SkyllaRunes.SHURA_ID.equals(def.id())) {
            y = drawWrapped(g, Component.translatable("gui.skylla.stat.shura",
                            formatDecimal(SkyllaConfig.shuraActivationChancePercent())),
                    detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.STATUS_ACTIVE);
        }
        if (def.ability() != null && y + font.lineHeight <= maxTextBottom) {
            Component projectileNote = Component.translatable(allowsProjectiles(def.id())
                    ? "gui.skylla.projectiles.yes" : "gui.skylla.projectiles.no");
            drawWrapped(g, projectileNote, detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_MUTED);
        }
    }

    private static boolean isLocallyKnownDisabled(final RuneDefinition def) {
        Minecraft mc = Minecraft.getInstance();
        // Dedicated-server datapack overrides are not mirrored on the client; on remote servers the
        // authoritative server rejects disabled runes and sends activation feedback.
        return mc.hasSingleplayerServer() && !RuneMetadataService.isEnabled(def);
    }

    private boolean allowsProjectiles(final ResourceLocation id) {
        if (SkyllaRunes.LIFESTEAL_ID.equals(id)) {
            return SkyllaConfig.lifestealAllowProjectiles();
        }
        if (SkyllaRunes.SHURA_ID.equals(id)) {
            return SkyllaConfig.shuraAllowProjectiles();
        }
        return false;
    }

    private void drawTrimmed(
            final GuiGraphics g,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int color) {
        if (this.font.width(text) > maxW) {
            String trimmed = this.font.plainSubstrByWidth(text.getString(), Math.max(4, maxW - 6)) + "…";
            g.drawString(this.font, trimmed, x, y, color, false);
        } else {
            g.drawString(this.font, text, x, y, color, false);
        }
    }

    /** Draws wrapped text clipped to {@code maxBottom}; returns the next Y position. */
    private int drawWrapped(
            final GuiGraphics g,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int maxBottom,
            final int color) {
        List<FormattedCharSequence> lines = this.font.split(text, Math.max(10, maxW));
        int cursorY = y;
        for (FormattedCharSequence line : lines) {
            if (cursorY + this.font.lineHeight > maxBottom) {
                break;
            }
            g.drawString(this.font, line, x, cursorY, color, false);
            cursorY += this.font.lineHeight + 1;
        }
        return cursorY;
    }

    private void renderTooltips(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final int mouseX,
            final int mouseY) {
        // Coin balance tooltip
        if (mouseX >= coinBoxX - 2 && mouseX < coinBoxX + coinBoxW && mouseY >= top + 5 && mouseY <= top + 19) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable("gui.skylla.tooltip.coins",
                            String.format(Locale.ROOT, "%,d", snapshot.runicCoins())).withStyle(ChatFormatting.GOLD),
                    Component.translatable("gui.skylla.tooltip.coins_earned", snapshot.totalCoinsEarned())
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("gui.skylla.tooltip.coins_spent", snapshot.totalCoinsSpent())
                            .withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }

        // Detail icon lore tooltip
        RuneDefinition selected = selectedDefinition();
        if (selected != null
                && snapshot.isDiscovered(selected.id())
                && mouseX >= detailX && mouseX < detailX + 34
                && mouseY >= listTop && mouseY < listTop + 34) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable(selected.translationKey())
                            .withStyle(selected.rarity().chatFormatting()),
                    Component.translatable(selected.loreKey()).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC)
            ), mouseX, mouseY);
            return;
        }

        if (!isInsideList(mouseX, mouseY)) {
            return;
        }
        int idx = rowIndexAt(mouseY);
        if (idx < 0 || idx >= visibleRunes.size()) {
            return;
        }
        RuneDefinition def = visibleRunes.get(idx);
        List<Component> tooltip = new ArrayList<>();
        if (snapshot.isDiscovered(def.id())) {
            tooltip.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()));
            tooltip.add(Component.translatable("message.skylla.rune_info.meta",
                            Component.translatable(def.rarity().translationKey()),
                            Component.translatable(def.category().translationKey()))
                    .withStyle(ChatFormatting.GRAY));
            Component state = Component.translatable(
                    snapshot.isEffectivelyActive(def.id(), SkyllaConfig.requireActivation()) ? "state.skylla.active"
                            : snapshot.isOwned(def.id()) ? "state.skylla.inactive" : "state.skylla.discovered_only");
            tooltip.add(state.copy().withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("rune.skylla.unknown").withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("rune.skylla.unknown.desc").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        g.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
    }

    private boolean isInsideList(final double mouseX, final double mouseY) {
        return mouseX >= listX && mouseX < listX + listW && mouseY >= listTop && mouseY < listTop + listH;
    }

    private int rowIndexAt(final double mouseY) {
        return (int) Math.floor((mouseY - listTop + scrollOffset) / ROW_H);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (mouseX >= scrollbarX - 2 && mouseX <= scrollbarX + 4 && mouseY >= listTop && mouseY < listTop + listH) {
                if (maxScroll() > 0.0D) {
                    draggingScrollbar = true;
                    updateScrollFromMouse(mouseY);
                }
                return true;
            }
            if (isInsideList(mouseX, mouseY)) {
                int idx = rowIndexAt(mouseY);
                if (idx >= 0 && idx < visibleRunes.size()) {
                    RuneDefinition def = visibleRunes.get(idx);
                    if (!def.id().equals(selectedRune)) {
                        selectedRune = def.id();
                        Minecraft.getInstance().getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.7F));
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(
            final double mouseX,
            final double mouseY,
            final int button,
            final double dragX,
            final double dragY) {
        if (draggingScrollbar && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (draggingScrollbar && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollFromMouse(final double mouseY) {
        int contentH = visibleRunes.size() * ROW_H;
        int thumbH = Math.max(12, (int) ((long) listH * listH / Math.max(1L, contentH)));
        int travel = Math.max(1, listH - thumbH);
        double ratio = Mth.clamp((mouseY - listTop - thumbH / 2.0D) / travel, 0.0D, 1.0D);
        scrollOffset = ratio * maxScroll();
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (mouseY >= listTop && mouseY < listTop + listH && mouseX >= listX && mouseX < left + panelW - 6) {
            if (maxScroll() > 0.0D) {
                scrollOffset = Mth.clamp(scrollOffset - delta * SCROLL_STEP, 0.0D, maxScroll());
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (SkyllaKeyBindings.OPEN_MENU.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        if (!visibleRunes.isEmpty() && (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP)) {
            int current = 0;
            for (int i = 0; i < visibleRunes.size(); i++) {
                if (visibleRunes.get(i).id().equals(selectedRune)) {
                    current = i;
                    break;
                }
            }
            int next = Mth.clamp(current + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, visibleRunes.size() - 1);
            selectedRune = visibleRunes.get(next).id();
            ensureRowVisible(next);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void ensureRowVisible(final int index) {
        double rowTop = index * (double) ROW_H;
        if (rowTop < scrollOffset) {
            scrollOffset = rowTop;
        } else if (rowTop + ROW_H > scrollOffset + listH) {
            scrollOffset = Math.min(maxScroll(), rowTop + ROW_H - listH);
        }
    }

    private static String formatDecimal(final double value) {
        if (value == Math.rint(value)) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
