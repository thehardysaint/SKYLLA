package com.hardysaint.skylla.discovery;

import java.util.Locale;

/**
 * Ways a rune can be discovered or unlocked. Extensible for future quests and exploration systems.
 */
public enum DiscoverySource {
    COMMAND,
    ENTITY_KILL,
    ADVANCEMENT,
    STORE,
    CHEST,
    EXPLORATION,
    QUEST;

    public String translationKey() {
        return "discovery_source.skylla." + name().toLowerCase(Locale.ROOT);
    }
}
