package com.hardysaint.skylla.rune;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * A rune collection category. Only categories with implemented runes are registered in the base mod.
 */
public record RuneCategory(ResourceLocation id, int accentColor, int sortOrder) {
    public RuneCategory {
        Objects.requireNonNull(id, "id");
        accentColor &= 0xFFFFFF;
    }

    public String translationKey() {
        return "rune_category." + id.getNamespace() + "." + id.getPath();
    }

    public String descriptionKey() {
        return translationKey() + ".desc";
    }
}
