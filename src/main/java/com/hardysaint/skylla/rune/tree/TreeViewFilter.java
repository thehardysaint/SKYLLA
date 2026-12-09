package com.hardysaint.skylla.rune.tree;

/**
 * Pure lineage-tier filter for the giant constellation view (works alongside text &amp; category filters).
 * Kept client-free so GameTests can verify the filter semantics directly.
 */
public enum TreeViewFilter {
    ALL("gui.skylla.tree.tier.all", 1, 10),
    KEYSTONES("gui.skylla.tree.tier.keystones", 5, 10),
    ASCENDED("gui.skylla.tree.tier.ascended", 6, 10),
    TRANSCENDENT("gui.skylla.tree.tier.transcendent", 7, 10),
    ASCENDANT("gui.skylla.tree.tier.ascendant", 8, 10),
    ETERNAL("gui.skylla.tree.tier.eternal", 9, 10);

    private final String translationKey;
    private final int minLevel;
    private final int maxLevel;

    TreeViewFilter(final String translationKey, final int minLevel, final int maxLevel) {
        this.translationKey = translationKey;
        this.minLevel = minLevel;
        this.maxLevel = maxLevel;
    }

    public String translationKey() {
        return translationKey;
    }

    public int minLevel() {
        return minLevel;
    }

    public boolean matchesLevel(final int level) {
        return level >= minLevel && level <= maxLevel;
    }

    public TreeViewFilter next() {
        TreeViewFilter[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static TreeViewFilter byOrdinal(final int ordinal) {
        TreeViewFilter[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ALL;
    }
}
