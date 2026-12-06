package com.hardysaint.skylla.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
    public static final int SCHEMA_VERSION = 1;

    private static final String KEY_SCHEMA_VERSION = "SchemaVersion";
    private static final String KEY_COINS = "RunicCoins";
    private static final String KEY_TOTAL_EARNED = "TotalCoinsEarned";
    private static final String KEY_TOTAL_SPENT = "TotalCoinsSpent";
    private static final String KEY_STARTING_GRANTED = "StartingBalanceGranted";
    private static final String KEY_DISCOVERED = "DiscoveredRunes";
    private static final String KEY_OWNED = "OwnedRunes";
    private static final String KEY_ACTIVE = "ActiveRunes";
    private static final String KEY_PROGRESS = "DiscoveryProgress";
    private static final String KEY_REVISION = "Revision";

    private long runicCoins;
    private long totalCoinsEarned;
    private long totalCoinsSpent;
    private boolean startingBalanceGranted;
    private final Set<ResourceLocation> discoveredRunes = new LinkedHashSet<>();
    private final Set<ResourceLocation> ownedRunes = new LinkedHashSet<>();
    private final Set<ResourceLocation> activeRunes = new LinkedHashSet<>();
    private final Map<ResourceLocation, Long> discoveryProgress = new LinkedHashMap<>();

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
            if (maxActiveRunes >= 0 && activeRunes.size() >= maxActiveRunes) {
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

    /** Re-enforces subset invariants and active-slot cap (e.g. after config changes or NBT load). */
    public boolean normalize(final int maxActiveRunes) {
        boolean changed = discoveredRunes.addAll(ownedRunes);
        changed |= activeRunes.retainAll(ownedRunes);
        if (maxActiveRunes >= 0 && activeRunes.size() > maxActiveRunes) {
            int kept = 0;
            var iterator = activeRunes.iterator();
            while (iterator.hasNext()) {
                iterator.next();
                if (kept++ >= maxActiveRunes) {
                    iterator.remove();
                    changed = true;
                }
            }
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

        readIds(tag.getList(KEY_DISCOVERED, Tag.TAG_STRING), discoveredRunes);
        readIds(tag.getList(KEY_OWNED, Tag.TAG_STRING), ownedRunes);
        readIds(tag.getList(KEY_ACTIVE, Tag.TAG_STRING), activeRunes);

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

        // Always repair invariants on load, even if NBT was hand-edited or came from an older schema.
        // Preserve exact saved revision on clean loads; bump only if invariant repair changed state.
        if (normalize(-1)) {
            revision = saturatingAdd(savedRevision, 1L);
        } else {
            revision = savedRevision;
        }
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
