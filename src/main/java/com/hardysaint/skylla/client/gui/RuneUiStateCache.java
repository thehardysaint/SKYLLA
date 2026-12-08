package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-revision cache of client rune presentation state so rendering passes never recompute
 * translations, eligibility predicates, status colors, or resource lookups on every frame.
 */
public final class RuneUiStateCache {
    public record RuneVisual(
            boolean discovered,
            boolean owned,
            boolean active,
            boolean disabled,
            boolean purchasable,
            long storePrice,
            int statusColor,
            Component name,
            String searchName,
            ResourceLocation displayIcon) {
    }

    /** Pre-formatted per-revision strings for canvas sub-labels, list rows, and store cards. */
    public record RowText(
            String status,
            Component subline,
            String priceTag,
            String categoryPlain,
            String rarityPlain,
            int rarityColor) {
    }

    private static final Map<ResourceLocation, ResourceLocation> ICON_CHECK_CACHE =
            new LinkedHashMap<>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<ResourceLocation, ResourceLocation> eldest) {
                    return size() > 512;
                }
            };
    private static Map<ResourceLocation, String> categoryNames = Map.of();
    private static volatile long resourceEpoch;

    // Cross-screen single-entry memo: reopening the menu against unchanged snapshots is O(1) instead of
    // rebuilding ~500 translated strings and re-checking every rune icon on the render thread.
    @Nullable
    private static ClientRuneSnapshot sharedProfile;
    @Nullable
    private static ClientEconomySnapshot sharedEconomy;
    private static long sharedResourceEpoch = -1L;
    private static Map<ResourceLocation, RuneVisual> sharedVisuals = Map.of();
    private static Map<ResourceLocation, RowText> sharedRowTexts = Map.of();

    /** Cleared by {@link RuneIconAtlas} on resource-pack reload so new addon textures/icons appear. */
    public static void invalidateResourceCaches() {
        synchronized (ICON_CHECK_CACHE) {
            ICON_CHECK_CACHE.clear();
        }
        Map<ResourceLocation, String> cats = new HashMap<>();
        RuneCategories.all().forEach(c -> cats.put(c.id(), Component.translatable(c.translationKey()).getString()));
        categoryNames = Map.copyOf(cats);
        clearSharedMemo();
        resourceEpoch++;
    }

    private static synchronized void clearSharedMemo() {
        sharedProfile = null;
        sharedEconomy = null;
        sharedResourceEpoch = -1L;
        sharedVisuals = Map.of();
        sharedRowTexts = Map.of();
    }

    /** Logout hook: never retain a previous server's profile/economy presentation tables. */
    public static synchronized void clearSessionCache() {
        clearSharedMemo();
        synchronized (ICON_CHECK_CACHE) {
            ICON_CHECK_CACHE.clear();
        }
    }

    public static String categoryPlainName(@Nullable final ResourceLocation categoryId) {
        if (categoryId == null) {
            return "";
        }
        Map<ResourceLocation, String> cats = categoryNames;
        if (cats.isEmpty()) {
            invalidateResourceCaches();
            cats = categoryNames;
        }
        String cached = cats.get(categoryId);
        if (cached != null) {
            return cached;
        }
        return RuneCategories.get(categoryId)
                .map(c -> Component.translatable(c.translationKey()).getString())
                .orElse(categoryId.getPath());
    }

    private long profileRevision = Long.MIN_VALUE;
    private long builtResourceEpoch = -1L;
    @Nullable
    private ClientEconomySnapshot economyRef;
    private boolean requireActivation;
    private Map<ResourceLocation, RuneVisual> visuals = Map.of();
    private Map<ResourceLocation, RowText> rowTexts = Map.of();

    public Map<ResourceLocation, RuneVisual> update(
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy) {
        // Ensure lazy first atlas load runs before sampling resourceEpoch so it cannot invalidate mid-build.
        RuneIconAtlas.loadedSlotCount();
        boolean req = economy.requireActivation();
        long epoch = resourceEpoch;
        if (profile.revision() == profileRevision && economy == economyRef && req == requireActivation
                && epoch == builtResourceEpoch) {
            return visuals;
        }
        if (categoryNames.isEmpty()) {
            invalidateResourceCaches();
            epoch = resourceEpoch;
        }
        Map<ResourceLocation, RuneVisual> memoV;
        Map<ResourceLocation, RowText> memoR;
        synchronized (RuneUiStateCache.class) {
            memoV = sharedProfile == profile && sharedEconomy == economy && sharedResourceEpoch == epoch
                    ? sharedVisuals : null;
            memoR = memoV != null ? sharedRowTexts : null;
        }
        profileRevision = profile.revision();
        builtResourceEpoch = epoch;
        economyRef = economy;
        requireActivation = req;
        if (memoV != null && memoR != null && !memoV.isEmpty()) {
            visuals = memoV;
            rowTexts = memoR;
            return visuals;
        }
        Map<ResourceLocation, RuneVisual> nextVisuals = new HashMap<>(384);
        Map<ResourceLocation, RowText> nextRowTexts = new HashMap<>(384);
        boolean storeEnabled = economy.storeEnabled();
        Component freeText = Component.translatable("gui.skylla.store.free");
        String freePlain = freeText.getString();
        for (RuneDefinition def : RuneRegistry.all()) {
            boolean discovered = profile.isDiscovered(def.id());
            boolean owned = profile.isOwned(def.id());
            boolean active = profile.isEffectivelyActive(def.id(), req);
            boolean disabled = !economy.isRuneEnabled(def.id());
            boolean purchasable = economy.isPurchasable(def.id());
            long price = economy.storePrice(def.id());
            int rarityRgb = def.rarity().accentColor();
            int statusColor = disabled ? RuneTheme.STATUS_LOCKED
                    : active ? RuneTheme.STATUS_ACTIVE
                    : owned ? RuneTheme.opaque(def.accentColor())
                    : discovered ? RuneTheme.STATUS_DISCOVERED
                    : RuneTheme.STATUS_LOCKED;
            Component name = discovered
                    ? Component.translatable(def.translationKey())
                    : Component.translatable("gui.skylla.unknown_name");
            String searchName = discovered ? name.getString() : "???";
            ResourceLocation displayIcon = checkedIcon(def.icon());
            nextVisuals.put(def.id(), new RuneVisual(
                    discovered, owned, active, disabled, purchasable, price, statusColor, name, searchName,
                    displayIcon));

            String status = Component.translatable(disabled ? "gui.skylla.status.disabled"
                    : active ? "state.skylla.active"
                    : owned ? "state.skylla.inactive"
                    : discovered ? "state.skylla.discovered_only" : "gui.skylla.status.undiscovered").getString();
            String catPlain = categoryPlainName(def.category().id());
            String rarityPlain = Component.translatable(def.rarity().translationKey()).getString();
            String priceCompact = CoinFormat.compact(price) + "c";
            boolean showBuyPrice = !owned && purchasable;
            Component subline = Component.literal(showBuyPrice
                    ? priceCompact + " · " + catPlain
                    : discovered ? rarityPlain : catPlain);
            String priceTag = !showBuyPrice || !storeEnabled
                    ? null
                    : price == 0L ? freePlain : priceCompact;
            nextRowTexts.put(def.id(), new RowText(status, subline, priceTag, catPlain, rarityPlain, rarityRgb));
        }
        visuals = Map.copyOf(nextVisuals);
        rowTexts = Map.copyOf(nextRowTexts);
        synchronized (RuneUiStateCache.class) {
            sharedProfile = profile;
            sharedEconomy = economy;
            sharedResourceEpoch = resourceEpoch;
            sharedVisuals = visuals;
            sharedRowTexts = rowTexts;
        }
        return visuals;
    }

    @Nullable
    public RuneVisual get(final ResourceLocation id) {
        return visuals.get(id);
    }

    @Nullable
    public RowText rowText(final ResourceLocation id) {
        return rowTexts.get(id);
    }

    /**
     * Resource-checked icon path (memoized) so missing addon textures never draw magenta/black.
     * Icons present in the validated single atlas need no per-file pack scan: they render from
     * {@code runes_atlas.png} directly, avoiding 250+ ResourceManager lookups on first menu open.
     */
    public static ResourceLocation checkedIcon(@Nullable final ResourceLocation icon) {
        if (icon == null) {
            return RuneTheme.UNKNOWN_RUNE_ICON;
        }
        synchronized (ICON_CHECK_CACHE) {
            ResourceLocation cached = ICON_CHECK_CACHE.get(icon);
            if (cached != null) {
                return cached;
            }
        }
        ResourceLocation resolved;
        if (RuneIconAtlas.contains(icon)) {
            resolved = icon;
        } else {
            Minecraft mc = Minecraft.getInstance();
            resolved = mc != null && mc.getResourceManager() != null
                    && mc.getResourceManager().getResource(icon).isPresent()
                    ? icon : RuneTheme.UNKNOWN_RUNE_ICON;
        }
        synchronized (ICON_CHECK_CACHE) {
            ICON_CHECK_CACHE.put(icon, resolved);
        }
        return resolved;
    }
}
