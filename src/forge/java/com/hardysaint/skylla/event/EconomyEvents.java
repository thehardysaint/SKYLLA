package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.economy.EconomyService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Pushes authoritative store prices and item sale values on player login and after {@code /reload}.
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EconomyEvents {
    private EconomyEvents() {
    }

    @SubscribeEvent
    public static void onDatapackSync(final OnDatapackSyncEvent event) {
        ServerPlayer joining = event.getPlayer();
        if (joining != null) {
            EconomyService.syncEconomy(joining);
        } else if (event.getPlayerList().getServer() != null) {
            EconomyService.syncEconomyToAll(event.getPlayerList().getServer());
        }
    }
}
