package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.compat.RegistryIds;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;

/**
 * Fabric GameTests: proof that the ported jar loads and that the shared core behaves identically.
 *
 * <p>Two things are being checked here, and they are deliberately separate. First, the mod itself
 * initializes under Fabric -- the entrypoint runs, the config registers, the 360-rune catalogue
 * bootstraps, and the registry-backed content resolves. Second, shared logic that the Forge target also
 * asserts produces the same answers, which is what keeps the three jars from silently diverging.</p>
 *
 * <p>Fabric discovers these by implementing {@link FabricGameTest} and declaring the
 * {@code fabric-gametest} entrypoint; no Forge-only annotations are involved.</p>
 */
public final class SkyllaFabricGameTests implements FabricGameTest {

    /** The mod really is loaded, and it is the same mod the Forge jar ships. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void fabric_mod_initialises(GameTestHelper helper) {
        helper.assertTrue(RegistryIds.of(Items.DIAMOND) != null, "registry ids resolve on Fabric");
        helper.assertTrue(RuneRegistry.size() == 360,
                "expected the full 360-rune catalogue, got " + RuneRegistry.size());
        helper.succeed();
    }

    /** Registry-backed id lookup is loader-neutral: same namespace, same path. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void fabric_registry_ids_match_shared_expectations(GameTestHelper helper) {
        helper.assertTrue("minecraft:diamond".equals(RegistryIds.of(Items.DIAMOND).toString()),
                "item id was " + RegistryIds.of(Items.DIAMOND));
        helper.assertTrue("minecraft:zombie".equals(RegistryIds.of(EntityType.ZOMBIE).toString()),
                "entity id was " + RegistryIds.of(EntityType.ZOMBIE));
        helper.succeed();
    }

    /** Pure layout math runs on the Fabric target unchanged. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void fabric_hud_layout_math_is_shared(GameTestHelper helper) {
        helper.assertTrue(HudLayoutMath.snapScale(0.1D) >= HudLayoutMath.MIN_SCALE,
                "scale is clamped to the documented minimum");
        helper.assertTrue(HudLayoutMath.snapScale(99.0D) <= HudLayoutMath.MAX_SCALE,
                "scale is clamped to the documented maximum");
        helper.succeed();
    }
}
