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
 * can assert what the loader needs without a GL context.</p>
 *
 * <p>What is covered here: real construction of the loader-free main entrypoint, the metadata that declares
 * both stages, and the shared client-side clock. Client entrypoint construction cannot happen on a server
 * JVM — Fabric refuses to load client screens there — so {@code EntrypointProbe} does it in the
 * client-runtime CI job.</p>
 */
public final class SkyllaFabricClientSmokeTests implements FabricGameTest {

    /**
     * The main entrypoint must be constructible the way the loader does it.
     *
     * <p>{@code SkyllaFabric} is loader-free, so a server JVM can load and construct it — and a private
     * constructor there would break every dedicated server (it was private in 0.3.6 too). The
     * <em>client</em> entrypoint cannot be touched on a server at all: Fabric refuses to load
     * {@code net.minecraft.client.gui.screens.Screen} in SERVER environment, before any reflection happens.
     * That one is covered by {@code tools/check_static.py} and by the client-runtime CI job running
     * {@code EntrypointProbe}.</p>
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void main_entrypoint_is_constructible_by_the_loader(final GameTestHelper helper) {
        Class<?> type;
        try {
            type = Class.forName("com.hardysaint.skylla.SkyllaFabric", false,
                    SkyllaFabricClientSmokeTests.class.getClassLoader());
        } catch (ClassNotFoundException missing) {
            helper.fail("SkyllaFabric is not on the classpath: " + missing);
            return;
        }
        if (!Modifier.isPublic(type.getModifiers()) || Modifier.isAbstract(type.getModifiers())) {
            helper.fail("SkyllaFabric must be a public, non-abstract class for Fabric to instantiate it");
        }
        if (!ModInitializer.class.isAssignableFrom(type)) {
            helper.fail("SkyllaFabric no longer implements ModInitializer");
        }
        try {
            Object instance = type.getDeclaredConstructor().newInstance();
            if (instance == null) {
                helper.fail("SkyllaFabric constructed to null");
            }
        } catch (NoSuchMethodException missing) {
            helper.fail("SkyllaFabric has no no-argument constructor: " + missing);
        } catch (ReflectiveOperationException failure) {
            // A non-public constructor lands here: the 0.3.6 crash in its server-side form.
            helper.fail("Fabric could not construct SkyllaFabric: " + failure);
        }
        helper.succeed();
    }

    /**
     * Our own {@code fabric.mod.json} must still declare both stages and name the right classes.
     *
     * <p>Read through the loader's mod container, not {@code getResourceAsStream("/fabric.mod.json")}: that
     * path returns whichever mod wins the classpath, which in the dev run is Fabric API's metadata. The
     * first version of this test did exactly that and reported our own entrypoint as missing.</p>
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void metadata_declares_both_entrypoint_stages(final GameTestHelper helper) {
        net.fabricmc.loader.api.ModContainer container =
                net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("skylla").orElse(null);
        if (container == null) {
            helper.fail("the skylla mod container is not registered");
            return;
        }
        java.nio.file.Path metadata = container.findPath("fabric.mod.json").orElse(null);
        if (metadata == null) {
            helper.fail("skylla's fabric.mod.json is not readable from the mod container");
            return;
        }
        String json;
        try {
            json = java.nio.file.Files.readString(metadata, java.nio.charset.StandardCharsets.UTF_8);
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
