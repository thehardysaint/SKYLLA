package com.hardysaint.skylla.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Per-player SKYLLA progression state.
 *
 * <p>Maintained invariants (enforced on every mutation and NBT load):</p>
 * <ul>
 *   <li>{@code activeRunes ⊆ ownedRunes ⊆ discoveredRunes}</li>
 *   <li>{@code runicCoins >= 0}, saturating at {@link Long#MAX_VALUE} (no negative or wrapped balances)</li>
 *   <li>Starting balance is granted at most once per profile</li>
 * </ul>
 *
 * <p>Unknown rune IDs found in saved NBT are preserved (after enforcing subset invariants) so temporarily
 * disabling an addon or datapack never destroys a player's collection. Gameplay always verifies that a
 * rune is currently registered and enabled before applying effects.</p>
 *
 * <p>This class deliberately has no dependency on config or networking, making it straightforward to
 * unit test and serialize.</p>
 */
public final class PlayerRuneProfile {
    /**
     * v3: adds Resonance ledger + 3 loadout presets alongside v2 leveled runes (now I–VII).
     * v1 saves migrate legacy IDs to matching-power tiers; v2 saves load losslessly with zeroed Resonance.
     */
    public static final int SCHEMA_VERSION = 3;

    private static final String KEY_SCHEMA_VERSION = "SchemaVersion";
    private static final String KEY_COINS = "RunicCoins";
    private static final String KEY_TOTAL_EARNED = "TotalCoinsEarned";
    private static final String KEY_TOTAL_SPENT = "TotalCoinsSpent";
    private static final String KEY_STARTING_GRANTED = "StartingBalanceGranted";
    private static final String KEY_DISCOVERED = "DiscoveredRunes";
    private static final String KEY_OWNED = "OwnedRunes";
    private static final String KEY_ACTIVE = "ActiveRunes";
    private static final String KEY_PROGRESS = "DiscoveryProgress";
    private static final String KEY_RESONANCE = "Resonance";
    private static final String KEY_RESONANCE_EARNED = "TotalResonanceEarned";
    private static final String KEY_RESONANCE_SPENT = "TotalResonanceSpent";
    private static final String KEY_PRESETS = "LoadoutPresets";
    private static final String KEY_REVISION = "Revision";

    private long runicCoins;
    private long totalCoinsEarned;
    private long totalCoinsSpent;
    private boolean startingBalanceGranted;
    private final Set<ResourceLocation> discoveredRunes = new LinkedHashSet<>();
    private final Set<ResourceLocation> ownedRunes = new LinkedHashSet<>();
    private final Set<ResourceLocation> activeRunes = new LinkedHashSet<>();
    private final Map<ResourceLocation, Long> discoveryProgress = new LinkedHashMap<>();
    private long resonance;
    private long totalResonanceEarned;
    private long totalResonanceSpent;
    private final Map<Integer, com.hardysaint.skylla.rune.LoadoutPreset> loadoutPresets = new TreeMap<>();

    /** Bumped whenever any persisted field changes; used to avoid redundant client syncs. */
    private long revision;

    public long runicCoins() {
        return runicCoins;
    }

    public long totalCoinsEarned() {
        return totalCoinsEarned;
    }

    public long totalCoinsSpent() {
        return totalCoinsSpent;
    }

    public boolean startingBalanceGranted() {
        return startingBalanceGranted;
    }

    public long revision() {
        return revision;
    }

    public Set<ResourceLocation> discoveredRunes() {
        return Collections.unmodifiableSet(discoveredRunes);
    }

    public Set<ResourceLocation> ownedRunes() {
        return Collections.unmodifiableSet(ownedRunes);
    }

    public Set<ResourceLocation> activeRunes() {
        return Collections.unmodifiableSet(activeRunes);
    }

    public Map<ResourceLocation, Long> discoveryProgress() {
        return Collections.unmodifiableMap(discoveryProgress);
    }

    public boolean isDiscovered(final ResourceLocation runeId) {
        return runeId != null && discoveredRunes.contains(runeId);
    }

    public boolean isOwned(final ResourceLocation runeId) {
        return runeId != null && ownedRunes.contains(runeId);
    }

    /**
     * Highest owned level (1..5) in the same rune family, or 0 when none is owned. Unknown external
     * runes without catalog levels return {@link Integer#MAX_VALUE} only when that exact ID is owned.
     */
    public int highestOwnedLevelInFamily(final ResourceLocation runeId) {
        if (runeId == null || ownedRunes.isEmpty()) {
            return 0;
        }
        if (ownedRunes.contains(runeId) && com.hardysaint.skylla.rune.RuneCatalog.levelOf(runeId) <= 0) {
            return Integer.MAX_VALUE;
        }
        ResourceLocation familyKey = com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(runeId);
        int best = 0;
        for (ResourceLocation owned : ownedRunes) {
            if (familyKey.equals(com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(owned))) {
                int lvl = com.hardysaint.skylla.rune.RuneCatalog.levelOf(owned);
                best = Math.max(best, lvl > 0 ? lvl : Integer.MAX_VALUE);
            }
        }
        return best;
    }

    /**
     * True when this exact rune or any higher level of its family is already owned. Tomes, Rune Chests,
     * and the Rune Store treat lower-tier drops as duplicates so progression never moves backwards.
     */
    public boolean ownsEqualOrHigherTier(final ResourceLocation runeId) {
        if (isOwned(runeId)) {
            return true;
        }
        int targetLevel = com.hardysaint.skylla.rune.RuneCatalog.levelOf(runeId);
        return targetLevel > 0 && highestOwnedLevelInFamily(runeId) >= targetLevel;
    }

    public boolean isExplicitlyActive(final ResourceLocation runeId) {
        return runeId != null && activeRunes.contains(runeId);
    }

    public boolean isEffectivelyActive(final ResourceLocation runeId, final boolean requireActivation) {
        if (!isOwned(runeId)) {
            return false;
        }
        return !requireActivation || activeRunes.contains(runeId);
    }

    /** Grants the initial Runic Coin balance once. Returns true if profile changed. */
    public boolean grantStartingBalanceIfNeeded(final long startingCoins) {
        if (startingBalanceGranted) {
            return false;
        }
        startingBalanceGranted = true;
        if (startingCoins > 0L) {
            long added = addCoins(startingCoins);
            if (added > 0L) {
                return true;
            }
        }
        touch();
        return true;
    }

    /** Discovers a rune without necessarily granting ownership. */
    public boolean discover(final ResourceLocation runeId) {
        Objects.requireNonNull(runeId, "runeId");
        if (!discoveredRunes.add(runeId)) {
            return false;
        }
        touch();
        return true;
    }

    /** Discovers (if needed) and grants ownership of a rune. Returns true if ownership was newly granted. */
    public boolean unlock(final ResourceLocation runeId) {
        Objects.requireNonNull(runeId, "runeId");
        boolean discoveredNow = discoveredRunes.add(runeId);
        boolean ownedNow = ownedRunes.add(runeId);
        if (discoveredNow || ownedNow) {
            touch();
        }
        return ownedNow;
    }

    /** Revokes ownership and activation while retaining discovery history. */
    public boolean revoke(final ResourceLocation runeId) {
        if (runeId == null) {
            return false;
        }
        boolean changed = ownedRunes.remove(runeId);
        changed |= activeRunes.remove(runeId);
        if (changed) {
            touch();
        }
        return changed;
    }

    /**
     * Attempts to set explicit activation state for an owned rune.
     *
     * @param maxActiveRunes maximum simultaneous active runes, or negative for unlimited
     */
    public ActivationResult setActive(final ResourceLocation runeId, final boolean active, final int maxActiveRunes) {
        if (!isOwned(runeId)) {
            return ActivationResult.NOT_OWNED;
        }
        if (active) {
            if (activeRunes.contains(runeId)) {
                return ActivationResult.ALREADY_IN_STATE;
            }
            // One active rune per family: activating Lifesteal IV replaces Lifesteal II without
            // consuming an extra slot or failing a full-slot check mid-swap.
            ResourceLocation familyKey = com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(runeId);
            boolean swapped = activeRunes.removeIf(existing ->
                    !existing.equals(runeId)
                            && com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(existing).equals(familyKey));
            if (maxActiveRunes >= 0 && activeRunes.size() >= maxActiveRunes) {
                if (swapped) {
                    touch();
                }
                return ActivationResult.MAX_ACTIVE_REACHED;
            }
            activeRunes.add(runeId);
            touch();
            return ActivationResult.ACTIVATED;
        }
        if (!activeRunes.remove(runeId)) {
            return ActivationResult.ALREADY_IN_STATE;
        }
        touch();
        return ActivationResult.DEACTIVATED;
    }

    /** Re-enforces subset invariants, one-active-per-family, and active-slot cap. */
    public boolean normalize(final int maxActiveRunes) {
        boolean changed = discoveredRunes.addAll(ownedRunes);
        changed |= activeRunes.retainAll(ownedRunes);

        // Deduplicate families (highest level wins) and order highest-level first before slot trimming.
        java.util.List<ResourceLocation> ordered = new java.util.ArrayList<>(activeRunes);
        ordered.sort(java.util.Comparator
                .comparingInt((ResourceLocation id) -> com.hardysaint.skylla.rune.RuneCatalog.levelOf(id))
                .reversed()
                .thenComparing(ResourceLocation::toString));
        Set<ResourceLocation> kept = new LinkedHashSet<>();
        Set<ResourceLocation> seenFamilies = new java.util.HashSet<>();
        for (ResourceLocation id : ordered) {
            ResourceLocation family = com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(id);
            if (!seenFamilies.add(family)) {
                changed = true;
                continue;
            }
            if (maxActiveRunes >= 0 && kept.size() >= maxActiveRunes) {
                changed = true;
                continue;
            }
            kept.add(id);
        }
        if (!kept.equals(activeRunes)) {
            activeRunes.clear();
            activeRunes.addAll(kept);
            changed = true;
        }
        if (changed) {
            touch();
        }
        return changed;
    }

    /**
     * Adds non-negative coins with saturation at {@link Long#MAX_VALUE}.
     *
     * @return actual amount credited (0 if amount <= 0 or already at max)
     */
    public long addCoins(final long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long newBalance = saturatingAdd(runicCoins, amount);
        long credited = newBalance - runicCoins;
        if (credited <= 0L) {
            return 0L;
        }
        runicCoins = newBalance;
        totalCoinsEarned = saturatingAdd(totalCoinsEarned, credited);
        touch();
        return credited;
    }

    /**
     * Spends non-negative coins if affordable. Zero-cost spends succeed without mutating state.
     */
    public boolean trySpendCoins(final long amount) {
        if (amount < 0L || runicCoins < amount) {
            return false;
        }
        if (amount == 0L) {
            return true;
        }
        runicCoins -= amount;
        totalCoinsSpent = saturatingAdd(totalCoinsSpent, amount);
        touch();
        return true;
    }

    /** Admin-only direct balance set, clamped to [0, Long.MAX_VALUE]. */
    public boolean setCoins(final long balance) {
        long clamped = Math.max(0L, balance);
        if (runicCoins == clamped) {
            return false;
        }
        runicCoins = clamped;
        touch();
        return true;
    }

    // ------------------------------------------------------------------ v0.3.0 · Resonance & presets

    public long resonance() {
        return resonance;
    }

    public long totalResonanceEarned() {
        return totalResonanceEarned;
    }

    public long totalResonanceSpent() {
        return totalResonanceSpent;
    }

    /** Adds non-negative Resonance with saturation at {@link Long#MAX_VALUE}; returns amount credited. */
    public long addResonance(final long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long next = saturatingAdd(resonance, amount);
        long credited = next - resonance;
        if (credited <= 0L) {
            return 0L;
        }
        resonance = next;
        totalResonanceEarned = saturatingAdd(totalResonanceEarned, credited);
        touch();
        return credited;
    }

    /** Spends non-negative Resonance if affordable; zero-cost spends succeed without mutating state. */
    public boolean trySpendResonance(final long amount) {
        if (amount < 0L || resonance < amount) {
            return false;
        }
        if (amount == 0L) {
            return true;
        }
        resonance -= amount;
        totalResonanceSpent = saturatingAdd(totalResonanceSpent, amount);
        touch();
        return true;
    }

    /** Admin-only direct Resonance set, clamped to [0, Long.MAX_VALUE]. */
    public boolean setResonance(final long balance) {
        long clamped = Math.max(0L, balance);
        if (resonance == clamped) {
            return false;
        }
        resonance = clamped;
        touch();
        return true;
    }

    public Map<Integer, com.hardysaint.skylla.rune.LoadoutPreset> loadoutPresets() {
        return Collections.unmodifiableMap(loadoutPresets);
    }

    public Optional<com.hardysaint.skylla.rune.LoadoutPreset> loadoutPreset(final int slot) {
        return Optional.ofNullable(loadoutPresets.get(slot));
    }

    /** Snapshots the current active runes into slot 1..3; refuses empty sets so presets never wipe loadouts. */
    public boolean saveLoadoutPreset(final int slot, final String rawName) {
        if (!com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(slot)) {
            return false;
        }
        java.util.List<ResourceLocation> ids = com.hardysaint.skylla.rune.LoadoutMath.snapshotActive(activeRunes);
        if (ids.isEmpty()) {
            return false;
        }
        com.hardysaint.skylla.rune.LoadoutPreset preset =
                new com.hardysaint.skylla.rune.LoadoutPreset(slot, rawName, ids);
        if (preset.equals(loadoutPresets.get(slot))) {
            return false;
        }
        loadoutPresets.put(slot, preset);
        touch();
        return true;
    }

    /** Test/admin hook for storing an explicit preset; IDs are sanitized & capped. */
    public boolean putLoadoutPreset(final com.hardysaint.skylla.rune.LoadoutPreset preset) {
        if (preset == null || !com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(preset.slot())
                || preset.runeIds().isEmpty()) {
            return false;
        }
        if (preset.equals(loadoutPresets.get(preset.slot()))) {
            return false;
        }
        loadoutPresets.put(preset.slot(), preset);
        touch();
        return true;
    }

    public boolean clearLoadoutPreset(final int slot) {
        if (!com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(slot)
                || loadoutPresets.remove(slot) == null) {
            return false;
        }
        touch();
        return true;
    }

    /**
     * Applies a stored preset against current ownership &amp; enabled rules. Empty presets never clear
     * active runes accidentally; revoked runes drop out harmlessly while remaining usable runes apply.
     */
    public com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus applyLoadoutPreset(
            final int slot,
            final boolean requireActivation,
            final int maxActiveRunes,
            final java.util.function.Predicate<ResourceLocation> isUsable) {
        com.hardysaint.skylla.rune.LoadoutPreset preset = loadoutPresets.get(slot);
        com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus status =
                com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                        requireActivation, slot, preset, ownedRunes, isUsable);
        if (status != com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.APPLIED || preset == null) {
            return status;
        }
        java.util.List<ResourceLocation> resolved = com.hardysaint.skylla.rune.LoadoutMath.resolvePreset(
                preset.runeIds(), ownedRunes, isUsable, maxActiveRunes);
        if (resolved.isEmpty()) {
            return com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.NO_USABLE_RUNES;
        }
        if (!new LinkedHashSet<>(resolved).equals(activeRunes)) {
            activeRunes.clear();
            activeRunes.addAll(resolved);
            touch();
        }
        return status;
    }

    public boolean addDiscoveryProgress(final ResourceLocation ruleId, final long delta) {
        Objects.requireNonNull(ruleId, "ruleId");
        if (delta <= 0L) {
            return false;
        }
        long next = saturatingAdd(discoveryProgress.getOrDefault(ruleId, 0L), delta);
        discoveryProgress.put(ruleId, next);
        touch();
        return true;
    }

    public void copyFrom(final PlayerRuneProfile other) {
        // Monotonic across death & End-return clones: a fresh capability starts at revision 0, which
        // would otherwise cause ClientProfileCache to reject every post-respawn sync as "stale".
        this.revision = Math.max(this.revision, other.revision);
        this.runicCoins = other.runicCoins;
        this.totalCoinsEarned = other.totalCoinsEarned;
        this.totalCoinsSpent = other.totalCoinsSpent;
        this.startingBalanceGranted = other.startingBalanceGranted;
        this.discoveredRunes.clear();
        this.discoveredRunes.addAll(other.discoveredRunes);
        this.ownedRunes.clear();
        this.ownedRunes.addAll(other.ownedRunes);
        this.activeRunes.clear();
        this.activeRunes.addAll(other.activeRunes);
        this.discoveryProgress.clear();
        this.discoveryProgress.putAll(other.discoveryProgress);
        this.resonance = other.resonance;
        this.totalResonanceEarned = other.totalResonanceEarned;
        this.totalResonanceSpent = other.totalResonanceSpent;
        this.loadoutPresets.clear();
        this.loadoutPresets.putAll(other.loadoutPresets);
        normalize(-1);
        touch();
    }

    public CompoundTag saveNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(KEY_SCHEMA_VERSION, SCHEMA_VERSION);
        tag.putLong(KEY_COINS, runicCoins);
        tag.putLong(KEY_TOTAL_EARNED, totalCoinsEarned);
        tag.putLong(KEY_TOTAL_SPENT, totalCoinsSpent);
        tag.putBoolean(KEY_STARTING_GRANTED, startingBalanceGranted);
        tag.put(KEY_DISCOVERED, writeIds(discoveredRunes));
        tag.put(KEY_OWNED, writeIds(ownedRunes));
        tag.put(KEY_ACTIVE, writeIds(activeRunes));
        CompoundTag progress = new CompoundTag();
        discoveryProgress.forEach((id, value) -> progress.putLong(id.toString(), value));
        tag.put(KEY_PROGRESS, progress);
        tag.putLong(KEY_RESONANCE, resonance);
        tag.putLong(KEY_RESONANCE_EARNED, totalResonanceEarned);
        tag.putLong(KEY_RESONANCE_SPENT, totalResonanceSpent);
        CompoundTag presets = new CompoundTag();
        loadoutPresets.forEach((slot, preset) -> presets.put(String.valueOf(slot), preset.saveNBT()));
        tag.put(KEY_PRESETS, presets);
        tag.putLong(KEY_REVISION, revision);
        return tag;
    }

    public void loadNBT(final CompoundTag tag) {
        long savedRevision = Math.max(0L, tag.getLong(KEY_REVISION));
        runicCoins = Math.max(0L, tag.getLong(KEY_COINS));
        totalCoinsEarned = Math.max(0L, tag.getLong(KEY_TOTAL_EARNED));
        totalCoinsSpent = Math.max(0L, tag.getLong(KEY_TOTAL_SPENT));
        startingBalanceGranted = tag.getBoolean(KEY_STARTING_GRANTED);

        discoveredRunes.clear();
        ownedRunes.clear();
        activeRunes.clear();
        discoveryProgress.clear();
        loadoutPresets.clear();
        resonance = Math.max(0L, tag.getLong(KEY_RESONANCE));
        totalResonanceEarned = Math.max(resonance, Math.max(0L, tag.getLong(KEY_RESONANCE_EARNED)));
        totalResonanceSpent = Math.max(0L, tag.getLong(KEY_RESONANCE_SPENT));

        readIds(tag.getList(KEY_DISCOVERED, Tag.TAG_STRING), discoveredRunes);
        readIds(tag.getList(KEY_OWNED, Tag.TAG_STRING), ownedRunes);
        readIds(tag.getList(KEY_ACTIVE, Tag.TAG_STRING), activeRunes);

        boolean migrated = false;
        int savedSchema = tag.contains(KEY_SCHEMA_VERSION, Tag.TAG_INT) ? tag.getInt(KEY_SCHEMA_VERSION) : 1;
        if (savedSchema < 2) {
            migrated = migrateLegacyV1Ids();
        }

        if (tag.contains(KEY_PROGRESS, Tag.TAG_COMPOUND)) {
            CompoundTag progress = tag.getCompound(KEY_PROGRESS);
            for (String key : progress.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                long value = progress.getLong(key);
                if (id != null && value > 0L) {
                    discoveryProgress.put(id, value);
                }
            }
        }

        if (tag.contains(KEY_PRESETS, Tag.TAG_COMPOUND)) {
            CompoundTag presets = tag.getCompound(KEY_PRESETS);
            for (String key : presets.getAllKeys()) {
                int slot;
                try {
                    slot = Integer.parseInt(key);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(slot)
                        && presets.contains(key, Tag.TAG_COMPOUND)) {
                    com.hardysaint.skylla.rune.LoadoutPreset preset =
                            com.hardysaint.skylla.rune.LoadoutPreset.loadNBT(slot, presets.getCompound(key));
                    if (!preset.runeIds().isEmpty()) {
                        loadoutPresets.put(slot, preset);
                    }
                }
            }
        }

        // Always repair invariants on load, even if NBT was hand-edited or came from an older schema.
        // Preserve exact saved revision on clean loads; bump only if invariant repair changed state.
        boolean repaired = normalize(-1);
        if (migrated || repaired) {
            revision = saturatingAdd(savedRevision, 1L);
        } else {
            revision = savedRevision;
        }
    }

    /**
     * Upgrades v0.2.0 (schema 1) rune ownership/activation to the leveled tier matching its old power
     * (e.g. old 2% full-heal Shura -> Shura V; old 50% Aegis -> Aegis III). Discovery history retains
     * both the base inscription and the upgraded tier so collection progress never regresses.
     */
    private boolean migrateLegacyV1Ids() {
        Map<ResourceLocation, ResourceLocation> upgrades =
                com.hardysaint.skylla.rune.RuneCatalog.legacyV1Upgrades();
        boolean changed = false;
        Set<ResourceLocation> migratedOwned = new LinkedHashSet<>();
        for (ResourceLocation id : ownedRunes) {
            ResourceLocation upgraded = upgrades.get(id);
            if (upgraded != null) {
                migratedOwned.add(upgraded);
                discoveredRunes.add(id);
                discoveredRunes.add(upgraded);
                changed = true;
            } else {
                migratedOwned.add(id);
            }
        }
        Set<ResourceLocation> migratedActive = new LinkedHashSet<>();
        for (ResourceLocation id : activeRunes) {
            ResourceLocation upgraded = upgrades.get(id);
            if (upgraded != null) {
                migratedActive.add(upgraded);
                changed = true;
            } else {
                migratedActive.add(id);
            }
        }
        if (changed) {
            ownedRunes.clear();
            ownedRunes.addAll(migratedOwned);
            activeRunes.clear();
            activeRunes.addAll(migratedActive);
        }
        return changed;
    }

    private void touch() {
        if (revision < Long.MAX_VALUE) {
            revision++;
        }
    }

    public static long saturatingAdd(final long a, final long b) {
        if (b > 0L && a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        if (b < 0L && a < Long.MIN_VALUE - b) {
            return Long.MIN_VALUE;
        }
        return a + b;
    }

    private static ListTag writeIds(final Collection<ResourceLocation> ids) {
        ListTag list = new ListTag();
        for (ResourceLocation id : ids) {
            list.add(StringTag.valueOf(id.toString()));
        }
        return list;
    }

    private static void readIds(final ListTag list, final Set<ResourceLocation> target) {
        for (int i = 0; i < list.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null) {
                target.add(id);
            }
        }
    }
}
