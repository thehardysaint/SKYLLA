package com.hardysaint.skylla.data;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player profile storage for Fabric.
 *
 * <p>Forge hangs the profile off a {@code Capability}. Fabric 1.20.1 has no data-attachment API — that
 * arrived in 1.20.5 — so the alternatives were a third-party dependency (Cardinal Components) or a mixin
 * into {@code ServerPlayer}. The profile is already persisted as plain NBT by
 * {@link PlayerRuneProfile#saveNBT()}, so neither is worth it: this keeps the profile in a server-scoped
 * map and writes each one to {@code <world>/skylla/<uuid>.nbt}.</p>
 *
 * <p>That gives the same observable behaviour as the capability: one profile per player, surviving death,
 * dimension changes, relogging and server restarts. What it does not give is the column in vanilla's own
 * player file, which nothing in SKYLLA reads.</p>
 *
 * <p>Lifecycle is driven from the Fabric event hooks: load on join, save on quit and on server stop. Saves
 * are synchronous at those two points because both are already on the server thread and both are the last
 * chance to persist before the profile is dropped from memory.</p>
 */
public final class FabricProfileStore implements ProfileAttachment.Provider {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Loaded profiles, keyed by player UUID. Only the server owns entries. */
    private static final Map<UUID, PlayerRuneProfile> LOADED = new ConcurrentHashMap<>();

    /** Where profile NBT lives for the current world, or null before a server has started. */
    private static volatile Path root;

    private FabricProfileStore() {
    }

    /** Called once from the Fabric entrypoint; shared code resolves profiles through this. */
    public static void install() {
        ProfileAttachment.install(new FabricProfileStore());
    }

    /**
     * The player's profile, created on first use.
     *
     * <p>Forge's capability is attached to every {@code Player} at construction, including ones that never
     * log in (GameTest players, for instance). Lazy creation here gives the same answer: any player the
     * server can see has a profile, whether or not a join event ever fired for them.</p>
     */
    @Override
    public Optional<PlayerRuneProfile> get(final Player player) {
        if (player == null) {
            return Optional.empty();
        }
        return Optional.of(LOADED.computeIfAbsent(player.getUUID(), id -> new PlayerRuneProfile()));
    }

    /** Points the store at the running server's world directory. Safe to call on every server start. */
    public static void onServerStarted(final MinecraftServer server) {
        root = server.getWorldPath(LevelResource.ROOT).resolve("skylla");
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            LOGGER.error("Could not create the SKYLLA profile directory {}; profiles will not persist", root, ex);
        }
    }

    /** Loads (or creates) the player's profile. Idempotent: a second login for the same UUID is a no-op. */
    public static void onPlayerJoin(final ServerPlayer player) {
        UUID id = player.getUUID();
        PlayerRuneProfile existing = LOADED.get(id);
        if (existing != null) {
            return;
        }
        PlayerRuneProfile profile = new PlayerRuneProfile();
        Path file = profileFile(id);
        if (file != null && Files.isRegularFile(file)) {
            try {
                CompoundTag tag = NbtIo.readCompressed(file.toFile());
                profile.loadNBT(tag);
            } catch (IOException | RuntimeException ex) {
                // A corrupt file must not cost the player their session; start clean and keep the file.
                LOGGER.error("Could not read the SKYLLA profile at {}; starting a fresh profile", file, ex);
            }
        }
        LOADED.put(id, profile);
    }

    /**
     * Carries the profile from the dead player instance to its replacement.
     *
     * <p>Fabric keeps the UUID across respawn and fires {@code COPY_FROM} with both instances, but the map is
     * keyed by UUID, so the entry is already reachable. Copying explicitly keeps this equivalent to Forge's
     * capability clone rather than relying on that: if a future change keyed storage by instance, this is
     * where the profile would otherwise vanish on death.</p>
     */
    public static void copyProfile(final Player original, final Player replacement) {
        PlayerRuneProfile source = LOADED.get(original.getUUID());
        if (source == null) {
            return;
        }
        PlayerRuneProfile target = LOADED.computeIfAbsent(replacement.getUUID(), id -> new PlayerRuneProfile());
        if (target != source) {
            target.copyFrom(source);
        }
    }

    /** Writes and drops the profile. Called on disconnect and on server stop. */
    public static void onPlayerLeft(final Player player) {
        UUID id = player.getUUID();
        PlayerRuneProfile profile = LOADED.get(id);
        if (profile == null) {
            return;
        }
        save(id, profile);
        LOADED.remove(id);
    }

    /** Final flush for every remaining player; a server stop does not always fire per-player disconnects. */
    public static void onServerStopping() {
        LOADED.forEach(FabricProfileStore::save);
        LOADED.clear();
        root = null;
    }

    private static void save(final UUID id, final PlayerRuneProfile profile) {
        Path file = profileFile(id);
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(profile.saveNBT(), file.toFile());
        } catch (IOException ex) {
            LOGGER.error("Could not save the SKYLLA profile for {} to {}", id, file, ex);
        }
    }

    private static Path profileFile(final UUID id) {
        Path current = root;
        return current == null ? null : current.resolve(id + ".nbt");
    }
}
