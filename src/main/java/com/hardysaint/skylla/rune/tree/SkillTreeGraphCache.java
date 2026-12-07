package com.hardysaint.skylla.rune.tree;

import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Single-entry memo for the immutable constellation layout, keyed by identity of the active rules
 * snapshot plus rune count and datapack metadata version.
 *
 * <p>Opening the Rune Menu constructs a fresh view every time while the underlying economy/rules
 * snapshot usually has not changed. Reusing the relaxed DAG across view instances avoids re-running
 * the 72-iteration O(n^2) separation pass, cycle repair, and registry sorts on every open or resize.
 * Category/rune suppliers are only invoked on a cache miss.</p>
 *
 * <p>Contains no {@code net.minecraft.client.*} references so cache identity, invalidation, and
 * layout equivalence are verified headlessly in GameTests.</p>
 */
public final class SkillTreeGraphCache {
    @Nullable
    private static Object cachedRulesIdentity;
    private static int cachedRuneCount = -1;
    private static long cachedRulesVersion = Long.MIN_VALUE;
    @Nullable
    private static SkillTreeGraph cachedGraph;
    private static long buildCount;

    private SkillTreeGraphCache() {
    }

    public static synchronized SkillTreeGraph getOrBuild(
            @Nullable final Object rulesIdentity,
            final int runeCount,
            final long rulesVersion,
            final Supplier<? extends Collection<RuneCategory>> categories,
            final Supplier<? extends Collection<RuneDefinition>> runes,
            final Function<ResourceLocation, SkillTreeGraph.TreeOverride> overrides) {
        if (rulesIdentity != null
                && cachedGraph != null
                && cachedRulesIdentity == rulesIdentity
                && cachedRuneCount == runeCount
                && cachedRulesVersion == rulesVersion) {
            return cachedGraph;
        }
        SkillTreeGraph built = SkillTreeGraph.build(categories.get(), runes.get(), overrides);
        buildCount++;
        if (rulesIdentity != null) {
            cachedRulesIdentity = rulesIdentity;
            cachedRuneCount = runeCount;
            cachedRulesVersion = rulesVersion;
            cachedGraph = built;
        }
        return built;
    }

    /** Drops the memoized layout (logout / session reset) so cross-server rules never linger. */
    public static synchronized void clear() {
        cachedRulesIdentity = null;
        cachedRuneCount = -1;
        cachedRulesVersion = Long.MIN_VALUE;
        cachedGraph = null;
    }

    /** Total layouts relaxed since JVM start (diagnostic / GameTest assertion hook). */
    public static synchronized long buildCount() {
        return buildCount;
    }
}
