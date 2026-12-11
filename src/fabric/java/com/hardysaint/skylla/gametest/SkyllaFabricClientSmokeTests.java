package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.client.UiClock;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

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
 * <p>What is covered here: the constructor <em>shape</em> the loader requires on both entrypoints, the
 * metadata that declares them, and the shared client-side clock. Actual construction of the client
 * entrypoint cannot happen on a server JVM — its body references client screens, which the dedicated
 * server refuses to load — so that is done by {@code EntrypointProbe} in the client-runtime CI job.</p>
 */
public final class SkyllaFabricClientSmokeTests implements FabricGameTest {

    /**
     * The loader's contract, checked without initialising the class.
     *
     * <p>A server JVM cannot construct the client entrypoint: its body references {@code Minecraft} client
     * screens, and the dedicated server refuses to load {@code net.minecraft.client.gui.screens.Screen}
     * ("Cannot load class … in environment type SERVER"). That is expected and correct. What can be checked
     * here — and what 0.3.6 got wrong — is the <em>shape</em>: public class, not abstract, with a public
     * no-argument constructor. {@code Class.forName(..., false, ...)} resolves the type without initialising
     * it, so no client class is touched.</p>
     *
     * <p>The actual instantiation happens in the `Fabric client entrypoints` CI job, which runs
     * {@code EntrypointProbe} inside Loom's client runtime — see build.gradle.</p>
     */
    private static void assertLoaderCanInstantiate(final GameTestHelper helper, final String className) {
        Class<?> type;
        try {
            type = Class.forName(className, false, SkyllaFabricClientSmokeTests.class.getClassLoader());
        } catch (ClassNotFoundException missing) {
            helper.fail(className + " is not on the classpath: " + missing);
            return;
        }
        if (!Modifier.isPublic(type.getModifiers())) {
            helper.fail(className + " must be public for Fabric to instantiate it");
        }
        if (Modifier.isAbstract(type.getModifiers())) {
            helper.fail(className + " must not be abstract");
        }
        java.lang.reflect.Constructor<?> ctor;
        try {
            ctor = type.getDeclaredConstructor();
        } catch (NoSuchMethodException missing) {
            helper.fail(className + " has no no-argument constructor: " + missing.getMessage());
            return;
        }
        if (!Modifier.isPublic(ctor.getModifiers())) {
            // This is precisely the 0.3.6 crash: Fabric calls newInstance on a normally resolved
            // constructor, so a private one throws IllegalAccessException during "Initializing game".
            helper.fail(className + " constructor is not public (" + Modifier.toString(ctor.getModifiers())
                    + ") — Fabric will throw IllegalAccessException when it creates this entrypoint");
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
        // By name, not by class literal: a literal would resolve the client class on a server JVM.
        assertLoaderCanInstantiate(helper, "com.hardysaint.skylla.client.SkyllaFabricClient");
        assertLoaderCanInstantiate(helper, "com.hardysaint.skylla.SkyllaFabric");

        if (!ModInitializer.class.isAssignableFrom(com.hardysaint.skylla.SkyllaFabric.class)) {
            helper.fail("SkyllaFabric no longer implements ModInitializer");
        }
        helper.succeed();
    }

    /**
     * The metadata Fabric reads must still declare both stages, and the client one must point at the class
     * whose constructor the test above checks. Removing an entrypoint silently disables that half of the mod.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void metadata_declares_both_entrypoint_stages(final GameTestHelper helper) {
        String json;
        try (java.io.InputStream in = SkyllaFabricClientSmokeTests.class.getResourceAsStream("/fabric.mod.json")) {
            if (in == null) {
                helper.fail("fabric.mod.json is not on the runtime classpath");
                return;
            }
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException failure) {
            helper.fail("could not read fabric.mod.json: " + failure);
            return;
        }
        if (!json.contains("\"client\"")) {
            helper.fail("fabric.mod.json declares no 'client' entrypoint");
        }
        if (!json.contains("com.hardysaint.skylla.client.SkyllaFabricClient")) {
            helper.fail("fabric.mod.json no longer lists SkyllaFabricClient as the client entrypoint");
        }
        if (!json.contains("com.hardysaint.skylla.SkyllaFabric")) {
            helper.fail("fabric.mod.json no longer lists SkyllaFabric as the main entrypoint");
        }
        helper.succeed();
    }

    /**
     * Shared client-side state must initialise without a frame loop, because the client entrypoint resets
     * it on every disconnect. Only loader-free classes are touched here; anything that needs
     * {@code net.minecraft.client} is covered by the client-runtime job instead.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void shared_client_state_initialises_off_gl(final GameTestHelper helper) {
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
