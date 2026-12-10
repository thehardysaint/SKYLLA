package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.RunePassiveTicker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge's per-player tick for periodic passive runes.
 *
 * <p>The cadence, the interval gate and the whole refresh live in the shared
 * {@link RunePassiveTicker#onPlayerTick}; this hook only supplies the event and filters Forge's
 * {@code FakePlayer}, which is a Forge-only type and therefore belongs here rather than in shared code.</p>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgePassiveTickHook {
    private ForgePassiveTickHook() {
    }

    @SubscribeEvent
    public static void onPlayerTick(final TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.player instanceof ServerPlayer player)
                || player instanceof FakePlayer) {
            return;
        }
        RunePassiveTicker.onPlayerTick(player);
    }
}
