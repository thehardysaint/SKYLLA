package com.hardysaint.skylla.event;

import com.hardysaint.skylla.chest.ChestReloadListener;
import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.data.FabricProfileStore;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DiscoveryReloadListener;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.SellValueReloadListener;
import com.hardysaint.skylla.network.RuneProcService;
import com.hardysaint.skylla.network.RuneStatusService;
import com.hardysaint.skylla.network.packet.C2SAscendRunePacket;
import com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket;
import com.hardysaint.skylla.loot.RuneLootReloadListener;
import com.hardysaint.skylla.rune.RuneMetadataReloadListener;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import com.hardysaint.skylla.rune.ability.RunePassiveTicker;
import com.hardysaint.skylla.rune.ability.RuneRewindTracker;
import com.hardysaint.skylla.rune.ability.RuneTempoTracker;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Fabric's player lifecycle, tick, and shutdown wiring.
 *
 * <p>Mirrors Forge's {@code PlayerLifecycleEvents} and {@code ForgePassiveTickHook}. The per-event bodies
 * are the same calls in the same order, because the ordering is what the profile/economy caches depend on;
 * only the event sources differ.</p>
 */
public final class FabricLifecycleHooks {
    private FabricLifecycleHooks() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(FabricLifecycleHooks::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(FabricLifecycleHooks::onServerStopping);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            FabricProfileStore.onPlayerJoin(player);
            ProfileService.initializeAndSync(player);
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Player player = handler.getPlayer();
            clearPerPlayerState(player);
            FabricProfileStore.onPlayerLeft(player);
        });

        // Respawning produces a new ServerPlayer instance whose profile must be re-attached and re-synced;
        // Fabric reports the copy as COPY_FROM, which is the equivalent of Forge's PlayerEvent.Clone.
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            FabricProfileStore.copyProfile(oldPlayer, newPlayer);
            if (!alive) {
                // Death resets family cooldowns and out-of-combat timers, as vanilla clears potion effects.
                RuneCooldowns.clearPlayer(oldPlayer.getUUID());
                RuneRewindTracker.clearPlayer(oldPlayer.getUUID());
                RuneTempoTracker.clearPlayer(oldPlayer.getUUID());
                RuneTriggerEffects.clearPlayer(oldPlayer.getUUID());
            }
            RunePassiveTicker.refreshPlayer(newPlayer);
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                ProfileService.initializeAndSync(newPlayer));

        // Dimension changes keep the same instance on Fabric (there is no ServerPlayerEvents hook for it),
        // so only the derived state is refreshed. The shared AttributeModifiers do not survive a level swap.
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            RunePassiveTicker.refreshPlayer(player);
            ProfileService.sync(player);
            RuneStatusService.sync(player);
        });

        ServerTickEvents.END_SERVER_TICK.register(FabricLifecycleHooks::onEndTick);

        registerDatapackListeners();
    }

    /**
     * The five datapack listeners, registered on Fabric's resource manager.
     *
     * <p>Forge takes these from {@code AddReloadListenerEvent}; Fabric exposes the same vanilla
     * {@code ResourceManagerHelper} hook. Without them every datapack-driven service is empty: chest tiers,
     * sell values, loot rules, discovery rules and rune metadata all report zero entries, which is exactly
     * what the ported tests caught.</p>
     *
     * <p>Each listener is a vanilla {@code SimpleJsonResourceReloadListener}; the adapter only bridges it to
     * Fabric's listener interface, so the parsing code stays shared.</p>
     */
    private static void registerDatapackListeners() {
        ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA).registerReloadListener(new Bridge(new ChestReloadListener()));
        ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA).registerReloadListener(new Bridge(new DiscoveryReloadListener()));
        ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA).registerReloadListener(new Bridge(new SellValueReloadListener()));
        ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA).registerReloadListener(new Bridge(new RuneLootReloadListener()));
        ResourceManagerHelper.get(net.minecraft.server.packs.PackType.SERVER_DATA).registerReloadListener(new Bridge(new RuneMetadataReloadListener()));
    }

    /**
     * Adapts a vanilla reload listener to Fabric's interface.
     *
     * <p>Fabric wants a {@code ResourceManager}; the vanilla listener wants a {@code ResourceManager} plus a
     * profiler, which is what {@code apply} is given here. The profile output is therefore flat, which only
     * affects datapack-reload timing labels.</p>
     */
    private record Bridge(net.minecraft.server.packs.resources.PreparableReloadListener delegate)
            implements SimpleSynchronousResourceReloadListener {
        @Override
        public net.minecraft.resources.ResourceLocation getFabricId() {
            return new net.minecraft.resources.ResourceLocation("skylla", delegate.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
        }

        @Override
        public void onResourceManagerReload(final net.minecraft.server.packs.resources.ResourceManager manager) {
            delegate.reload(new net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier() {
                @Override
                public <T> java.util.concurrent.CompletableFuture<T> wait(final T value) {
                    return java.util.concurrent.CompletableFuture.completedFuture(value);
                }
            }, manager, net.minecraft.util.profiling.InactiveProfiler.INSTANCE,
                    net.minecraft.util.profiling.InactiveProfiler.INSTANCE,
                    // Run prepare/apply inline: Fabric only asks for "reload finished", and these listeners
                    // are plain JSON parsing. Offloading here would race the first world load.
                    Runnable::run, Runnable::run);
        }
    }

    private static void onServerStarted(final MinecraftServer server) {
        FabricProfileStore.onServerStarted(server);
    }

    private static void onServerStopping(final MinecraftServer server) {
        RuneTriggerEffects.clearAll();
        EconomyService.clearAll();
        ChestService.clearAll();
        RuneCooldowns.clearAll();
        RuneRewindTracker.clearAll();
        RuneTempoTracker.clearAll();
        RuneProcService.clearAll();
        com.hardysaint.skylla.rune.ability.RuneCombatContext.DeferredAmount.clearAll();
        C2SAscendRunePacket.clearAll();
        C2SLoadoutPresetPacket.clearAll();
        FabricProfileStore.onServerStopping();
    }

    /**
     * Periodic passive runes. The cadence and the interval gate live in the shared
     * {@link RunePassiveTicker}; unlike Forge there is no {@code FakePlayer} to filter, because Fabric has no
     * equivalent player subclass.
     */
    private static void onEndTick(final MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            RunePassiveTicker.onPlayerTick(player);
        }
    }

    private static void clearPerPlayerState(final Player player) {
        RuneTriggerEffects.clearPlayer(player.getUUID());
        EconomyService.clearPlayer(player.getUUID());
        ChestService.clearPlayer(player.getUUID());
        RuneCooldowns.clearPlayer(player.getUUID());
        RuneRewindTracker.clearPlayer(player.getUUID());
        RuneTempoTracker.clearPlayer(player.getUUID());
        RuneProcService.clearPlayer(player.getUUID());
        C2SAscendRunePacket.clearPlayer(player.getUUID());
        C2SLoadoutPresetPacket.clearPlayer(player.getUUID());
        if (player instanceof ServerPlayer serverPlayer) {
            RunePassiveTicker.clearAttributes(serverPlayer);
        }
    }
}
