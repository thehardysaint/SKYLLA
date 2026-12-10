"""Port the Forge-harness GameTests to Fabric's harness.

The suite is Forge-flavoured in exactly five imports, all of which are about *how a test delivers a
damage/kill event*. The tests themselves exercise shared code and vanilla entities. So the port is a
mechanical rewrite of the harness plumbing, which is what this script does -- keeping the two suites in
lockstep is then a rerun, not a hand-merge.

Tests that post a Forge event object are NOT rewritten. Their assertions are about a mutated damage
amount, and Fabric's pre-damage callback passes that amount by value; pretending they pass would be a
fabricated green. They stay Forge-only until the Fabric hook can rewrite the amount, and are listed by
name in the summary so the gap is countable.
"""
from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "src/test/java/com/hardysaint/skylla/gametest/SkyllaGameTests.java"
TARGET = ROOT / "src/fabric/java/com/hardysaint/skylla/gametest/SkyllaFabricGameTests.java"

FORGE_ONLY_MARKERS = ("MinecraftForge", "LivingDamageEvent", "PlayerEvent")


def main() -> int:
    src = SOURCE.read_text(encoding="utf-8")

    # Split the class body into test methods so each one can be classified and rewritten on its own.
    chunks = re.split(r"(?=@GameTest)", src)
    header, tests = chunks[0], chunks[1:]

    ported: list[str] = []
    skipped: list[str] = []
    body_parts: list[str] = []
    for chunk in tests:
        match = re.search(r"public (?:static )?void (\w+)\(final GameTestHelper helper\)", chunk)
        if match is None:
            continue
        name = match.group(1)
        if any(marker in chunk for marker in FORGE_ONLY_MARKERS):
            skipped.append(name)
            continue
        ported.append(name)
        body_parts.append(chunk)

    # Assemble: keep every shared import the ported code uses, drop Forge's, add Fabric's harness.
    imports = []
    for line in re.findall(r"^import .*;$", header, re.M):
        if "net.minecraftforge" in line or line.endswith("event.CombatEventHandler;"):
            continue
        imports.append(line)
    if "import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;" not in imports:
        imports.append("import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;")

    # The class-level constants (TEMPLATE, EPS) are referenced throughout the test bodies.
    fields = """    private static final float EPS = 1.0E-4F;
    private static final String TEMPLATE = EMPTY_STRUCTURE;

"""

    private_helpers = re.search(
        r"(    private static ServerPlayer newServerPlayer.*?)\n\n    @GameTest", src, re.S)
    helpers = private_helpers.group(1) if private_helpers else ""

    # Loader transport names differ by design; the assertions use the shared constant instead.
    body = "".join(body_parts).replace("com.hardysaint.skylla.network.SkyllaNetwork.PROTOCOL_VERSION",
                                       "com.hardysaint.skylla.network.ProtocolVersion.CURRENT")
    # The class's own name appears when a test loads a resource through its own classloader.
    body = body.replace("SkyllaGameTests.class", "SkyllaFabricGameTests.class")
    # Forge's registry is the registry; Fabric reads the same content from BuiltInRegistries.
    body = body.replace("net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES",
                        "net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE")
    body = body.rstrip()
    if body.endswith("}"):
        body = body[:-1].rstrip()  # the source class brace; the template closes the generated class
    body = body.replace("@GameTest(template = TEMPLATE)", "@GameTest(template = EMPTY_STRUCTURE)")
    body = body.replace("public static void ", "public void ")
    body = body.replace("(final GameTestHelper helper)", "(GameTestHelper helper)")
    helpers = helpers.replace("(final GameTestHelper helper)", "(GameTestHelper helper)")
    helpers = helpers.replace("(final ServerPlayer player)", "(ServerPlayer player)")

    text = f'''package com.hardysaint.skylla.gametest;

{chr(10).join(sorted(set(imports)))}

/**
 * The shared gameplay suite, running on Fabric's GameTest harness.
 *
 * <p><b>Generated:</b> {len(ported)} of the {len(ported) + len(skipped)} tests in
 * {{@code SkyllaGameTests}} are carried over verbatim by {{@code tools/port_gametests.py}}. The remaining
 * {{len(skipped)}} post a Forge event object and assert on a mutated damage amount; Fabric's pre-damage
 * callback passes that amount by value, so they stay on the Forge target rather than be turned into tests
 * that cannot fail. Rerun the generator after changing the Forge suite.</p>
 *
 * <p>These assert shared behaviour: config, rune catalogue, economy, profiles, discovery, tree and HUD
 * math. They are the same assertions the Forge job runs, which is the point -- two loaders disagreeing is
 * a bug in one of them.</p>
 */
public final class SkyllaFabricGameTests implements FabricGameTest {{

{fields}{helpers}

{body}}}
'''
    TARGET.write_text(text, encoding="utf-8")
    print(f"ported {len(ported)}, left on Forge {len(skipped)}: {', '.join(sorted(skipped))}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
