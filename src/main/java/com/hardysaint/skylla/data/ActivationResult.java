package com.hardysaint.skylla.data;

/**
 * Outcome of a rune activation/deactivation request, validated on the server.
 */
public enum ActivationResult {
    ACTIVATED(true),
    DEACTIVATED(true),
    ALREADY_IN_STATE(false),
    UNKNOWN_RUNE(false),
    RUNE_DISABLED(false),
    NOT_OWNED(false),
    MAX_ACTIVE_REACHED(false),
    ACTIVATION_NOT_REQUIRED(false);

    private final boolean changed;

    ActivationResult(final boolean changed) {
        this.changed = changed;
    }

    public boolean changed() {
        return changed;
    }

    public String translationKey() {
        return "message.skylla.activation." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
