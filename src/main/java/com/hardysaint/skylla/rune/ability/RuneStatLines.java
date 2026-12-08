package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneMechanic;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Literal-keyed stat-line templates for all 36 rune mechanics. Literal translation keys allow
 * {@code tools/check_static.py} to verify both key presence and exact placeholder counts.
 */
public final class RuneStatLines {
    private RuneStatLines() {
    }

    public static List<Component> forSpec(final RuneMechanic mechanic, final RuneLevelSpec s) {
        String power = RuneMath.formatDecimal(s.power());
        String sec = RuneMath.formatDecimal(s.secondary());
        String dur = RuneMath.formatDecimal(s.durationSeconds());
        String cd = RuneMath.formatDecimal(s.cooldownSeconds());
        String amp = RuneEffects.romanEffectLevel(s.amplifier());
        String amp2 = RuneEffects.romanEffectLevel(s.amplifier2());
        return switch (mechanic) {
            case LIFESTEAL -> List.of(Component.translatable("gui.skylla.stat.lifesteal", power));
            case RENEWAL -> List.of(Component.translatable("gui.skylla.stat.renewal", power, cd, sec));
            case REAPER -> List.of(Component.translatable("gui.skylla.stat.reaper", power, dur, sec));
            case SHURA -> List.of(Component.translatable("gui.skylla.stat.shura", sec, power));
            case SOULBOLT -> List.of(Component.translatable("gui.skylla.stat.soulbolt", power, cd));
            case UNDYING -> List.of(
                    Component.translatable("gui.skylla.stat.undying", power, amp, dur, cd));
            case EXECUTION -> List.of(Component.translatable("gui.skylla.stat.execution", power, sec));
            case BLOODRUSH -> List.of(Component.translatable("gui.skylla.stat.bloodrush", amp, amp2, dur));
            case BERSERKER -> List.of(Component.translatable("gui.skylla.stat.berserker", power, sec));
            case STONEGUARD -> List.of(Component.translatable("gui.skylla.stat.stoneguard", power));
            case AEGIS -> List.of(Component.translatable("gui.skylla.stat.aegis", sec, power, cd));
            case THORNS -> List.of(Component.translatable("gui.skylla.stat.thorns", power, sec));
            case TEMPEST -> List.of(Component.translatable("gui.skylla.stat.tempest",
                    power, String.valueOf(s.count()), String.valueOf(s.radius()), cd));
            case FROSTBITE -> s.amplifier2() >= 0
                    ? List.of(Component.translatable("gui.skylla.stat.frostbite_weakness", power, amp, dur, amp2))
                    : List.of(Component.translatable("gui.skylla.stat.frostbite", power, amp, dur));
            case SUNDER -> List.of(Component.translatable("gui.skylla.stat.sunder",
                    power, String.valueOf(s.radius()), cd));
            case VENOM -> List.of(Component.translatable("gui.skylla.stat.venom", amp, dur, power));
            case WITHER -> List.of(Component.translatable("gui.skylla.stat.wither", amp, dur, cd));
            case BLIGHT -> s.count() > 0
                    ? List.of(Component.translatable("gui.skylla.stat.blight_glow", amp, dur))
                    : List.of(Component.translatable("gui.skylla.stat.blight", amp, dur));
            case DEADEYE -> s.durationTicks() > 0
                    ? List.of(Component.translatable("gui.skylla.stat.deadeye_mark", power, dur))
                    : List.of(Component.translatable("gui.skylla.stat.deadeye", power));
            case FRENZY -> s.amplifier2() >= 0
                    ? List.of(Component.translatable("gui.skylla.stat.frenzy_speed", amp, amp2, dur, cd))
                    : List.of(Component.translatable("gui.skylla.stat.frenzy", amp, dur, cd));
            case TAILWIND -> List.of(Component.translatable("gui.skylla.stat.tailwind", amp, amp2, dur, cd));
            case OPENER -> s.durationTicks() > 0
                    ? List.of(Component.translatable("gui.skylla.stat.opener_mark", power, sec, dur))
                    : List.of(Component.translatable("gui.skylla.stat.opener", power, sec));
            case SPELLBLADE -> List.of(Component.translatable("gui.skylla.stat.spellblade", sec, power));
            case COLOSSUS -> s.secondary() > 0.0D
                    ? List.of(Component.translatable("gui.skylla.stat.colossus_kb",
                            power, RuneMath.formatDecimal(s.secondary() * 100.0D)))
                    : List.of(Component.translatable("gui.skylla.stat.colossus", power));
            case CINDERWAKE -> List.of(Component.translatable("gui.skylla.stat.cinderwake", power, sec, dur));
            case WILDFIRE -> List.of(Component.translatable("gui.skylla.stat.wildfire",
                    power, dur, String.valueOf(s.count()), String.valueOf(s.radius()), cd));
            case PHOENIX -> List.of(Component.translatable("gui.skylla.stat.phoenix", sec, power, amp, dur, cd));
            case TIMEWARP -> s.amplifier2() >= 0
                    ? List.of(Component.translatable("gui.skylla.stat.timewarp_weak",
                            amp, amp2, dur, RuneEffects.romanEffectLevel(Math.max(0, s.count())), cd))
                    : List.of(Component.translatable("gui.skylla.stat.timewarp",
                            amp, dur, RuneEffects.romanEffectLevel(Math.max(0, s.count())), cd));
            case REWIND -> List.of(Component.translatable("gui.skylla.stat.rewind", sec, power, cd));
            case TEMPO -> s.durationTicks() > 0 && s.amplifier() >= 0
                    ? List.of(Component.translatable("gui.skylla.stat.tempo_haste",
                            power, String.valueOf(s.count()), cd, amp, dur))
                    : List.of(Component.translatable("gui.skylla.stat.tempo",
                            power, String.valueOf(s.count()), cd));
            case SINGULARITY -> List.of(Component.translatable("gui.skylla.stat.singularity",
                    String.valueOf(s.count()), String.valueOf(s.radius()), sec, power, cd));
            case NULLVEIL -> s.count() > 0
                    ? List.of(Component.translatable("gui.skylla.stat.nullveil_darkness", power, dur, cd))
                    : List.of(Component.translatable("gui.skylla.stat.nullveil", power, dur, cd));
            case ECLIPSE -> List.of(Component.translatable("gui.skylla.stat.eclipse",
                    power, dur, String.valueOf(s.count()), String.valueOf(s.radius()), cd));
            case LEVIATHAN -> List.of(Component.translatable("gui.skylla.stat.leviathan", power, sec, cd));
            case UNDERTOW -> List.of(Component.translatable("gui.skylla.stat.undertow", sec, power, dur, cd));
            case SPRINGTIDE -> List.of(Component.translatable("gui.skylla.stat.springtide",
                    String.valueOf(Math.max(1, s.count())), power, amp, dur, cd));
        };
    }
}
