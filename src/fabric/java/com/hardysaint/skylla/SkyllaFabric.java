package com.hardysaint.skylla;

import com.hardysaint.skylla.command.SkyllaCommand;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.FabricProfileStore;
import com.hardysaint.skylla.event.FabricCombatHooks;
import com.hardysaint.skylla.event.FabricLifecycleHooks;
import com.hardysaint.skylla.item.FabricItemRegistration;
import com.hardysaint.skylla.platform.Platform;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fabric entry point for SKYLLA.
 *
 * <p>Mirrors the Forge target's {@code Skylla} constructor: the same shared bootstrap runs regardless of
 * loader, and only the registration/event wiring beneath it differs. Everything invoked here lives in
 * {@code src/main/java} (the loader-free core), which is what keeps the three jars from drifting apart.</p>
 *
 * <p>Fabric's {@code main} entry point runs on both the physical client and the dedicated server, so
 * nothing client-only may be touched here; client wiring lives in {@code SkyllaFabricClient}.</p>
 */
public final class SkyllaFabric implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("skylla");

    /**
     * Public and no-argument: Fabric's {@code DefaultLanguageAdapter} reflects on it with
     * {@code Constructor.newInstance}. There is no implicit default constructor here because the fields
     * above are static, so the class previously declared a private one and the loader could not create the
     * entrypoint at all. Server boots used to pass because the GameTest run instantiates nothing by hand.
     */
    public SkyllaFabric() {
    }

    @Override
    public void onInitialize() {
        LOGGER.info("SKYLLA bootstrap (Fabric)");
        // Shared code reads Platform.isClientSide() instead of the loader-specific dist checks.
        Platform.setClientSide(FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT);
        SkyllaConfig.register(FabricLoader.getInstance().getConfigDir());
        // Fabric has no FakePlayer subclass; nothing on this target needs automation players rejected.
        SkyllaRunes.bootstrap();
        FabricItemRegistration.register();
        // Shared code resolves profiles through ProfileAttachment; point it at the Fabric store.
        FabricProfileStore.install();
        SkyllaFabricNetwork.register();
        // Server-authoritative gameplay: combat, player lifecycle, and the passive-rune tick.
        FabricCombatHooks.register();
        FabricLifecycleHooks.register();
        // Same /skylla tree the Forge jar builds; only the registration event differs.
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) -> SkyllaCommand.register(dispatcher));
    }
}
