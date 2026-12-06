package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.discovery.DiscoveryService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AdvancementDiscoveryEvents {
    private AdvancementDiscoveryEvents() {
    }

    @SubscribeEvent
    public static void onAdvancementEarned(final AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            DiscoveryService.onAdvancementEarned(serverPlayer, event.getAdvancement().getId());
        }
    }
}
