package com.hardysaint.skylla.platform;

/**
 * The minimal set of environment facts the shared core needs, in place of the loader-specific
 * {@code DistExecutor} / {@code FMLEnvironment} / {@code FabricLoader.getEnvironmentType()} checks.
 *
 * <p>Reading a physical-side flag looks harmless, but the three loaders spell it three different ways
 * and the Forge form ({@code DistExecutor}) drags a Forge class into files that must also compile on
 * Fabric. So the shared core asks this class instead, and each loader answers once during initialisation.</p>
 *
 * <p>This is deliberately not a general abstraction layer: it holds only the flags that shared code
 * actually reads. Anything more belongs in the loader class that needs it.</p>
 */
public final class Platform {
    private static volatile Boolean clientSide;

    private Platform() {
    }

    /** Called once from each loader's entrypoint with its own side detection. */
    public static void setClientSide(final boolean value) {
        clientSide = value;
    }

    /** Predicate answering "is this an automation player" (Forge's {@code FakePlayer}). */
    @FunctionalInterface
    public interface AutomationTest {
        boolean isAutomation(net.minecraft.world.entity.player.Player player);
    }

    private static volatile AutomationTest automationTest = player -> false;

    /**
     * Installed by each loader so shared code can reject non-player automation entities without
     * referencing a loader-only type. Forge's {@code FakePlayer} is the case that matters: it would
     * otherwise earn rune progress and kill-discovery credit for machines.
     */
    public static void setAutomationTest(final AutomationTest test) {
        automationTest = test;
    }

    /** True when {@code player} is a loader automation entity rather than a real participant. */
    public static boolean isAutomationPlayer(final net.minecraft.world.entity.player.Player player) {
        return player != null && automationTest.isAutomation(player);
    }

    /**
     * True on a physical client. Defaults to false until a loader installs the real value, which makes
     * the "am I a client" branches take the dedicated-server path during early bootstrap — the safe
     * choice, because the client-only state they read is empty at that point anyway.
     */
    public static boolean isClientSide() {
        Boolean value = clientSide;
        return value != null && value;
    }
}
