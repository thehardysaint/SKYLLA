package com.hardysaint.skylla.rune.tree;

/**
 * Pure lineage-tier filter for the giant constellation view (works alongside text &amp; category filters).
 * Kept client-free so GameTests can verify the filter semantics directly.
 */
public enum TreeViewFilter {
    ALL("gui.skylla.tree.tier.all", 1, 7),
    KEYSTONES("gui.skylla.tree.tier.keystones", 5, 7),
    ASCENDED("gui.skylla.tree.tier.ascended", 6, 7),
    TRANSCENDENT("gui.skylla.tree.tier.transcendent", 7, 7);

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
