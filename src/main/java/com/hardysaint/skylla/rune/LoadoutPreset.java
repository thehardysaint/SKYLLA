package com.hardysaint.skylla.rune;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * v0.3.0 saved attunement preset (slots 1..3): optional short label + ordered rune IDs. Presets are
 * always re-filtered against current ownership, enabled state, one-per-family, and maxActiveRunes on apply.
 */
public record LoadoutPreset(int slot, String name, List<ResourceLocation> runeIds) {
    public static final int MIN_SLOT = 1;
    public static final int MAX_SLOT = 3;
    public static final int MAX_NAME_LENGTH = 24;
    public static final int MAX_RUNES = 64;

    public LoadoutPreset {
        name = sanitizeName(name);
        runeIds = sanitizeRunes(runeIds);
    }

    public static boolean isValidSlot(final int slot) {
        return slot >= MIN_SLOT && slot <= MAX_SLOT;
    }

    /** Strips control/format characters &amp; trims to 24 code points (surrogate-safe). */
    public static String sanitizeName(final String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.strip();
        StringBuilder out = new StringBuilder(Math.min(trimmed.length(), MAX_NAME_LENGTH));
        int count = 0;
        for (int i = 0; i < trimmed.length() && count < MAX_NAME_LENGTH; ) {
            int cp = trimmed.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (Character.isISOControl(cp) || type == Character.FORMAT || type == Character.SURROGATE) {
                continue;
            }
            out.appendCodePoint(cp);
            count++;
        }
        return out.toString().strip();
    }

    public static List<ResourceLocation> sanitizeRunes(final List<ResourceLocation> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<ResourceLocation> unique = new LinkedHashSet<>();
        for (ResourceLocation id : raw) {
            if (id != null && unique.size() < MAX_RUNES) {
                unique.add(id);
            }
        }
        List<ResourceLocation> sorted = new ArrayList<>(unique);
        sorted.sort(RuneLoadout::compareIds);
        return List.copyOf(sorted);
    }

    public CompoundTag saveNBT() {
        CompoundTag tag = new CompoundTag();
        if (!name.isEmpty()) {
            tag.putString("Name", name);
        }
        ListTag list = new ListTag();
        for (ResourceLocation id : runeIds) {
            list.add(StringTag.valueOf(id.toString()));
        }
        tag.put("Runes", list);
        return tag;
    }

    public static LoadoutPreset loadNBT(final int slot, final CompoundTag tag) {
        List<ResourceLocation> ids = new ArrayList<>();
        ListTag list = tag.getList("Runes", Tag.TAG_STRING);
        for (int i = 0; i < list.size() && ids.size() < MAX_RUNES; i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null) {
                ids.add(id);
            }
        }
        return new LoadoutPreset(slot, tag.getString("Name"), ids);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeVarInt(slot);
        buf.writeUtf(name, MAX_NAME_LENGTH * 4);
        buf.writeVarInt(runeIds.size());
        for (ResourceLocation id : runeIds) {
            buf.writeResourceLocation(id);
        }
    }

    public static LoadoutPreset decode(final FriendlyByteBuf buf) {
        int slot = buf.readVarInt();
        String name = buf.readUtf(MAX_NAME_LENGTH * 4);
        int count = Math.max(0, Math.min(MAX_RUNES, buf.readVarInt()));
        List<ResourceLocation> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readResourceLocation());
        }
        // Preserve raw wire slot so S2CSyncProfilePacket can drop out-of-range slots instead of
        // coercing a corrupt slot 0/9 into slot 1 and shadowing a legitimate preset.
        return new LoadoutPreset(slot, name, ids);
    }
}
