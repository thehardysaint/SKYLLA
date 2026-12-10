package com.hardysaint.skylla;

import com.hardysaint.skylla.compat.ForgePlatform;
import com.hardysaint.skylla.chest.ChestReloadListener;
import com.hardysaint.skylla.client.SkyllaClient;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DiscoveryReloadListener;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.SellValueReloadListener;
import com.hardysaint.skylla.item.ForgeItemRegistration;
import com.hardysaint.skylla.loot.RuneLootReloadListener;
import com.hardysaint.skylla.loot.SkyllaLootModifiers;
import com.hardysaint.skylla.network.RuneStatusService;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.rune.RuneMetadataReloadListener;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * SKYLLA — Discover. Collect. Empower. Transcend.
 *
 * <p>Common entry point. Client-only initialization must never be referenced here;
 * client hooks are registered from a {@code Dist.CLIENT}-isolated entry point.</p>
 */
@Mod(Skylla.MOD_ID)
public final class ForgeEntrypoint {

    /**
     * No-arg by necessity: FML 47.0.x constructs a mod with {@code getDeclaredConstructor()} and has no
     * support for injecting {@link FMLJavaModLoadingContext} (that arrived in later 47.x builds). The
     * obsolete accessor below works on every build in the line, which is what {@code [47,)} promises.
     */
    @SuppressWarnings("removal") // FMLJavaModLoadingContext#get() is fine across 1.20.1; deleted only in 1.21+.
    public ForgeEntrypoint() {
        final FMLJavaModLoadingContext modContext = FMLJavaModLoadingContext.get();
        SkyllaConfig.register();

        // Shared code rejects automation players without knowing Forge has a FakePlayer type.
        com.hardysaint.skylla.platform.Platform.setAutomationTest(
                player -> player instanceof net.minecraftforge.common.util.FakePlayer);

        // Built-in rune & category definitions contain no config reads and are safe to register now.
        SkyllaRunes.bootstrap();

        IEventBus modBus = modContext.getModEventBus();
        ForgeItemRegistration.register(modBus);
        SkyllaLootModifiers.register(modBus);
        modBus.addListener(this::onCommonSetup);
        modBus.addListener(PlayerProfileCapability::register);
        // Shared code resolves profiles through ProfileAttachment; point it at the capability.
        PlayerProfileCapability.installProvider();
        modBus.addListener(SkyllaConfig::onModConfigEvent);

        modBus.addListener(this::onConfigChanged);

        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        // The command tree is shared; each loader only supplies the event that hands it a dispatcher.
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.RegisterCommandsEvent event) ->
                com.hardysaint.skylla.command.SkyllaCommand.register(event.getDispatcher()));

        // Double-lambda keeps SkyllaClient (and everything it touches) unloaded on dedicated servers.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SkyllaClient.init(modBus, ForgePlatform.modContainer(Skylla.MOD_ID)));
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            SkyllaNetwork.register();
            ForgeItemRegistration.publish();
        });
    }

    private void onAddReloadListeners(final AddReloadListenerEvent event) {
        event.addListener(new RuneMetadataReloadListener());
        event.addListener(new DiscoveryReloadListener());
        event.addListener(new SellValueReloadListener());
        event.addListener(new ChestReloadListener());
        event.addListener(new RuneLootReloadListener());
    }

    private void onConfigChanged(final ModConfigEvent event) {
        if (!(event instanceof ModConfigEvent.Reloading) && !(event instanceof ModConfigEvent.Loading)) {
            return;
        }
        if (event.getConfig().getSpec() != SkyllaConfig.SERVER_SPEC) {
            return;
        }
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && !server.isStopped()) {
            server.execute(() -> {
                EconomyService.syncEconomyToAll(server);
                // Live config edits (e.g. lowering maxActiveRunes) take effect without relogging.
                for (var player : server.getPlayerList().getPlayers()) {
                    ProfileService.get(player).ifPresent(profile -> {
                        if (profile.normalize(SkyllaConfig.maxActiveRunes())) {
                            ProfileService.sync(player, profile);
                        }
                    });
                    com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
                    RuneStatusService.sync(player);
                }
            });
        }
    }

}
