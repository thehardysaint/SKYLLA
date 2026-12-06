package com.hardysaint.skylla.rune;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * Pure, headless-testable search & sort pipeline for Collection and Rune Store lists.
 * Undiscovered runes never match hidden names, IDs, or rarities so searching cannot spoil unlocks.
 */
public final class RuneListFilter {
    public enum SortMode {
        DEFAULT("gui.skylla.sort.default"),
        STATUS("gui.skylla.sort.status"),
        RARITY("gui.skylla.sort.rarity"),
        NAME("gui.skylla.sort.name"),
        PRICE("gui.skylla.sort.price");

        private final String translationKey;

        SortMode(final String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public SortMode next() {
            SortMode[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    private RuneListFilter() {
    }

    public static boolean matchesQuery(
            final RuneDefinition def,
            final String rawQuery,
            final boolean revealed,
            final String displayName,
            final String categoryName) {
        String q = normalize(rawQuery);
        if (q.isEmpty()) {
            return true;
        }
        if (normalize(categoryName).contains(q) || def.category().id().getPath().contains(q)) {
            return true;
        }
        if (!revealed) {
            return q.contains("?") || (q.length() >= 2 && "undiscovered".startsWith(q));
        }
        return def.id().getPath().contains(q)
                || def.id().toString().contains(q)
                || normalize(displayName).contains(q)
                || def.rarity().name().toLowerCase(Locale.ROOT).contains(q);
    }

    public static List<RuneDefinition> apply(
            final List<RuneDefinition> input,
            final String query,
            final Predicate<RuneDefinition> revealed,
            final Function<RuneDefinition, String> nameFn,
            final Function<RuneDefinition, String> categoryFn,
            final SortMode sort,
            final ToLongFunction<RuneDefinition> priceFn,
            final Predicate<RuneDefinition> ownedFn,
            final Predicate<RuneDefinition> activeFn,
            final boolean ownedFirst) {
        List<RuneDefinition> filtered = input.stream()
                .filter(def -> matchesQuery(def, query, revealed.test(def), nameFn.apply(def), categoryFn.apply(def)))
                .toList();
        SortMode mode = sort == null ? SortMode.DEFAULT : sort;
        if (mode == SortMode.DEFAULT) {
            return filtered;
        }
        Comparator<RuneDefinition> tieBreak = Comparator
                .comparingInt((RuneDefinition def) -> def.rarity().sortOrder()).reversed()
                .thenComparingInt(def -> def.category().sortOrder())
                .thenComparing(def -> def.id().toString());
        Comparator<RuneDefinition> comparator = switch (mode) {
            case DEFAULT -> tieBreak;
            case RARITY -> tieBreak;
            case NAME -> Comparator.comparing(
                            (RuneDefinition def) -> normalize(nameFn.apply(def)),
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(def -> def.id().toString());
            case PRICE -> Comparator.comparingLong(priceFn).thenComparing(tieBreak);
            case STATUS -> Comparator
                    .comparing((RuneDefinition def) -> ownedFn.test(def), Comparator.reverseOrder())
                    .thenComparing((RuneDefinition def) -> activeFn.test(def), Comparator.reverseOrder())
                    .thenComparing(tieBreak);
        };
        if (mode == SortMode.STATUS && !ownedFirst) {
            // Store: unowned runes surface first, then rarity/category ordering.
            comparator = Comparator
                    .comparing((RuneDefinition def) -> ownedFn.test(def))
                    .thenComparing(tieBreak);
        }
        return filtered.stream().sorted(comparator).toList();
    }

    private static String normalize(final String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
