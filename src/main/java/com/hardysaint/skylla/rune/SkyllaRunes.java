package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.LeveledRuneAbility;
import net.minecraft.resources.ResourceLocation;

/**
 * Registers all 120 built-in runes shipped with SKYLLA v0.2.1: 24 rune families across 8 categories,
 * each with levels I–V (Uncommon, Rare, Epic, Legendary, Mythical).
 *
 * <p>Level I keeps the clean base ID ({@code skylla:lifesteal}); levels II–V append {@code _2}..{@code _5}.
 * Levels I–IV are purchasable in the Rune Store by default; level V Mythical keystones are earned through
 * Rune Chests, world tomes, boss kills, and advancements (datapacks may override store availability).</p>
 */
public final class SkyllaRunes {
    // Original v0.2.0 base IDs (= level I of their family).
    public static final ResourceLocation LIFESTEAL_ID = Skylla.id("lifesteal");
    public static final ResourceLocation SHURA_ID = Skylla.id("shura");
    public static final ResourceLocation EXECUTION_ID = Skylla.id("execution");
    public static final ResourceLocation BLOODRUSH_ID = Skylla.id("bloodrush");
    public static final ResourceLocation STONEGUARD_ID = Skylla.id("stoneguard");
    public static final ResourceLocation AEGIS_ID = Skylla.id("aegis");

    private static boolean bootstrapped;

    private SkyllaRunes() {
    }

    public static synchronized void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;

        for (RuneFamily family : RuneCatalog.families()) {
            for (int level = 1; level <= RuneLevelSpec.MAX_LEVEL; level++) {
                ResourceLocation runeId = RuneCatalog.runeId(family.id(), level);
                RuneRegistry.register(RuneDefinition
                        .builder(runeId, family.category(), RuneLevelSpec.runeRarityForLevel(level))
                        .lineage(family.id(), level)
                        .accentColor(family.accentColor())
                        .store(family.storePurchasableByDefault(level), family.defaultStorePrice(level))
                        .ability(new LeveledRuneAbility(runeId, family))
                        .build());
            }
        }
    }

    /** Resolves the registered rune ID for {@code familyPath} at {@code level} (1..5). */
    public static ResourceLocation id(final String familyPath, final int level) {
        return RuneCatalog.runeId(Skylla.id(familyPath), level);
    }
}
