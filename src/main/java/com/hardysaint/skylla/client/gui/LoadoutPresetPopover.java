package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientLang;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.LoadoutPreview;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket;
import com.hardysaint.skylla.rune.LoadoutPreset;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * v0.3.0 Attunement Presets sheet: three server-persisted loadout slots with live resolution previews
 * (added / removed / unavailable runes), one-click Apply, snapshot Save, and Clear. All commits are
 * intent-only C2S packets re-validated against server ownership &amp; activation rules.
 */
public final class LoadoutPresetPopover {
    private static final int ROW_H = 34;
    private static final int HEADER_H = 32;
    private static final int FOOTER_H = 18;
    private static final int[] SLOT_COLORS = {
            RuneTheme.ACCENT_PURPLE, RuneTheme.STATUS_ACTIVE, RuneTheme.ACCENT_TRANSCENDENT
    };

    private record SlotWidgets(
            int slot,
            RuneMenuButton applyButton,
            RuneMenuButton saveButton,
            RuneMenuButton clearButton) {
    }

    private final RuneMenuScreen host;
    private final List<SlotWidgets> slots = new ArrayList<>();
    private Rect bounds = new Rect(0, 0, 0, 0);
    private boolean visible;
    private long builtRevision = Long.MIN_VALUE;
    private ClientEconomySnapshot builtEconomy;

    public LoadoutPresetPopover(final RuneMenuScreen host) {
        this.host = host;
        for (int slot = LoadoutPreset.MIN_SLOT; slot <= LoadoutPreset.MAX_SLOT; slot++) {
            final int s = slot;
            int accent = SLOT_COLORS[(slot - 1) % SLOT_COLORS.length];
            RuneMenuButton apply = new RuneMenuButton(0, 0, 38, 15,
                    Component.translatable("gui.skylla.loadout.apply"), accent,
                    () -> request(s, C2SLoadoutPresetPacket.Action.APPLY));
            apply.tooltip(() -> slotTooltip(s, true));
            RuneMenuButton save = new RuneMenuButton(0, 0, 36, 15,
                    Component.translatable("gui.skylla.loadout.save"), RuneTheme.COIN_GOLD,
                    () -> request(s, C2SLoadoutPresetPacket.Action.SAVE));
            save.tooltip(() -> List.of(
                    Component.translatable("gui.skylla.loadout.save_tip", s).withStyle(ChatFormatting.GOLD),
                    Component.translatable("gui.skylla.loadout.save_tip_count",
                            host.profile().activeRunes().size()).withStyle(ChatFormatting.GRAY)));
            RuneMenuButton clear = new RuneMenuButton(0, 0, 15, 15, Component.literal("×"),
                    RuneTheme.DANGER, () -> request(s, C2SLoadoutPresetPacket.Action.CLEAR));
            clear.tooltip(Component.translatable("gui.skylla.loadout.clear_tip", s));
            slots.add(new SlotWidgets(s, apply, save, clear));
        }
    }

    public void reattach() {
        for (SlotWidgets sw : slots) {
            host.addShellWidget(sw.applyButton());
            host.addShellWidget(sw.saveButton());
            host.addShellWidget(sw.clearButton());
        }
        builtRevision = Long.MIN_VALUE;
        builtEconomy = null;
    }

    public void layout(final Rect rect) {
        this.bounds = rect;
        int pad = 7;
        int innerW = Math.max(80, rect.w() - pad * 2);
        for (int i = 0; i < slots.size(); i++) {
            SlotWidgets sw = slots.get(i);
            int rowY = rect.y() + HEADER_H + i * ROW_H;
            int btnY = rowY + 16;
            int clearW = 15;
            int saveW = innerW >= 190 ? 38 : 34;
            int applyW = innerW >= 190 ? 42 : 36;
            int right = rect.right() - pad;
            sw.clearButton().setBounds(right - clearW, btnY, clearW, 15);
            sw.saveButton().setBounds(right - clearW - 3 - saveW, btnY, saveW, 15);
            sw.applyButton().setBounds(right - clearW - 3 - saveW - 3 - applyW, btnY, applyW, 15);
        }
        builtRevision = Long.MIN_VALUE;
    }

