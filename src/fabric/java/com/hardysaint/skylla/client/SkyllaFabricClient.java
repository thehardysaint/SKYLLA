package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.SkyllaFabricNetwork;
import com.hardysaint.skylla.network.PacketSender;
import com.hardysaint.skylla.client.gui.RuneMenuScreen;
import com.hardysaint.skylla.client.gui.RuneUiStateCache;
import com.hardysaint.skylla.client.gui.SkillTreeView;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.network.packet.PacketContext;
import com.hardysaint.skylla.rune.tree.SkillTreeGraphCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * Fabric client wiring.
 *
 * <p>Runs only on the physical client ({@code client} entrypoint), so it may touch client-only types. It
 * installs the client half of the shared {@link PacketSender} transport and registers a receiver per
 * client-bound channel. The packets themselves and the side/threading rules are shared code, so this class
 * stays purely mechanical.</p>
 */
public final class SkyllaFabricClient implements ClientModInitializer {
    /**
     * Must be {@code public}, and the class must not be {@code final}-with-no-visible-constructor.
     *
     * <p>Fabric instantiates entrypoints reflectively through {@code DefaultLanguageAdapter}, which calls
     * {@code Constructor.newInstance} on a normally resolved constructor. A private constructor throws
     * {@code IllegalAccessException: …cannot access a member of class … with modifiers "private"} and the
     * game dies during "Initializing game" before any of this method runs. The dedicated-server GameTest
     * run never invokes the {@code client} entrypoint, so nothing caught it until a player launched the
     * jar; a CI job now runs the client initializer directly.</p>
     */
    public SkyllaFabricClient() {
    }

    @Override
    public void onInitializeClient() {
        Skylla.LOGGER.debug("SKYLLA client bootstrap (Fabric)");

        // Client intents (purchase / activate / ascend / sell / open chest) out to the server.
        PacketSender.installClient(SkyllaFabricClient::sendToServer);

        // Install the keybinds into Options -> Controls.
        com.hardysaint.skylla.client.keybind.SkyllaFabricKeyBindings.register();

        SkyllaFabricNetwork.registerClientReceivers(SkyllaFabricClient::receive);

        // Same per-frame and per-tick work as Forge's SkyllaClientEvents, from Fabric's own events.
        ClientTickEvents.END_CLIENT_TICK.register(SkyllaFabricClient::onEndClientTick);
        ClientTickEvents.START_CLIENT_TICK.register(client -> UiClock.onFrameStart());

        // The ability HUD. Fabric draws after vanilla's own HUD, which is where Forge's hotbar-overlay
        // hook sits, so the chips land in the same place on both loaders.
        HudRenderCallback.EVENT.register((guiGraphics, tickDelta) -> SkyllaHudOverlay.onRenderOverlay(
                guiGraphics, Minecraft.getInstance().getWindow()));

        // HUD state must not survive a world change, or a stale profile paints the next server's HUD.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetClientState());
    }

    /**
     * Forge's {@code TickEvent.ClientTickEvent} equivalent: debounced config saves and the menu keybind.
     */
    private static void onEndClientTick(final Minecraft mc) {
        SkyllaClientConfig.tickPendingSave();
        while (SkyllaKeyBindings.OPEN_MENU.consumeClick()) {
            if (mc.player == null) {
                continue;
            }
            if (mc.screen instanceof RuneMenuScreen menu) {
                // Never close the menu while the player is typing in a search box (e.g. "lifesteal").
                if (!menu.isTextInputFocused()) {
                    mc.screen.onClose();
                }
            } else if (mc.screen == null) {
                mc.setScreen(new RuneMenuScreen());
            }
        }
    }

    /** Mirrors Forge's {@code ClientPlayerNetworkEvent.LoggingOut} handler, call for call. */
    private static void resetClientState() {
        ClientProfileCache.clear();
        ClientEconomyCache.clear();
        ClientEconomySnapshot.clearDerivedCaches();
        ClientRuneStatusCache.clear();
        SkillTreeView.clearSessionCamera();
        SkillTreeGraphCache.clear();
        RuneUiStateCache.clearSessionCache();
        SkyllaClientConfig.flushPendingSave();
        SkyllaHudOverlay.resetAnimations();
        UiClock.reset();
        ClientLang.clear();
    }

    /** Applies one client-bound payload, then lets the shared rules decide where the work runs. */
    private static void receive(final ResourceLocation channel, final FriendlyByteBuf buf) {
        Object packet = SkyllaFabricNetwork.decodeClientBound(channel, buf);
        if (packet != null) {
            PacketContext.dispatch(new ClientContext(), packet);
        }
    }

    private static void sendToServer(final Object packet) {
        ResourceLocation channel = SkyllaFabricNetwork.channelFor(packet.getClass());
        if (channel == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        SkyllaFabricNetwork.encode(packet, buf);
        ClientPlayNetworking.send(channel, buf);
    }

    /** Fabric client-side context: on a physical client, and hops work onto the render thread. */
    private record ClientContext() implements PacketContext {
        @Override
        public boolean isClientSide() {
            return true;
        }

        @Override
        public void enqueue(final Runnable work) {
            Minecraft.getInstance().execute(work);
        }
    }
}
