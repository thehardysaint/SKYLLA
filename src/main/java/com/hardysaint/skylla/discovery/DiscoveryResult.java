package com.hardysaint.skylla.discovery;

import java.util.Locale;

public enum DiscoveryResult {
    DISCOVERED_AND_UNLOCKED(true, true),
    UNLOCKED(true, true),
    DISCOVERED(true, false),
    ALREADY_OWNED(false, true),
    ALREADY_DISCOVERED(false, false),
    UNKNOWN_RUNE(false, false),
    RUNE_DISABLED(false, false);

    private final boolean changed;
    private final boolean ownedAfter;

    DiscoveryResult(final boolean changed, final boolean ownedAfter) {
        this.changed = changed;
        this.ownedAfter = ownedAfter;
    }

    public boolean changed() {
        return changed;
    }

    public boolean ownedAfter() {
        return ownedAfter;
    }

    public String translationKey() {
        return "message.skylla.discovery." + name().toLowerCase(Locale.ROOT);
    }
}
