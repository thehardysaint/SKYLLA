package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.item.SealedRuneItem;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Populates bound Sealed Rune variants in the Creative Tools & Utilities / Search tabs. */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SkyllaItemEvents {
    private SkyllaItemEvents() {
    }

    @SubscribeEvent
    public static void onBuildCreativeTabs(final BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.TOOLS_AND_UTILITIES) {
            return;
        }
        for (RuneDefinition def : RuneRegistry.all()) {
            event.accept(SealedRuneItem.forRune(def.id(), 1), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }
}
