package com.hardysaint.skylla.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Language-aware plain-string cache for hot client render paths (HUD chips, tree node labels,
 * inspector readouts, store cards). Previously several classes froze {@code Component.translatable(...)}
 * into {@code static final String} fields at class load, so changing Minecraft's language left parts of
 * the HUD &amp; menu in the old language until restart. This cache invalidates automatically whenever
 * {@code LanguageManager.getSelected()} changes and performs zero allocations on steady-state frames.
 */
public final class ClientLang {
    private static String activeLanguage = "";
    private static final Map<String, String> PLAIN_CACHE = new HashMap<>();
    /** translationKey -> (prefix -> rendered): avoids concatenating a composite cache key on every hit. */
    private static final Map<String, Map<String, String>> PREFIXED_CACHE = new HashMap<>();

    private ClientLang() {
    }

    private static void syncLanguage() {
        String selected = Minecraft.getInstance().getLanguageManager().getSelected();
        if (!selected.equals(activeLanguage)) {
            activeLanguage = selected;
            PLAIN_CACHE.clear();
            PREFIXED_CACHE.clear();
        }
    }

    public static String tr(final String translationKey) {
        syncLanguage();
        String cached = PLAIN_CACHE.get(translationKey);
        if (cached == null) {
            cached = Component.translatable(translationKey).getString();
            PLAIN_CACHE.put(translationKey, cached);
        }
        return cached;
    }

    public static String prefixed(final String prefix, final String translationKey) {
        syncLanguage();
        Map<String, String> byPrefix = PREFIXED_CACHE.get(translationKey);
        if (byPrefix != null) {
            String cached = byPrefix.get(prefix);
            if (cached != null) {
                return cached;
            }
        }
        String built = prefix + Component.translatable(translationKey).getString();
        if (byPrefix == null) {
            byPrefix = new HashMap<>(2);
            PREFIXED_CACHE.put(translationKey, byPrefix);
        }
        byPrefix.put(prefix, built);
        return built;
    }

    public static void clear() {
        activeLanguage = "";
        PLAIN_CACHE.clear();
        PREFIXED_CACHE.clear();
    }
}
