package com.hardysaint.skylla.rune;

import net.minecraft.ChatFormatting;

import java.util.Locale;

/**
 * Rarity tiers supported by SKYLLA. Higher tiers carry brighter accents and sort after lower tiers.
 */
public enum RuneRarity {
    COMMON(0, 0xB8BEC7, ChatFormatting.GRAY),
    UNCOMMON(1, 0x6EE787, ChatFormatting.GREEN),
    RARE(2, 0x58A6FF, ChatFormatting.AQUA),
    EPIC(3, 0xBC8CFF, ChatFormatting.LIGHT_PURPLE),
    LEGENDARY(4, 0xF0B35A, ChatFormatting.GOLD),
    MYTHICAL(5, 0xF45B9A, ChatFormatting.LIGHT_PURPLE),
    RELIC(6, 0xFF8A5C, ChatFormatting.RED),
    TRANSCENDENT(7, 0x9BF6FF, ChatFormatting.AQUA);

    private final int sortOrder;
    private final int accentColor;
    private final ChatFormatting chatFormatting;
    private final String translationKey;

    RuneRarity(final int sortOrder, final int accentColor, final ChatFormatting chatFormatting) {
        this.sortOrder = sortOrder;
        this.accentColor = accentColor;
        this.chatFormatting = chatFormatting;
        this.translationKey = "rarity.skylla." + name().toLowerCase(Locale.ROOT);
    }

    public int sortOrder() {
        return sortOrder;
    }

    /** RGB color in 0xRRGGBB form. */
    public int accentColor() {
        return accentColor;
    }

    public ChatFormatting chatFormatting() {
        return chatFormatting;
    }

    public String translationKey() {
        return translationKey;
    }

    /** Mythical V and above are endgame keystones with constellation coronae. */
    public boolean isKeystone() {
        return sortOrder >= MYTHICAL.sortOrder;
    }

    /** Relic VI and Transcendent VII are ascended tiers above Mythical. */
    public boolean isAscended() {
        return sortOrder >= RELIC.sortOrder;
    }

    /** Resolves by explicit {@link #sortOrder()} (ordinal-independent), defaulting to COMMON. */
    public static RuneRarity fromSortOrder(final int order) {
        for (RuneRarity rarity : values()) {
            if (rarity.sortOrder == order) {
                return rarity;
            }
        }
        return order >= TRANSCENDENT.sortOrder ? TRANSCENDENT : COMMON;
    }
}
