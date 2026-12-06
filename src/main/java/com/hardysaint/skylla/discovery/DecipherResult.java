package com.hardysaint.skylla.discovery;

/** Outcome of deciphering (right-clicking) a Sealed Rune tome on the server. */
public enum DecipherResult {
    UNLOCKED(true, false, "message.skylla.tome.deciphered_bar"),
    SALVAGED(true, false, "message.skylla.tome.salvaged_bar"),
    UNBOUND(false, false, "message.skylla.tome.unbound"),
    UNKNOWN_RUNE(false, false, "message.skylla.tome.unknown_rune"),
    RUNE_DISABLED(false, true, "message.skylla.tome.rune_disabled"),
    SALVAGE_DISABLED(false, true, "message.skylla.tome.salvage_disabled"),
    BALANCE_FULL(false, false, "message.skylla.sell.balance_full"),
    NO_PROFILE(false, false, "message.skylla.no_profile");

    private final boolean changed;
    private final boolean takesRuneName;
    private final String translationKey;

    DecipherResult(final boolean changed, final boolean takesRuneName, final String translationKey) {
        this.changed = changed;
        this.takesRuneName = takesRuneName;
        this.translationKey = translationKey;
    }

    public boolean changed() {
        return changed;
    }

    public boolean takesRuneName() {
        return takesRuneName;
    }

    public String translationKey() {
        return translationKey;
    }
}
