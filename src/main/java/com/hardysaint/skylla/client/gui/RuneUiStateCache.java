package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-revision cache of client rune presentation state so rendering passes never recompute
 * translations, eligibility predicates, or status colors for every node/card on every frame.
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

    private long profileRevision = Long.MIN_VALUE;
    private ClientEconomySnapshot economyRef;
    private boolean requireActivation;
    private final Map<ResourceLocation, RuneVisual> visuals = new HashMap<>();

    public Map<ResourceLocation, RuneVisual> update(
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy) {
        boolean req = economy.requireActivation();
        if (profile.revision() == profileRevision && economy == economyRef && req == requireActivation) {
            return visuals;
        }
        profileRevision = profile.revision();
        economyRef = economy;
        requireActivation = req;
        visuals.clear();
        for (RuneDefinition def : RuneRegistry.all()) {
            boolean discovered = profile.isDiscovered(def.id());
            boolean owned = profile.isOwned(def.id());
            boolean active = profile.isEffectivelyActive(def.id(), req);
            boolean disabled = !economy.isRuneEnabled(def.id());
            boolean purchasable = economy.isPurchasable(def.id());
            long price = economy.storePrice(def.id());
            int statusColor = disabled ? RuneTheme.STATUS_LOCKED
                    : active ? RuneTheme.STATUS_ACTIVE
                    : owned ? RuneTheme.opaque(def.accentColor())
                    : discovered ? RuneTheme.STATUS_DISCOVERED
                    : RuneTheme.STATUS_LOCKED;
            Component name = discovered
                    ? Component.translatable(def.translationKey())
                    : Component.translatable("gui.skylla.unknown_name");
            String searchName = discovered
                    ? Component.translatable(def.translationKey()).getString() : "???";
            ResourceLocation displayIcon = checkedIcon(def.icon());
            visuals.put(def.id(), new RuneVisual(
                    discovered, owned, active, disabled, purchasable, price, statusColor, name, searchName,
                    displayIcon));
        }
        return visuals;
    }

    public RuneVisual get(final ResourceLocation id) {
        return visuals.get(id);
    }

    /** Resource-checked icon path so missing addon textures never draw the magenta/black checkerboard. */
    public static ResourceLocation checkedIcon(final ResourceLocation icon) {
        return net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(icon).isPresent()
                ? icon : RuneTheme.UNKNOWN_RUNE_ICON;
    }
}
