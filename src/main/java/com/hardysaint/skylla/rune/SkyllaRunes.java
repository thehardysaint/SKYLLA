package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.LifestealAbility;
import com.hardysaint.skylla.rune.ability.ShuraAbility;
import net.minecraft.resources.ResourceLocation;

/**
 * Registers the built-in runes shipped in the initial SKYLLA release: Lifesteal and Shura.
 */
public final class SkyllaRunes {
    public static final ResourceLocation LIFESTEAL_ID = Skylla.id("lifesteal");
    public static final ResourceLocation SHURA_ID = Skylla.id("shura");

    private static boolean bootstrapped;

    private SkyllaRunes() {
    }

    public static synchronized void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;

        RuneRegistry.register(RuneDefinition.builder(LIFESTEAL_ID, RuneCategories.VITALITY, RuneRarity.MYTHICAL)
                .accentColor(0xE05360)
                .store(true, 500L)
                .ability(new LifestealAbility())
                .build());

        RuneRegistry.register(RuneDefinition.builder(SHURA_ID, RuneCategories.SOUL, RuneRarity.MYTHICAL)
                .accentColor(0xB36BFF)
                .store(true, 1500L)
                .ability(new ShuraAbility())
                .build());
    }
}
