package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.rune.ability.RuneAbility;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Immutable, data-driven metadata describing a rune. Display text is always referenced by translation
 * key (never pre-localized Components) so the same definition works on dedicated servers and clients
 * in any language.
 */
public final class RuneDefinition {
    private final ResourceLocation id;
    private final RuneCategory category;
    private final RuneRarity rarity;
    private final int accentColor;
    private final ResourceLocation icon;
    private final boolean storePurchasableByDefault;
    private final long defaultStorePrice;
    private final String defaultDiscoveryHintKey;
    private final RuneAbility ability;
    private final ResourceLocation familyId;
    private final int level;

    private RuneDefinition(final Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "id");
        this.category = Objects.requireNonNull(builder.category, "category");
        this.rarity = Objects.requireNonNull(builder.rarity, "rarity");
        this.familyId = builder.familyId != null ? builder.familyId : RuneCatalog.familyKeyOf(this.id);
        this.level = builder.level > 0 ? builder.level : Math.max(1, RuneCatalog.levelOf(this.id));
        this.accentColor = builder.accentColor & 0xFFFFFF;
        this.icon = builder.icon != null
                ? builder.icon
                : PlatformCompat.id(id.getNamespace(), "textures/gui/runes/" + id.getPath() + ".png");
        this.storePurchasableByDefault = builder.storePurchasableByDefault;
        if (builder.defaultStorePrice < 0L) {
            throw new IllegalArgumentException("defaultStorePrice must be >= 0 for " + id);
        }
        this.defaultStorePrice = builder.defaultStorePrice;
        this.defaultDiscoveryHintKey = builder.discoveryHintKey != null
                ? builder.discoveryHintKey
                : translationKey() + ".hint";
        this.ability = builder.ability;
        if (this.ability != null && !this.id.equals(this.ability.runeId())) {
            throw new IllegalArgumentException("Ability rune id " + this.ability.runeId() + " does not match " + this.id);
        }
    }

    public static Builder builder(final ResourceLocation id, final RuneCategory category, final RuneRarity rarity) {
        return new Builder(id, category, rarity);
    }

    public ResourceLocation id() {
        return id;
    }

    public RuneCategory category() {
        return category;
    }

    public RuneRarity rarity() {
        return rarity;
    }

    public int accentColor() {
        return accentColor;
    }

    public ResourceLocation icon() {
        return icon;
    }

    public boolean storePurchasableByDefault() {
        return storePurchasableByDefault;
    }

    public long defaultStorePrice() {
        return defaultStorePrice;
    }

    public String defaultDiscoveryHintKey() {
        return defaultDiscoveryHintKey;
    }

    public RuneAbility ability() {
        return ability;
    }

    /** Lineage / activation-group ID shared by levels I–V of the same rune family. */
    public ResourceLocation familyId() {
        return familyId;
    }

    /** Rune level in 1..5 (1 for standalone external runes). */
    public int level() {
        return level;
    }

    public String romanLevel() {
        return RuneCatalog.roman(level);
    }

    public String translationKey() {
        return "rune." + id.getNamespace() + "." + id.getPath();
    }

    public String descriptionKey() {
        return translationKey() + ".desc";
    }

    public String loreKey() {
        return translationKey() + ".lore";
    }

    public static final class Builder {
        private final ResourceLocation id;
        private final RuneCategory category;
        private final RuneRarity rarity;
        private int accentColor;
        private ResourceLocation icon;
        private boolean storePurchasableByDefault = true;
        private long defaultStorePrice = 500L;
        private String discoveryHintKey;
        private RuneAbility ability;
        private ResourceLocation familyId;
        private int level;

        private Builder(final ResourceLocation id, final RuneCategory category, final RuneRarity rarity) {
            this.id = id;
            this.category = category;
            this.rarity = rarity;
            this.accentColor = rarity.accentColor();
        }

        public Builder accentColor(final int rgb) {
            this.accentColor = rgb;
            return this;
        }

        public Builder icon(final ResourceLocation texture) {
            this.icon = texture;
            return this;
        }

        public Builder store(final boolean purchasable, final long price) {
            this.storePurchasableByDefault = purchasable;
            this.defaultStorePrice = price;
            return this;
        }

        public Builder discoveryHintKey(final String key) {
            this.discoveryHintKey = key;
            return this;
        }

        public Builder ability(final RuneAbility runeAbility) {
            this.ability = runeAbility;
            return this;
        }

        public Builder lineage(final ResourceLocation runeFamilyId, final int runeLevel) {
            this.familyId = runeFamilyId;
            this.level = runeLevel;
            return this;
        }

        public RuneDefinition build() {
            return new RuneDefinition(this);
        }
    }
}
