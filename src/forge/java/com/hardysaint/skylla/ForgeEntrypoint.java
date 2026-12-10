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
import com.hardysaint.skylla.item.SkyllaItems;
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

    }
