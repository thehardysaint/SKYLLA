package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.ProfileAttachment;
import com.hardysaint.skylla.data.PlayerProfileProvider;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.network.RuneStatusService;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import com.hardysaint.skylla.rune.ability.RunePassiveTicker;
import com.hardysaint.skylla.rune.ability.RuneRewindTracker;
import com.hardysaint.skylla.rune.ability.RuneTempoTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Capability attachment, death/dimension cloning, and login/respawn synchronization.
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerLifecycleEvents {
    private PlayerLifecycleEvents() {
    }

    @SubscribeEvent
    public static void onAttachCapabilities(final AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(PlayerProfileCapability.ID, new PlayerProfileProvider());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(final PlayerEvent.Clone event) {
        // Fires both on death and when returning from the End. Runes and currency are persistent
        // world progression, so they are always carried over to the new Player instance.
        Player original = event.getOriginal();
        original.reviveCaps();
        ProfileAttachment.get(original).ifPresent(oldProfile ->
                ProfileAttachment.get(event.getEntity()).ifPresent(newProfile ->
                        newProfile.copyFrom(oldProfile)));
        original.invalidateCaps();
        if (event.isWasDeath()) {
            // Death resets all family cooldowns and out-of-combat timers along with vanilla potion effects.
            RuneCooldowns.clearPlayer(original.getUUID());
            RuneRewindTracker.clearPlayer(original.getUUID());
            RuneTempoTracker.clearPlayer(original.getUUID());
            RuneTriggerEffects.clearPlayer(original.getUUID());
        }
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            RunePassiveTicker.refreshPlayer(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            ProfileService.initializeAndSync(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(final PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            ProfileService.initializeAndSync(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            RunePassiveTicker.refreshPlayer(serverPlayer);
            ProfileService.sync(serverPlayer);
            RuneStatusService.sync(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(final PlayerEvent.PlayerLoggedOutEvent event) {
        RuneTriggerEffects.clearPlayer(event.getEntity().getUUID());
        EconomyService.clearPlayer(event.getEntity().getUUID());
        ChestService.clearPlayer(event.getEntity().getUUID());
        RuneCooldowns.clearPlayer(event.getEntity().getUUID());
        RuneRewindTracker.clearPlayer(event.getEntity().getUUID());
        RuneTempoTracker.clearPlayer(event.getEntity().getUUID());
        com.hardysaint.skylla.network.RuneProcService.clearPlayer(event.getEntity().getUUID());
        com.hardysaint.skylla.network.packet.C2SAscendRunePacket.clearPlayer(event.getEntity().getUUID());
        com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.clearPlayer(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            RunePassiveTicker.clearAttributes(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event) {
        RuneTriggerEffects.clearAll();
        EconomyService.clearAll();
        ChestService.clearAll();
        RuneCooldowns.clearAll();
        RuneRewindTracker.clearAll();
        RuneTempoTracker.clearAll();
        com.hardysaint.skylla.network.RuneProcService.clearAll();
        com.hardysaint.skylla.network.packet.C2SAscendRunePacket.clearAll();
        com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.clearAll();
    }
}
