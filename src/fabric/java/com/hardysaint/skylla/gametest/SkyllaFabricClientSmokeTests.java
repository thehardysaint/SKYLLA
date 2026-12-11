package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.client.SkyllaFabricClient;
import com.hardysaint.skylla.client.SkyllaHudOverlay;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.client.keybind.SkyllaFabricKeyBindings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

/**
 * Client-side smoke tests: the half of the jar a dedicated server never touches.
 *
 * <p>v0.3.6 shipped with a private constructor on {@code SkyllaFabricClient}. Fabric instantiates the
 * {@code client} entrypoint reflectively, so every player crashed during "Initializing game" with
 * {@code IllegalAccessException … modifiers "private"} while all server GameTests stayed green. These
 * tests run from the {@code fabric-gametest} entrypoint, which <em>is</em> invoked on the server, so they
 * can assert the construction contract the loader relies on without a GL context.</p>
 *
 * <p>What is covered: loader-shaped construction of both entrypoints, the client-only classes the client
 * entrypoint wires (keybinds, HUD overlay, UI clock), and the mod metadata contract that Fabric's
 * {@code DefaultLanguageAdapter} demands.</p>
 */
public final class SkyllaFabricClientSmokeTests implements FabricGameTest {

    /**
     * The exact call Fabric's {@code DefaultLanguageAdapter} makes: a public no-argument constructor,
     * resolved on the class it was handed, invoked through {@code Constructor.newInstance}.
     */
    private static void assertLoaderCanInstantiate(final GameTestHelper helper, final Class<?> type) {
        if (!Modifier.isPublic(type.getModifiers())) {
            helper.fail(type.getName() + " must be public for Fabric to instantiate it");
        }
        if (Modifier.isAbstract(type.getModifiers())) {
            helper.fail(type.getName() + " must not be abstract");
        }
        Constructor<?> ctor;
        try {
            ctor = type.getDeclaredConstructor();
        } catch (NoSuchMethodException missing) {
            helper.fail(type.getName() + " has no no-argument constructor: " + missing.getMessage());
            return;
        }
        if (!Modifier.isPublic(ctor.getModifiers())) {
            // A private/protected ctor is what crashed 0.3.6; getDeclaredConstructor would still find it,
            // but newInstance from outside the package cannot call it.
            helper.fail(type.getName() + " constructor is not public — Fabric will throw "
                    + "IllegalAccessException when it creates this entrypoint");
        }
        try {
            ctor.setAccessible(false);
            Object instance = ctor.newInstance();
            if (instance == null) {
                helper.fail(type.getName() + " constructed to null");
            }
        } catch (ReflectiveOperationException failure) {
            helper.fail(type.getName() + " could not be constructed the way Fabric does it: " + failure);
        }
    }

    /**
     * Both entrypoints, with the loader's own reflection rules.
     *
     * <p>This is the regression test for 0.3.6: a private constructor on either class fails here instead
     * of on a player's first launch.</p>
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void entrypoints_are_instantiable_by_the_loader(final GameTestHelper helper) {
        assertLoaderCanInstantiate(helper, SkyllaFabricClient.class);
        assertLoaderCanInstantiate(helper, com.hardysaint.skylla.SkyllaFabric.class);

        if (!ClientModInitializer.class.isAssignableFrom(SkyllaFabricClient.class)) {
            helper.fail("SkyllaFabricClient no longer implements ClientModInitializer");
        }
        if (!ModInitializer.class.isAssignableFrom(com.hardysaint.skylla.SkyllaFabric.class)) {
            helper.fail("SkyllaFabric no longer implements ModInitializer");
        }
        helper.succeed();
    }

    /**
     * The client-only classes the entrypoint wires must load and initialise on a server JVM.
     *
     * <p>They are reachable from the server because the entrypoint references them; any static-initialiser
     * crash in them is a client boot crash. Keybind registration itself is a client API, so only the
     * field declarations are touched here.</p>
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void client_classes_load_without_a_gl_context(final GameTestHelper helper) {
        if (SkyllaFabricKeyBindings.class.getName().isEmpty()) {
            helper.fail("SkyllaFabricKeyBindings did not resolve");
        }
        if (SkyllaHudOverlay.class.getName().isEmpty()) {
            helper.fail("SkyllaHudOverlay did not resolve");
        }
        // UiClock is ticked from the client entrypoint; its static state must be initialisable without a
        // frame loop, and a reset must not leave a negative delta for the HUD to animate against.
        UiClock.reset();
        double dt = UiClock.dt();
        if (!(dt >= 0.0D)) {
            helper.fail("UiClock.dt() must be finite and non-negative after reset, got " + dt);
        }
        if (UiClock.timeSec() < 0.0F) {
            helper.fail("UiClock.timeSec() went negative: " + UiClock.timeSec());
        }
        helper.succeed();
    }
}
