package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.AegisAbility;
import com.hardysaint.skylla.rune.ability.BloodrushAbility;
import com.hardysaint.skylla.rune.ability.ExecutionAbility;
import com.hardysaint.skylla.rune.ability.LifestealAbility;
import com.hardysaint.skylla.rune.ability.ShuraAbility;
import com.hardysaint.skylla.rune.ability.StoneguardAbility;
import net.minecraft.resources.ResourceLocation;

/**
 * Registers the built-in runes shipped with SKYLLA (v0.1.0: 6 runes across 4 categories).
 *
 * <p>Aegis is registered before Stoneguard so heavy-hit absorption resolves before passive flat
 * mitigation; display order is governed independently by category + rarity in {@link RuneRegistry}.</p>
 */
public final class SkyllaRunes {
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

        RuneRegistry.register(RuneDefinition.builder(EXECUTION_ID, RuneCategories.FURY, RuneRarity.RARE)
                .accentColor(0xF0783C)
                .store(true, 800L)
                .ability(new ExecutionAbility())
                .build());

        RuneRegistry.register(RuneDefinition.builder(BLOODRUSH_ID, RuneCategories.FURY, RuneRarity.EPIC)
                .accentColor(0xFF5A36)
                .store(true, 1200L)
                .ability(new BloodrushAbility())
                .build());

        RuneRegistry.register(RuneDefinition.builder(AEGIS_ID, RuneCategories.BULWARK, RuneRarity.LEGENDARY)
                .accentColor(0xF0D78C)
                .store(true, 2200L)
                .ability(new AegisAbility())
                .build());

        RuneRegistry.register(RuneDefinition.builder(STONEGUARD_ID, RuneCategories.BULWARK, RuneRarity.UNCOMMON)
                .accentColor(0x7FB3C8)
                .store(true, 600L)
                .ability(new StoneguardAbility())
                .build());
    }
}