    public static int preferredHeight() {
        return HEADER_H + LoadoutPreset.MAX_SLOT * ROW_H + FOOTER_H;
    }

    public void setVisible(final boolean value) {
        this.visible = value;
        if (!value) {
            for (SlotWidgets sw : slots) {
                sw.applyButton().visible = false;
                sw.saveButton().visible = false;
                sw.clearButton().visible = false;
            }
        } else {
            refreshWidgets(true);
        }
    }

    public boolean isVisible() {
        return visible;
    }

    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return visible && bounds.contains(mouseX, mouseY);
    }

    /** Client pre-checked intent sender shared by slot buttons and RuneMenuScreen Ctrl+1..3 shortcuts. */
    public void request(final int slot, final C2SLoadoutPresetPacket.Action action) {
        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        if (profile.revision() < 0L || !economy.synced()) {
            host.showToast(Component.translatable("gui.skylla.syncing"), RuneTheme.TEXT_MUTED);
            return;
        }
        LoadoutPreview.Diff diff = LoadoutPreview.inspect(slot, profile, economy);
        if (action == C2SLoadoutPresetPacket.Action.SAVE) {
            if (!economy.requireActivation()) {
                host.showToast(Component.translatable("message.skylla.loadout.not_required", slot),
                        RuneTheme.WARNING);
                host.playUiClick(0.65F);
                return;
            }
            if (profile.activeRunes().isEmpty()) {
                host.showToast(Component.translatable("message.skylla.loadout.empty", slot), RuneTheme.WARNING);
                host.playUiClick(0.65F);
                return;
            }
        } else if (action == C2SLoadoutPresetPacket.Action.APPLY) {
            if (!economy.requireActivation()) {
                host.showToast(Component.translatable("message.skylla.loadout.not_required", slot),
                        RuneTheme.WARNING);
                host.playUiClick(0.65F);
                return;
            }
            if (!diff.saved()) {
                host.showToast(Component.translatable("gui.skylla.loadout.unsaved_toast", slot),
                        RuneTheme.TEXT_MUTED);
                host.playUiClick(0.65F);
                return;
            }
            if (!diff.canApply()) {
                host.showToast(Component.translatable("message.skylla.loadout.no_usable", slot),
                        RuneTheme.DANGER);
                host.playUiClick(0.65F);
                return;
            }
        }
        String label = action == C2SLoadoutPresetPacket.Action.SAVE ? "Set " + slot : "";
        SkyllaNetwork.CHANNEL.sendToServer(new C2SLoadoutPresetPacket(slot, action, label));
        int toastCol = action == C2SLoadoutPresetPacket.Action.CLEAR ? RuneTheme.TEXT_MUTED
                : action == C2SLoadoutPresetPacket.Action.SAVE ? RuneTheme.COIN_GOLD : RuneTheme.STATUS_ACTIVE;
        String toastKey = action == C2SLoadoutPresetPacket.Action.APPLY ? "gui.skylla.loadout.sent_apply"
                : action == C2SLoadoutPresetPacket.Action.SAVE ? "gui.skylla.loadout.sent_save"
                : "gui.skylla.loadout.sent_clear";
        host.showToast(Component.translatable(toastKey, slot), toastCol);
        host.playUiClick(action == C2SLoadoutPresetPacket.Action.APPLY ? 1.2F : 0.95F);
    }

    private void refreshWidgets(final boolean force) {
        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        if (!force && builtRevision == profile.revision() && builtEconomy == economy) {
            return;
        }
        builtRevision = profile.revision();
        builtEconomy = economy;
        boolean ready = visible && profile.revision() >= 0L && economy.synced();
        for (SlotWidgets sw : slots) {
            LoadoutPreview.Diff diff = LoadoutPreview.inspect(sw.slot(), profile, economy);
            sw.applyButton().visible = visible;
            sw.saveButton().visible = visible;
            sw.clearButton().visible = visible && diff.saved();
            sw.applyButton().active = ready && diff.canApply() && !diff.alreadyActive();
            sw.applyButton().setMessage(Component.translatable(diff.alreadyActive()
                    ? "gui.skylla.loadout.applied_short" : "gui.skylla.loadout.apply"));
            sw.saveButton().active = ready && economy.requireActivation()
                    && !profile.activeRunes().isEmpty();
            sw.clearButton().active = ready;
        }
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (!visible || bounds.isEmpty()) {
            return;
        }
        refreshWidgets(false);
        Font font = host.uiFont();
        RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(),
                RuneTheme.PANEL_SOLID, RuneTheme.BORDER_GLOW);
        GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 20,
                RuneTheme.HEADER_BG);
        GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 20, bounds.right() - 1, bounds.y() + 21,
                RuneTheme.DIVIDER);
        g.drawString(font, Component.translatable("gui.skylla.loadout.title").withStyle(ChatFormatting.BOLD),
                bounds.x() + 8, bounds.y() + 6, RuneTheme.TEXT_PRIMARY, false);
        GuiDraw.drawTrimmed(g, font, Component.translatable("gui.skylla.loadout.subtitle"),
                bounds.x() + 8, bounds.y() + 22, bounds.w() - 16, RuneTheme.TEXT_MUTED, false);

        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        int pad = 7;
        int innerW = bounds.w() - pad * 2;
        for (int i = 0; i < slots.size(); i++) {
            SlotWidgets sw = slots.get(i);
            int slot = sw.slot();
            int rowY = bounds.y() + HEADER_H + i * ROW_H;
            int rowX = bounds.x() + pad;
            boolean rowHover = GuiDraw.inside(mouseX, mouseY, rowX, rowY, innerW, ROW_H - 2);
            GuiDraw.rect(g, rowX, rowY, rowX + innerW, rowY + ROW_H - 2,
                    rowHover ? RuneTheme.ROW_HOVER : RuneTheme.PANEL_INNER);
            int accent = SLOT_COLORS[(slot - 1) % SLOT_COLORS.length];
            GuiDraw.rect(g, rowX, rowY, rowX + 2, rowY + ROW_H - 2, accent);

            LoadoutPreset preset = profile.loadoutPresets().get(slot);
            LoadoutPreview.Diff diff = LoadoutPreview.inspect(slot, profile, economy);
            String badge = Integer.toString(slot);
            g.drawString(font, badge, rowX + 6, rowY + 4, accent, false);
            int nameX = rowX + 16;
            String summary = diffSummary(diff);
            int sumW = font.width(summary);
            String name = diff.saved() ? LoadoutPreview.displayName(preset, slot)
                    : ClientLang.tr("gui.skylla.loadout.empty_slot");
            GuiDraw.drawTrimmed(g, font, name, nameX, rowY + 4,
                    Math.max(18, innerW - 18 - sumW - 6),
                    diff.saved() ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_MUTED, false);
            g.drawString(font, summary, rowX + innerW - 3 - sumW, rowY + 4,
                    summaryColor(diff), false);
        }

        int fy = bounds.bottom() - FOOTER_H + 4;
        int max = economy.displayTuning().maxActiveRunes();
        Component hint = !economy.requireActivation()
                ? Component.translatable("gui.skylla.loadout.footer_always")
                : max >= 0 ? Component.translatable("gui.skylla.loadout.footer_capped", max)
                : Component.translatable("gui.skylla.loadout.footer");
        GuiDraw.drawTrimmed(g, font, hint, bounds.x() + 8, fy, bounds.w() - 16, RuneTheme.TEXT_MUTED, false);
    }

    /** Pure summary string builder kept deterministic for tooltips & tests. */
    public static String diffSummary(final LoadoutPreview.Diff diff) {
        if (!diff.saved()) {
            return "—";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(diff.resolved().size()).append(" ⚡");
        if (!diff.added().isEmpty()) {
            sb.append(" +").append(diff.added().size());
        }
        if (!diff.removed().isEmpty()) {
            sb.append(" -").append(diff.removed().size());
        }
        if (!diff.unavailable().isEmpty()) {
            sb.append(" !").append(diff.unavailable().size());
        }
        return sb.toString();
    }

    private static int summaryColor(final LoadoutPreview.Diff diff) {
        if (!diff.saved()) {
            return RuneTheme.TEXT_LOCKED;
        }
        if (!diff.unavailable().isEmpty() || diff.resolved().isEmpty()) {
            return RuneTheme.WARNING;
        }
        if (diff.alreadyActive()) {
            return RuneTheme.STATUS_ACTIVE;
        }
        return RuneTheme.TEXT_SECONDARY;
    }

    private List<Component> slotTooltip(final int slot, final boolean includeHint) {
        ClientRuneSnapshot profile = host.profile();
        LoadoutPreset preset = profile.loadoutPresets().get(slot);
        LoadoutPreview.Diff diff = LoadoutPreview.inspect(slot, profile, host.economy());
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.skylla.loadout.tip_header",
                slot, LoadoutPreview.displayName(preset, slot)).withStyle(ChatFormatting.AQUA));
        if (!diff.saved()) {
            lines.add(Component.translatable("gui.skylla.loadout.tip_unsaved").withStyle(ChatFormatting.GRAY));
            return List.copyOf(lines);
        }
        lines.add(Component.translatable("gui.skylla.loadout.tip_counts",
                diff.resolved().size(), diff.added().size(), diff.removed().size(), diff.unavailable().size())
                .withStyle(ChatFormatting.GRAY));
        appendRuneList(lines, "gui.skylla.loadout.tip_resolved", diff.resolved(), ChatFormatting.GREEN);
        appendRuneList(lines, "gui.skylla.loadout.tip_unavailable", diff.unavailable(), ChatFormatting.RED);
        if (includeHint) {
            lines.add(Component.translatable(diff.alreadyActive()
                    ? "gui.skylla.loadout.tip_already" : "gui.skylla.loadout.tip_apply")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return List.copyOf(lines);
    }

    private static void appendRuneList(
            final List<Component> out, final String headerKey,
            final List<ResourceLocation> ids, final ChatFormatting color) {
        if (ids.isEmpty()) {
            return;
        }
        out.add(Component.translatable(headerKey).withStyle(color));
        int limit = Math.min(8, ids.size());
        for (int i = 0; i < limit; i++) {
            ResourceLocation id = ids.get(i);
            RuneDefinition def = RuneRegistry.get(id).orElse(null);
            Component name = def != null ? Component.translatable(def.translationKey())
                    : Component.literal(id.toString());
            out.add(Component.literal(" • ").append(name).withStyle(ChatFormatting.GRAY));
        }
        if (ids.size() > limit) {
            out.add(Component.translatable("gui.skylla.loadout.tip_more", ids.size() - limit)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    public void renderTooltips(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (!visible) {
            return;
        }
        for (SlotWidgets sw : slots) {
            sw.applyButton().renderTooltipIfHovered(g, host.uiFont(), mouseX, mouseY);
            sw.saveButton().renderTooltipIfHovered(g, host.uiFont(), mouseX, mouseY);
            sw.clearButton().renderTooltipIfHovered(g, host.uiFont(), mouseX, mouseY);
        }
    }

    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        return capturesMouse(mouseX, mouseY);
    }

    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        return capturesMouse(mouseX, mouseY);
    }

    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        return capturesMouse(mouseX, mouseY);
    }

    public boolean mouseDragged(
            final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        return capturesMouse(mouseX, mouseY);
    }

    @Nullable
    SlotWidgets debugSlot(final int slot) {
        return slot >= LoadoutPreset.MIN_SLOT && slot <= LoadoutPreset.MAX_SLOT ? slots.get(slot - 1) : null;
    }
}
