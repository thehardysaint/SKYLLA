"""Fast local static checks that require no JDK or network access:
- JSON resource syntax
- Java package/directory alignment
- Internal com.hardysaint.skylla import resolution
- No client-only Minecraft/Forge imports in common code
"""
from __future__ import annotations

import json
import pathlib
import re
import struct
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import loader_layout
from loader_layout import LOADERS, SHARED_JAVA, all_java_files, shared_java_files

PACKAGE_RE = re.compile(r"^package\s+([\w.]+);", re.M)
IMPORT_RE = re.compile(r"^import\s+([\w.]+);", re.M)
CLIENT_PREFIXES = ("net.minecraft.client.", "net.minecraftforge.client.", "org.lwjgl.")
TRANSLATABLE_RE = re.compile(r'Component\.translatable\(\s*"([\w.]+)"')
LANG_LITERAL_RE = re.compile(
    r'"((?:message|gui|state|rarity|key|screen|rune_category|chest|item)\.skylla\.[\w.]*[\w])"'
)
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


def _png_size(path: pathlib.Path) -> tuple[int, int] | None:
    data = path.read_bytes()
    if len(data) < 24 or not data.startswith(PNG_SIGNATURE) or data[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", data[16:24])


def _translatable_calls(text: str):
    """Yields (literal_key, argument_count) for Component.translatable("key", ...) calls."""
    pattern = re.compile(r'Component\.translatable\(\s*"([\w.]+)"')
    for match in pattern.finditer(text):
        key = match.group(1)
        i = match.end()
        while i < len(text) and text[i].isspace():
            i += 1
        if i >= len(text) or text[i] == ")":
            yield key, 0
            continue
        if text[i] != ",":
            continue
        i += 1
        depth = 0
        count = 1
        in_string = False
        while i < len(text):
            ch = text[i]
            if in_string:
                if ch == "\\":
                    i += 2
                    continue
                if ch == '"':
                    in_string = False
            elif ch == '"':
                in_string = True
            elif ch in "([{":
                depth += 1
            elif ch in ")]}":
                if depth == 0:
                    break
                depth -= 1
            elif ch == "," and depth == 0:
                count += 1
            i += 1
        yield key, count


def main() -> int:
    errors: list[str] = []

    for path in pathlib.Path("src").rglob("*.json"):
        try:
            json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:
            errors.append(f"{path}: invalid JSON: {exc}")

    for path in pathlib.Path("src/main/resources").rglob("*.png"):
        size = _png_size(path)
        if size is None or size[0] <= 0 or size[1] <= 0:
            errors.append(f"{path}: corrupt or empty PNG header")

    main_root = SHARED_JAVA
    internal: set[str] = set()
    source_roots = ["src/main/java", "src/test/java"] + [f"src/{name}/java" for name in LOADERS]
    for base in source_roots:
        root = pathlib.Path(base)
        if not root.exists():
            continue
        for path in root.rglob("*.java"):
            text = path.read_text(encoding="utf-8")
            match = PACKAGE_RE.search(text)
            if not match:
                errors.append(f"{path}: missing package declaration")
                continue
            pkg = match.group(1)
            if path.parent.relative_to(root) != pathlib.Path(*pkg.split(".")):
                errors.append(f"{path}: directory does not match package {pkg}")
            internal.add(f"{pkg}.{path.stem}")

            if "client" not in pkg.split("."):
                for imp in IMPORT_RE.findall(text):
                    if imp.startswith(CLIENT_PREFIXES):
                        errors.append(f"{path}: client-only import {imp} in non-client package")

            for imp in IMPORT_RE.findall(text):
                if imp.startswith("com.hardysaint.skylla.") and imp not in internal:
                    # Defer resolution until all files are indexed.
                    pass

    for base in source_roots:
        for path in pathlib.Path(base).rglob("*.java"):
            for imp in IMPORT_RE.findall(path.read_text(encoding="utf-8")):
                if imp.startswith("com.hardysaint.skylla.") and imp not in internal:
                    errors.append(f"{path}: unresolved internal import {imp}")

    # v0.3.2: the jar must load on every 1.20.1 Forge build (47.x). Guard the declaration and the build
    # toolchain together, so a future bump cannot silently narrow the supported range again.
    props_path = pathlib.Path("gradle.properties")
    if props_path.exists():
        props = {}
        for raw in props_path.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if line and not line.startswith("#") and "=" in line:
                key, _, value = line.partition("=")
                props[key.strip()] = value.strip()
        declared = props.get("forge_version_range", "")
        if declared != "[47,)":
            errors.append(
                f"gradle.properties: forge_version_range must be [47,) so every 1.20.1 Forge build loads "
                f"the jar, found {declared!r}")
        toolchain = props.get("forge_version", "")
        if not toolchain.startswith("47."):
            errors.append(f"gradle.properties: forge_version must stay on the 47.x line for 1.20.1, got {toolchain!r}")
        # Second loader target: NeoForge's 1.20.1 line stopped at 47.1.106, so the NeoForge jar must be
        # built against exactly that and its declared range must be capped where NeoForge stopped.
        neoforge = props.get("neoforge_version", "")
        if neoforge != "47.1.106":
            errors.append(
                "gradle.properties: neoforge_version must be 47.1.106 — the last NeoForge build for 1.20.1; "
                f"a newer value cannot be tested against a real NeoForge server, found {neoforge!r}")
        # Both Forge targets promise a line of loader builds, not the single build they were compiled
        # on: the Forge range is open at the top, and so is the NeoForge range (47.1.106 is the last
        # NeoForge 1.20.1 build, so pinning it would reject nothing and promise less for no reason).
        # The NeoForge floor is 47.1.60, not 47.1.0: every build up to 47.1.59 ships FancyModLoader 47.1.41,
        # which crashes on "Duplicate key ...loader-47.1.41.jar" with zero mods installed (CI-proven), so
        # declaring 47.1 would promise builds that cannot start at all.
        if props.get("forge_version_range") != "[47,)":
            errors.append(
                "gradle.properties: forge_version_range must be [47,) so every Forge 1.20.1 build loads the "
                f"jar, found {props.get('forge_version_range')!r}")
        if props.get("neoforge_version_range") != "[47.1.60,)":
            errors.append(
                "gradle.properties: neoforge_version_range must be [47.1.60,) — every NeoForge 1.20.1 build "
                "from the first one that boots (47.1.60; 47.1.0-47.1.59 ship broken FML 47.1.41), found "
                f"{props.get('neoforge_version_range')!r}")
        build_gradle = pathlib.Path("build.gradle")
        if build_gradle.exists():
            bg = build_gradle.read_text(encoding="utf-8")
            # Parse the actual assignment rather than looking for the string, otherwise a hardcoded
            # range still passes because the text merely contains it elsewhere.
            # The interpolation line, whichever side of the ternary comes first.
            forge_range_line = next(
                (line for line in bg.splitlines() if line.strip().startswith("forge_version_range")), "")
            if "project.neoforge_version_range" not in forge_range_line:
                errors.append(
                    "build.gradle: forge_version_range must interpolate project.neoforge_version_range for "
                    "the NeoForge target, so the promise lives in gradle.properties")
            if "[47.1,47.2)" in forge_range_line:
                errors.append(
                    "build.gradle: the neoforge target still declares the old capped range [47.1,47.2); "
                    "47.1.106 is the build, 47.1 is the line")
            if "project.forge_version_range" not in bg:
                errors.append(
                    "build.gradle: the forge target must use project.forge_version_range so the whole-line "
                    "promise stays in gradle.properties")
            if "net.neoforged:forge:" not in bg:
                errors.append("build.gradle: missing the net.neoforged:forge dependency for the NeoForge target")
            if "-Ploader=neoforge" not in bg:
                errors.append("build.gradle: the NeoForge target must be selectable with -Ploader=neoforge")
        # Fabric declares a loader floor, never the build CI happens to use: pinning 0.16.14 would tell
        # every 0.15.x or 0.16.x user that the mod needs a loader they already exceed.
        fabric_min = props.get("fabric_loader_min_version", "")
        if fabric_min != "0.15.6":
            errors.append(
                "gradle.properties: fabric_loader_min_version must be 0.15.6 — the floor Fabric API 0.92.3 "
                f"itself requires, found {fabric_min!r}")
        if props.get("fabric_loader_version") == fabric_min:
            errors.append(
                "gradle.properties: fabric_loader_version is the CI toolchain; keep it above the declared "
                "fabric_loader_min_version")
        mod_json = pathlib.Path("src/fabric/resources/fabric.mod.json")
        if mod_json.exists():
            fj = mod_json.read_text(encoding="utf-8")
            if ">=" + "${fabric_loader_version}" in fj:
                errors.append(
                    "src/fabric/resources/fabric.mod.json: the loader dependency must use "
                    "${fabric_loader_min_version}, not the pinned build")
            if "${fabric_loader_min_version}" not in fj:
                errors.append(
                    "src/fabric/resources/fabric.mod.json: missing the ${fabric_loader_min_version} floor")
        errors.extend(_check_fabric_entrypoints())
        if props.get("minecraft_version_range") != "[1.20.1,1.21)":
            errors.append(
                "gradle.properties: minecraft_version_range must be [1.20.1,1.21); nothing is tested on other "
                f"Minecraft versions, found {props.get('minecraft_version_range')!r}")
    mods_toml = pathlib.Path("src/main/resources/META-INF/mods.toml")
    if mods_toml.exists() and "${forge_version_range}" not in mods_toml.read_text(encoding="utf-8"):
        errors.append("mods.toml: forge dependency must use ${forge_version_range} (do not hardcode a build)")

    # Both loader jars must be built and boot-tested by CI, or the release would ship an unverified file.
    build_wf = pathlib.Path(".github/workflows/build.yml")
    if build_wf.exists():
        wf_text = build_wf.read_text(encoding="utf-8")
        if "-Ploader=neoforge" not in wf_text:
            errors.append(".github/workflows/build.yml: no CI job builds the NeoForge jar (-Ploader=neoforge)")
    release_wf = pathlib.Path(".github/workflows/release.yml")
    build_gradle_path = pathlib.Path("build.gradle")
    if build_gradle_path.exists():
        bg_text = build_gradle_path.read_text(encoding="utf-8")
        if "checkClientEntrypoints" not in bg_text:
            errors.append(
                "build.gradle: the checkClientEntrypoints task is gone — that is the only job that "
                "instantiates the Fabric *client* entrypoint, and its absence is what shipped the 0.3.6 "
                "launch crash")
        if "EntrypointProbe" not in bg_text:
            errors.append("build.gradle: checkClientEntrypoints no longer points at EntrypointProbe")
        build_wf_path = pathlib.Path(".github/workflows/build.yml")
        wf = build_wf_path.read_text(encoding="utf-8") if build_wf_path.exists() else ""
        if "checkClientEntrypoints" not in wf:
            errors.append(
                ".github/workflows/build.yml: no job runs checkClientEntrypoints; the Fabric client entrypoint "
                "is then never constructed in CI")
    if release_wf.exists():
        rel_text = release_wf.read_text(encoding="utf-8")
        for loader_name in ("forge", "neoforge"):
            if f"verify_release_jar.py" not in rel_text or loader_name not in rel_text:
                errors.append(
                    f".github/workflows/release.yml: the {loader_name} jar is not verified/staged at release time")

    lang_path = pathlib.Path("src/main/resources/assets/skylla/lang/en_us.json")
    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        for path in SHARED_JAVA.rglob("*.java"):
            text = path.read_text(encoding="utf-8")
            keys = set(TRANSLATABLE_RE.findall(text)) | set(LANG_LITERAL_RE.findall(text))
            for key in sorted(keys):
                if key not in lang:
                    errors.append(f"{path}: missing en_us.json translation key '{key}'")

    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        for path in SHARED_JAVA.rglob("*.java"):
            text = path.read_text(encoding="utf-8")
            for key, arg_count in _translatable_calls(text):
                template = lang.get(key)
                if template is None:
                    continue
                expected = len(re.findall(r"%\d*\$?[sd]", template))
                if arg_count != expected:
                    errors.append(
                        f"{path}: {key} passes {arg_count} arg(s) but en_us.json expects {expected}"
                    )

    # v0.3.0: built-in rune IDs come from RuneCatalog's 36 families x 7 levels (level I = base ID,
    # levels II..VII = <base>_2..<base>_7), plus any literal IDs still declared in SkyllaRunes.
    families_defined: set[str] = set()
    catalog_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java")
    if catalog_src.exists():
        families_defined = set(re.findall(
            r'register\("([\w/]+)"\s*,\s*RuneCategories\.', catalog_src.read_text(encoding="utf-8")
        ))
        if len(families_defined) != 36:
            errors.append(f"RuneCatalog: expected 36 built-in rune families, found {len(families_defined)}")
    runes_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/SkyllaRunes.java")
    runes_defined: set[str] = set()
    for fam in families_defined:
        runes_defined.add(fam)
        for lvl in range(2, 11):
            runes_defined.add(f"{fam}_{lvl}")
    if runes_src.exists():
        runes_defined |= set(re.findall(r'Skylla\.id\("([\w/]+)"\)', runes_src.read_text(encoding="utf-8")))
    if len(runes_defined) != 360:
        errors.append(f"Catalog expansion: expected 360 built-in runes (36 families x I-X), found {len(runes_defined)}")

    # v0.3.1 enum breadth: 11 rarities (through Ascendant/Sovereign/Eternal), 36 mechanics, 12 categories.
    enum_expect = {
        "src/main/java/com/hardysaint/skylla/rune/RuneRarity.java":
            (11, ["RELIC", "TRANSCENDENT", "ASCENDANT", "SOVEREIGN", "ETERNAL"]),
        "src/main/java/com/hardysaint/skylla/rune/RuneMechanic.java": (36, ["TEMPO", "REWIND", "ECLIPSE", "SPRINGTIDE"]),
        "src/main/java/com/hardysaint/skylla/rune/RuneCategories.java": (12, ["EMBER", "CHRONOS", "VOID", "TIDE"]),
    }
    for rel, (exp_count, must_have) in enum_expect.items():
        ep = pathlib.Path(rel)
        if ep.is_file():
            etext = ep.read_text(encoding="utf-8")
            if "RuneCategories" in rel:
                found_ids = re.findall(r'Skylla\.id\("([\w/]+)"\)', etext)
                if len(set(found_ids)) != exp_count:
                    errors.append(f"{rel}: expected {exp_count} categories, found {len(set(found_ids))}")
                for req in must_have:
                    if f'"{req.lower()}"' not in etext:
                        errors.append(f"{rel}: missing category {req}")
            else:
                enum_open = etext.index("{", etext.index("public enum")) + 1
                head = etext[enum_open:].split(";", 1)[0] + ";"
                consts = re.findall(r"^\s*([A-Z][A-Z0-9_]*)\s*(?:\([^)]*\))?\s*[,;]", head, re.M)
                if len(consts) != exp_count:
                    errors.append(f"{rel}: expected {exp_count} constants, found {len(consts)}")
                for req in must_have:
                    if req not in consts:
                        errors.append(f"{rel}: missing enum constant {req}")

    # v0.3.0 compile-regression guard: `final int level` / `(int level` + `instanceof ServerLevel level`
    # in the same method body is a hard javac duplicate-variable error (hit in RuneProcService & FX).
    for path in main_root.rglob("*.java"):
        text_nc = re.sub(r"/\*.*?\*/|//[^\n]*", "", path.read_text(encoding="utf-8"), flags=re.S)
        for mm in re.finditer(r"\(([^)]*)\)\s*(?:throws [\w.,\s]+)?\{", text_nc):
            params = mm.group(1)
            if not re.search(r"\bint\s+(\w+)\s*(?:,|$)", params):
                continue
            for int_var in re.findall(r"\bint\s+(\w+)\s*(?:,|$)", params):
                depth, j = 1, mm.end()
                while j < len(text_nc) and depth > 0:
                    if text_nc[j] == "{": depth += 1
                    elif text_nc[j] == "}": depth -= 1
                    j += 1
                body = text_nc[mm.end():j - 1]
                if re.search(rf"\binstanceof\s+\w+\s+{re.escape(int_var)}\b", body):
                    errors.append(f"{path}: int parameter '{int_var}' shadowed by instanceof pattern variable")

    # Data-driven completeness: every built-in rune, family, category, and chest tier must have all of its
    # dynamically constructed translation keys and texture assets present.
    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        for fam in sorted(families_defined):
            for key in (f"rune_family.skylla.{fam}", f"message.skylla.proc.{fam}"):
                if key not in lang or not str(lang[key]).strip():
                    errors.append(f"RuneCatalog: missing dynamic lang key '{key}'")
        for rune_id in sorted(runes_defined):
            for suffix in ("", ".desc", ".lore", ".hint"):
                key = f"rune.skylla.{rune_id}{suffix}"
                if key not in lang or not str(lang[key]).strip():
                    errors.append(f"SkyllaRunes: missing dynamic lang key '{key}'")
            icon = pathlib.Path(f"src/main/resources/assets/skylla/textures/gui/runes/{rune_id}.png")
            if not icon.is_file():
                errors.append(f"SkyllaRunes: missing icon {icon}")
            elif _png_size(icon) != (32, 32):
                errors.append(f"SkyllaRunes: rune icon {icon} must be 32x32, got {_png_size(icon)}")

        cats_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java")
        if cats_src.exists():
            for cat_id in sorted(set(re.findall(r'Skylla\.id\("([\w/]+)"\)', cats_src.read_text(encoding="utf-8")))):
                for suffix in ("", ".desc"):
                    key = f"rune_category.skylla.{cat_id}{suffix}"
                    if key not in lang:
                        errors.append(f"RuneCategories: missing dynamic lang key '{key}'")
                emblem = pathlib.Path(f"src/main/resources/assets/skylla/textures/gui/categories/{cat_id}.png")
                if not emblem.is_file():
                    errors.append(f"RuneCategories: missing category emblem {emblem}")
                elif _png_size(emblem) != (32, 32):
                    errors.append(f"RuneCategories: emblem {emblem} must be 32x32, got {_png_size(emblem)}")

        chest_dir = pathlib.Path("src/main/resources/data/skylla/skylla/chests")
        if chest_dir.exists():
            for chest_json in sorted(chest_dir.glob("*.json")):
                tier_id = chest_json.stem
                for suffix in ("", ".desc"):
                    key = f"chest.skylla.{tier_id}{suffix}"
                    if key not in lang:
                        errors.append(f"{chest_json}: missing dynamic lang key '{key}'")
                icon = pathlib.Path(f"src/main/resources/assets/skylla/textures/gui/chests/{tier_id}.png")
                if not icon.is_file():
                    errors.append(f"{chest_json}: missing chest icon {icon}")
                elif _png_size(icon) != (32, 32):
                    errors.append(f"{chest_json}: chest icon {icon} must be 32x32, got {_png_size(icon)}")
                data = json.loads(chest_json.read_text(encoding="utf-8"))
                for ref in data.get("runes", {}):
                    if ref.startswith("skylla:") and ref.split(":", 1)[1] not in runes_defined:
                        errors.append(f"{chest_json}: references unregistered built-in rune {ref}")

    # BUG 3 regression guard: client UI/HUD must never read local SkyllaConfig (dedicated-server desync).
    # v0.2.1: ZERO client classes may reference SkyllaConfig — unsynced fallbacks use AbilityTuning.defaults().
    for path in pathlib.Path("src/main/java/com/hardysaint/skylla/client").rglob("*.java"):
        text = path.read_text(encoding="utf-8")
        if "SkyllaConfig" in text:
            errors.append(
                f"{path}: client code must use economy.displayTuning()/requireActivation(), not SkyllaConfig"
            )

    # Registered items: model JSON, layer0 texture, base lang key, and sale-blacklist protection.
    # Item registration lives in the loader root now (shared SkyllaItems only builds the item), and the
    # config that owns the sell blacklist lives there too, because config is inherently loader-specific.
    items_src = next(iter(sorted(pathlib.Path(".").glob("src/*/java/com/hardysaint/skylla/item/*ItemRegistration.java"))), None)
    if items_src is not None and items_src.exists() and lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        cfg_src = next(iter(sorted(pathlib.Path(".").glob("src/*/java/com/hardysaint/skylla/config/SkyllaConfig.java")))).read_text(encoding="utf-8")
        for item_id in sorted(set(re.findall(r'ITEMS\.register\("([\w/]+)"', items_src.read_text(encoding="utf-8")))):
            key = f"item.skylla.{item_id}"
            if key not in lang:
                errors.append(f"SkyllaItems: missing lang key '{key}'")
            model_path = pathlib.Path(f"src/main/resources/assets/skylla/models/item/{item_id}.json")
            if not model_path.is_file():
                errors.append(f"SkyllaItems: missing item model {model_path}")
            else:
                model = json.loads(model_path.read_text(encoding="utf-8"))
                layer0 = model.get("textures", {}).get("layer0", "")
                if layer0.startswith("skylla:"):
                    tex = pathlib.Path(f"src/main/resources/assets/skylla/textures/{layer0.split(':', 1)[1]}.png")
                    if not tex.is_file():
                        errors.append(f"{model_path}: missing layer0 texture {tex}")
            if f'"skylla:{item_id}"' not in cfg_src:
                errors.append(f"SkyllaConfig: 'skylla:{item_id}' must be in the default sell blacklist")

    # Global loot modifier manifest entries must resolve to serializer JSONs.
    glm_manifest = pathlib.Path("src/main/resources/data/forge/loot_modifiers/global_loot_modifiers.json")
    if glm_manifest.exists():
        manifest = json.loads(glm_manifest.read_text(encoding="utf-8"))
        for entry in manifest.get("entries", []):
            if entry.startswith("skylla:"):
                glm_file = pathlib.Path(f"src/main/resources/data/skylla/loot_modifiers/{entry.split(':', 1)[1]}.json")
                if not glm_file.is_file():
                    errors.append(f"{glm_manifest}: missing loot modifier JSON {glm_file}")

    # Datapack world-loot rules: valid chance range, positive weights, known runes, chest table IDs.
    loot_dir = pathlib.Path("src/main/resources/data/skylla/skylla/loot")
    if loot_dir.exists():
        for rule_path in sorted(loot_dir.glob("*.json")):
            data = json.loads(rule_path.read_text(encoding="utf-8"))
            chance = data.get("chance_percent", 10.0)
            if not isinstance(chance, (int, float)) or not (0.0 <= chance <= 100.0):
                errors.append(f"{rule_path}: chance_percent {chance} out of [0, 100]")
            weights = data.get("runes", {})
            if not weights or not any(isinstance(w, int) and w > 0 for w in weights.values()):
                errors.append(f"{rule_path}: requires at least one positive rune weight")
            for ref, w in weights.items():
                if not isinstance(w, int) or w < 0:
                    errors.append(f"{rule_path}: negative/non-int weight for {ref}")
                if ref.startswith("skylla:") and ref.split(":", 1)[1] not in runes_defined:
                    errors.append(f"{rule_path}: references unregistered built-in rune {ref}")
            tables = list(data.get("loot_tables", []))
            if "loot_table" in data:
                tables.append(data["loot_table"])
            if not tables and not data.get("loot_table_prefix"):
                errors.append(f"{rule_path}: requires loot_tables or loot_table_prefix")
            for table in tables:
                if not re.fullmatch(r"[a-z0-9_.-]+:chests/[a-z0-9_/.-]+", table):
                    errors.append(f"{rule_path}: loot table '{table}' is not a valid <ns>:chests/<path> ID")

    # v0.2.0: constellation skill-tree & category emblem sprites exist with exact PNG IHDR dimensions.
    expected_sprites = {
        "textures/gui/tree/soft_glow.png": (64, 64),
        "textures/gui/tree/oct_ring.png": (64, 64),
        "textures/gui/tree/oct_disc.png": (64, 64),
        "textures/gui/tree/sparkle.png": (16, 16),
        "textures/gui/tree/nexus_sigil.png": (64, 64),
        "textures/gui/tree/nebula_veil.png": (256, 256),
        "textures/gui/tree/star_dust.png": (32, 32),
        "textures/gui/tree/halo_rune.png": (256, 256),
        "textures/gui/tree/corona_spikes.png": (128, 128),
        "textures/gui/tree/corona_relic.png": (128, 128),
        "textures/gui/tree/corona_transcendent.png": (128, 128),
        "textures/gui/tree/corona_apex.png": (128, 128),
        "textures/gui/tree/ring_keystone.png": (64, 64),
        "textures/gui/tree/rune_reticle.png": (64, 64),
        "textures/gui/tree/vignette.png": (128, 128),
        "textures/gui/runes_atlas.png": (576, 864),
        "textures/gui/categories/vitality.png": (32, 32),
        "textures/gui/categories/soul.png": (32, 32),
        "textures/gui/categories/fury.png": (32, 32),
        "textures/gui/categories/bulwark.png": (32, 32),
        "textures/gui/categories/storm.png": (32, 32),
        "textures/gui/categories/venom.png": (32, 32),
        "textures/gui/categories/gale.png": (32, 32),
        "textures/gui/categories/astral.png": (32, 32),
        "textures/gui/categories/ember.png": (32, 32),
        "textures/gui/categories/chronos.png": (32, 32),
        "textures/gui/categories/void.png": (32, 32),
        "textures/gui/categories/tide.png": (32, 32),
        "meta/skylla_logo.png": (256, 256),
        "meta/pack.png": (256, 256),
    }
    for rel, (exp_w, exp_h) in expected_sprites.items():
        base_dir = "src/main/resources" if rel.startswith("meta/") else "src/main/resources/assets/skylla"
        sprite = pathlib.Path(f"{base_dir}/{rel.removeprefix('meta/')}")
        if not sprite.is_file():
            errors.append(f"v0.2.0 UI: missing sprite {sprite} (run tools/generate_tree_textures.py)")
            continue
        raw = sprite.read_bytes()
        if len(raw) < 33 or raw[:8] != b"\x89PNG\r\n\x1a\n" or raw[12:16] != b"IHDR":
            errors.append(f"{sprite}: invalid PNG header")
            continue
        w, h = struct.unpack(">II", raw[16:24])
        if (w, h) != (exp_w, exp_h):
            errors.append(f"{sprite}: expected {exp_w}x{exp_h}, got {w}x{h}")

    # Datapack discovery rules: valid chances and registered rune targets.
    discovery_dir = pathlib.Path("src/main/resources/data/skylla/skylla/discovery")
    if discovery_dir.exists():
        for rule_path in sorted(discovery_dir.glob("*.json")):
            data = json.loads(rule_path.read_text(encoding="utf-8"))
            source = data.get("source")
            rune = data.get("rune", "")
            if rune.startswith("skylla:") and rune.split(":", 1)[1] not in runes_defined:
                errors.append(f"{rule_path}: references unregistered built-in rune {rune}")
            chance = data.get("chance_percent", 100.0)
            if not isinstance(chance, (int, float)) or not (0.0 <= chance <= 100.0):
                errors.append(f"{rule_path}: chance_percent {chance} out of [0, 100]")
            if source == "entity_kill":
                if not data.get("entities") and not data.get("entity_tag"):
                    errors.append(f"{rule_path}: entity_kill rule requires entities or entity_tag")
            elif source == "advancement":
                if not re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_/.-]+", data.get("advancement", "")):
                    errors.append(f"{rule_path}: invalid advancement ID {data.get('advancement')!r}")
            else:
                errors.append(f"{rule_path}: unknown discovery source {source!r}")

    # Pure math/layout/catalog modules must stay free of client-only imports so GameTests run headlessly.
    # v0.2.2: single-bind rune icon atlas index must cover every rune (incl. unknown), category & chest,
    # match the PNG dimensions, and fit inside the 16x9 padded grid.
    atlas_index = pathlib.Path("src/main/resources/assets/skylla/textures/gui/runes_atlas.index")
    atlas_png = pathlib.Path("src/main/resources/assets/skylla/textures/gui/runes_atlas.png")
    if atlas_index.is_file() and atlas_png.is_file():
        header: dict[str, int] = {}
        ids: list[str] = []
        for line in atlas_index.read_text(encoding="utf-8").splitlines():
            s = line.strip()
            if not s:
                continue
            if s.startswith("#"):
                for tok in s[1:].split():
                    if "=" in tok:
                        k, v = tok.split("=", 1)
                        header[k] = int(v)
            else:
                ids.append(s)
        if len(ids) != len(set(ids)):
            errors.append("runes_atlas.index: duplicate texture IDs")
        png_wh = _png_size(atlas_png)
        if png_wh != (header.get("width"), header.get("height")):
            errors.append(f"runes_atlas: PNG {png_wh} != index header {header.get('width')}x{header.get('height')}")
        cell = header.get("cell", 36)
        cols, rows = header.get("width", 0) // cell, header.get("height", 0) // cell
        if len(ids) > cols * rows:
            errors.append(f"runes_atlas.index: {len(ids)} slots exceed {cols}x{rows} grid")
        cats_defined = set(re.findall(
            r'Skylla\.id\("([\w/]+)"\)',
            pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java").read_text(encoding="utf-8"),
        ))
        chests_defined = {p.stem for p in pathlib.Path("src/main/resources/data/skylla/skylla/chests").glob("*.json")}
        required_atlas = (
            {f"skylla:textures/gui/runes/{r}.png" for r in runes_defined}
            | {"skylla:textures/gui/runes/rune_unknown.png"}
            | {f"skylla:textures/gui/categories/{c}.png" for c in cats_defined}
            | {f"skylla:textures/gui/chests/{t}.png" for t in chests_defined}
        )
        missing = required_atlas - set(ids)
        if missing:
            errors.append(f"runes_atlas.index: missing {sorted(missing)[:5]} ({len(missing)} total)")
        for tex_id in ids:
            if tex_id.startswith("skylla:textures/gui/"):
                rel = tex_id.split(":", 1)[1]
                if not pathlib.Path(f"src/main/resources/assets/skylla/{rel}").is_file():
                    errors.append(f"runes_atlas.index: missing individual texture {rel}")

    pure_math_files = [
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/HudLayoutMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/HudStatusMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/ScissorMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/UiAnimMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/RuneAtlasMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/RuneLiveStatus.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/ClientRuneStatusCache.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/AscensionPreview.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/client/LoadoutPreview.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneFamily.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneLevelSpec.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneTierCurve.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneMechanic.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneLoadout.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneRarity.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/LoadoutPreset.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/LoadoutMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/ascension/AscensionMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/ascension/AscensionRules.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/ability/RuneMath.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/rune/ability/RuneGaugeMath.java"),
        *sorted(pathlib.Path("src/main/java/com/hardysaint/skylla/rune/tree").glob("*.java")),
        pathlib.Path("src/main/java/com/hardysaint/skylla/economy/CoinFormat.java"),
        pathlib.Path("src/main/java/com/hardysaint/skylla/economy/SellConfirmationPolicy.java"),
    ]
    for pure in pure_math_files:
        if not pure.is_file():
            errors.append(f"v0.2.0 UI: missing pure-math class {pure}")
            continue
        for imp in re.findall(r"^import\s+([\w.]+);", pure.read_text(encoding="utf-8"), re.MULTILINE):
            if imp.startswith(CLIENT_PREFIXES):
                errors.append(f"{pure}: pure-math module must not import client-only {imp}")

    # v0.2.5: GL scissor must go through ONE balanced GuiDraw.withScissor choke point. Nested scopes pop
    # once via disableScissor(); re-pushing a parent in finally leaked GL scissor onto world clear/render.
    gui_root = pathlib.Path("src/main/java/com/hardysaint/skylla/client")
    for jf in sorted(gui_root.rglob("*.java")):
        src = jf.read_text(encoding="utf-8")
        src_no_comments = re.sub(r"/\*.*?\*/|//[^\n]*", "", src, flags=re.S)
        enables = len(re.findall(r"\.\s*enableScissor\s*\(", src_no_comments))
        disables = len(re.findall(r"\.\s*disableScissor\s*\(", src_no_comments))
        if jf.name != "GuiDraw.java" and (enables or disables):
            errors.append(f"{jf}: raw enableScissor/disableScissor forbidden outside GuiDraw.withScissor")
        if jf.name == "GuiDraw.java":
            if enables != 1:
                errors.append(f"{jf}: expected exactly 1 enableScissor call (in withScissor), found {enables}")
            for fin in re.findall(r"\bfinally\s*\{([^{}]*(?:\{[^{}]*\}[^{}]*)*)\}", src_no_comments, flags=re.S):
                if re.search(r"\.\s*enableScissor\s*\(", fin):
                    errors.append(f"{jf}: never re-push enableScissor inside finally (pop only)")

    # Unique GameTest method names across the test suite, and CI --expected must match the exact count.
    total_tests = 0
    for test_file in pathlib.Path("src/test/java").rglob("*.java"):
        names = re.findall(
            r"@GameTest\([^)]*\)\s*public\s+static\s+void\s+(\w+)\s*\(",
            test_file.read_text(encoding="utf-8"),
        )
        total_tests += len(names)
        seen_names: set[str] = set()
        for name in names:
            if name in seen_names:
                errors.append(f"{test_file}: duplicate @GameTest method '{name}'")
            seen_names.add(name)
    for wf in (pathlib.Path(".github/workflows/build.yml"), pathlib.Path(".github/workflows/release.yml")):
        if wf.is_file():
            m = re.search(r"verify_gametest_log\.py\s+\S+\s+--expected\s+(\d+)", wf.read_text(encoding="utf-8"))
            if not m:
                errors.append(f"{wf}: missing verify_gametest_log.py --expected gate")
            elif total_tests > 0 and int(m.group(1)) != total_tests:
                errors.append(f"{wf}: --expected {m.group(1)} != {total_tests} @GameTest methods")

    # ---------------------------------------------------------------------------------------------
    # Multi-loader layout invariants (see tools/loader_layout.py and docs/FABRIC_PORT.md).
    # ---------------------------------------------------------------------------------------------
    loader_prefixes = (
        "net.minecraftforge.",
        "net.neoforged.",
        "net.fabricmc.",
    )
    for java in shared_java_files():
        text = java.read_text(encoding="utf-8")
        for prefix in loader_prefixes:
            if f"import {prefix}" in text:
                errors.append(
                    f"{loader_layout.rel(java)}: the shared core must not import loader API '{prefix}' — move the file "
                    f"into src/<loader>/java, or it will not compile for the other loaders")

    # Every loader must resolve an entry point and ship metadata inside its own source set, so a jar can
    # never be produced that silently has no @Mod entry point (Fabric would launch and do nothing).
    entry_points = {
        "forge": ("src/forge/java/com/hardysaint/skylla/ForgeEntrypoint.java", "@Mod("),
        "fabric": ("src/fabric/java/com/hardysaint/skylla/SkyllaFabric.java", "implements ModInitializer"),
    }
    for loader, (path_str, marker) in entry_points.items():
        entry = pathlib.Path(path_str)
        if not entry.exists():
            errors.append(f"{loader}: missing entry point {path_str}")
        elif marker not in entry.read_text(encoding="utf-8"):
            errors.append(f"{loader}: {path_str} does not declare {marker}")

    # Forge line compatibility: these helpers only exist in newer 47.x builds (Forge backported them from
    # 1.21). forge_version_range is [47,), so any use in compiled code breaks the 47.0.0 compat job.
    backported_only = (
        ("ResourceLocation.fromNamespaceAndPath(", "PlatformCompat.id("),
        ("ResourceLocation.parse(", "PlatformCompat.parse("),
    )
    for java in sorted(SHARED_JAVA.rglob("*.java")):
        if java.name == "PlatformCompat.java":
            continue
        text = java.read_text(encoding="utf-8")
        for needle, replacement in backported_only:
            if needle in text:
                errors.append(f"{java}: '{needle}' is absent from early 47.x builds; use {replacement}")
    for java in sorted(pathlib.Path("src/test/java").rglob("*.java")):
        text = java.read_text(encoding="utf-8")
        for needle, replacement in backported_only:
            if needle in text:
                errors.append(f"{java}: '{needle}' is absent from early 47.x builds; use {replacement}")

    # Loader source roots are exclusive, not cumulative: a build uses src/main + exactly one loader root
    # (plus src/neoforge as a *delta* on the NeoForge build). A class defined in both src/forge and
    # src/fabric therefore duplicates only if someone copies it into the neoforge delta - but a class in
    # src/main and a loader root, or the same class in forge and the neoforge delta, is always a duplicate.
    def classes_under(root: pathlib.Path) -> dict[str, pathlib.Path]:
        found = {}
        for java in sorted(root.rglob("*.java")):
            found[java.stem] = java
        return found

    shared_classes = classes_under(SHARED_JAVA)
    for loader_dir in ("src/forge/java", "src/fabric/java", "src/neoforge/java"):
        for name, java in classes_under(pathlib.Path(loader_dir)).items():
            if name in shared_classes:
                errors.append(f"{java}: duplicates shared class {shared_classes[name].name} "
                              f"({shared_classes[name]}); loader roots never overlay src/main")
    # The neoforge root is a delta on top of src/forge, so the two must not define the same class.
    forge_classes = classes_under(pathlib.Path("src/forge/java"))
    for name, java in classes_under(pathlib.Path("src/neoforge/java")).items():
        if name in forge_classes:
            errors.append(f"{java}: duplicates src/forge class {forge_classes[name]}; "
                          "src/neoforge is a delta, not a replacement")

    # GameTest counts are asserted by the workflows, and 0.3.5 proved how that goes: bumping the count in
    # build.yml left release.yml asserting the old number, so the tag run failed after every jar had
    # already been built and tested. Count from the sources instead of trusting a hand-edited literal.
    import gametest_counts
    for workflow in (".github/workflows/build.yml", ".github/workflows/release.yml"):
        errors.extend(gametest_counts.check_workflow(pathlib.Path(workflow)))

    # Releases ship jars and a poster, nothing else. A .sha256 was published for 17 releases and removed
    # on request: it is an extra download that reads as mandatory next to the jar people actually need.
    # Keep the pipeline honest about that — the release workflow must not generate one, and no shipped
    # copy may tell people to verify against one.
    release_workflow = pathlib.Path(".github/workflows/release.yml").read_text(encoding="utf-8")
    if re.search(r"^\s*sha256sum\b", release_workflow, re.M):
        errors.append(".github/workflows/release.yml still runs sha256sum; releases ship jars only")
    for copy in sorted(pathlib.Path("releases").glob("v*/release-notes.md")) + sorted(
            pathlib.Path("store").rglob("*.md")):
        text = copy.read_text(encoding="utf-8")
        if ".sha256" in text or "sha256sum" in text:
            errors.append(f"{copy}: mentions a .sha256, which no release publishes any more")

    # Posters live in one place: docs/art/posters/<tag>.png. They used to sit in releases/<tag>/ and be
    # re-uploaded to every GitHub release, which made a 700 KB PNG look like a required download and
    # pushed the changelog below the fold. Keep the folder complete and the release pages text-only.
    release_dirs = [d for d in sorted(pathlib.Path("releases").glob("v*/")) if (d / "release-notes.md").is_file()]
    for release_dir in release_dirs:
        tag = release_dir.name
        if not (pathlib.Path("docs") / "art" / "posters" / f"{tag}.png").is_file():
            errors.append(f"docs/art/posters/{tag}.png: missing — every release keeps its poster here")
        strays = list(release_dir.glob("*.png"))
        if strays:
            errors.append(
                f"{strays[0]}: images do not live in releases/; move it to docs/art/posters/{tag}.png")
        notes = release_dir / "release-notes.md"
        for line in notes.read_text(encoding="utf-8").split("\n"):
            if line.lstrip().startswith("!["):
                errors.append(f"{notes}: embeds an image; release bodies are text, the poster is in docs/art/posters/")
                break
    posters = sorted(p.name for p in (pathlib.Path("docs") / "art" / "posters").glob("*.png")) \
        if (pathlib.Path("docs") / "art" / "posters").is_dir() else []
    released = {f"{d.name}.png" for d in release_dirs}
    for name in posters:
        if name not in released:
            errors.append(f"docs/art/posters/{name}: no matching releases/{name[:-4]}/release-notes.md")

    # The changelog format is not decoration: the store sync parses the heading for the version and
    # date, and the release body is generated from the file. A malformed heading silently ships a
    # store page with no version, so check the shape here instead of discovering it after publishing.
    for notes in sorted(pathlib.Path("releases").glob("v*/release-notes.md")):
        errors.extend(_check_release_notes(notes))
    changelog = pathlib.Path("CHANGELOG.md")
    if not changelog.is_file():
        errors.append("CHANGELOG.md: missing — every release gets a condensed entry, newest first")
    else:
        errors.extend(_check_changelog(changelog, sorted(pathlib.Path("releases").glob("v*/"))))
        errors.extend(_check_readme_current_release(
            pathlib.Path("README.md"), props.get("mod_version", "")))

    if errors:
        print("\n".join(errors))
        return 1
    print(f"Static checks passed ({len(internal)} Java classes checked).")
    return 0


NOTES_HEADING_RE = re.compile(r"^##\s+\[(?P<version>[0-9][^\]]*)\]\s+-\s+(?P<date>[0-9]{4}-[0-9]{2}-[0-9]{2})$")
NOTES_STATUS = ("Production release.", "Pre-release.")


FABRIC_ENTRYPOINT_CLASSES = pathlib.Path("src/fabric/java")


def _check_fabric_entrypoints() -> list[str]:
    """Every class in `fabric.mod.json#entrypoints` must be instantiable by Fabric's reflection rule.

    v0.3.6 shipped a Fabric jar whose `client` entrypoint had a private constructor. Fabric's
    `DefaultLanguageAdapter` calls `Constructor.newInstance` on a normally resolved constructor, so the
    game died with `IllegalAccessException … modifiers "private"` during "Initializing game" — for every
    player, on a jar whose server GameTests were green, because the server never invokes `client`.

    The rule enforced here matches the loader: public class, not abstract, with a public no-argument
    constructor (or no constructor at all, which is an implicit public one). A `::method` suffix is allowed.
    """
    mod_json = pathlib.Path("src/fabric/resources/fabric.mod.json")
    if not mod_json.exists():
        return []
    try:
        mod = json.loads(mod_json.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        return [f"{mod_json}: invalid JSON ({exc})"]
    entrypoints = mod.get("entrypoints") or {}
    if not entrypoints:
        return [f"{mod_json}: declares no entrypoints"]

    errors: list[str] = []
    for stage, entries in entrypoints.items():
        for entry in entries:
            class_name = str(entry).split("::", 1)[0]
            rel = FABRIC_ENTRYPOINT_CLASSES / (class_name.replace(".", "/") + ".java")
            if not rel.is_file():
                errors.append(f"{mod_json}: {stage} entrypoint {class_name} has no source at {rel}")
                continue
            text = rel.read_text(encoding="utf-8")
            # The declaration line only: a nested class named the same would otherwise match.
            decl = re.search(
                rf"^\s*((?:public|protected|private)?\s*(?:static\s+)?(?:final\s+)?(?:abstract\s+)?class\s+"
                rf"{re.escape(class_name.rsplit('.', 1)[-1])}\b)", text, re.M)
            if decl is None:
                errors.append(f"{rel}: {class_name} is not declared as a class")
                continue
            if "public" not in decl.group(1) or "abstract" in decl.group(1):
                errors.append(
                    f"{rel}: {class_name} must be a public, non-abstract class — Fabric instantiates "
                    "entrypoints reflectively")
            ctor = re.search(
                rf"^\s*(public|protected|private)\s+{re.escape(class_name.rsplit('.', 1)[-1])}\s*\(\s*\)",
                text, re.M)
            if ctor is None:
                # No explicit no-arg constructor: only acceptable when the class declares none at all, so
                # the implicit public default constructor is what Fabric finds.
                any_ctor = re.search(
                    rf"^\s*(?:public|protected|private)\s+{re.escape(class_name.rsplit('.', 1)[-1])}\s*\(",
                    text, re.M)
                if any_ctor is not None:
                    errors.append(
                        f"{rel}: {class_name} has no public no-argument constructor — Fabric's "
                        "DefaultLanguageAdapter cannot create the entrypoint")
            elif ctor.group(1) != "public":
                errors.append(
                    f"{rel}: {class_name} constructor must be public, found '{ctor.group(1)}' — this "
                    "is the v0.3.6 client crash (IllegalAccessException: cannot access a member with "
                    f"modifiers '{ctor.group(1)}')")
    return errors


def _check_readme_current_release(path: pathlib.Path, version: str) -> list[str]:
    """`README.md` must advertise the version in `gradle.properties`, with that version's poster.

    v0.3.6 shipped with a README still headed v0.3.5 and pointing at the previous poster, which is a
    player-facing lie on the first page of the repository. Fail instead.
    """
    errors: list[str] = []
    if not path.is_file():
        return [f"{path}: missing"]
    text = path.read_text(encoding="utf-8")
    heading = re.search(r"^## Current Release — v([0-9][^\s]*)", text, re.M)
    if heading is None:
        return [f"{path}: no '## Current Release — vX.Y.Z' heading"]
    if heading.group(1).strip() != version:
        errors.append(
            f"{path}: 'Current Release' says v{heading.group(1).strip()} but gradle.properties says "
            f"{version} — update the README when the version moves")
    poster = f"docs/art/posters/v{version}.png"
    # The alt text names a version too, and it drifted from the file it points at in v0.3.7.
    alt = re.search(r"!\[SKYLLA v([0-9][^\s]*)\s", text)
    if alt is not None and alt.group(1).strip() != version:
        errors.append(
            f"{path}: the poster alt text says v{alt.group(1).strip()} but the release is {version}")
    if f"]({poster})" not in text:
        errors.append(f"{path}: does not embed {poster} under 'Current Release'")
    for stale in sorted(set(re.findall(r"skylla-([0-9][0-9.]*)-(?:forge|neoforge|fabric)-", text))):
        if stale != version:
            errors.append(f"{path}: download table still names skylla-{stale}-… jars, expected {version}")
    return errors


def _check_release_notes(path: pathlib.Path) -> list[str]:
    """Validate one release note against the house shape (see docs/RELEASING.md §1b)."""
    errors: list[str] = []
    tag = path.parent.name
    text = path.read_text(encoding="utf-8")
    lines = text.replace("\r\n", "\n").split("\n")

    head = next((line for line in lines if line.strip()), "")
    match = NOTES_HEADING_RE.match(head)
    if not match:
        errors.append(f"{path}: first line must be '## [X.Y.Z] - YYYY-MM-DD', found {head!r}")
    elif match.group("version").strip() != tag.lstrip("v"):
        errors.append(f"{path}: heading version {match.group('version').strip()!r} does not match {tag}")

    if not any(line.startswith("### ") for line in lines):
        errors.append(f"{path}: no '### Category' sections")
    if not any(line.lstrip().startswith("- ") for line in lines):
        errors.append(f"{path}: no bullets — release notes are a list of changes, not prose")

    tail = [line.strip() for line in lines if line.strip()]
    if not tail or tail[-1] not in NOTES_STATUS:
        errors.append(
            f"{path}: last line must be one of {list(NOTES_STATUS)}, found {tail[-1] if tail else '<empty>'!r}")
    return errors


def _check_changelog(path: pathlib.Path, release_dirs: list[pathlib.Path]) -> list[str]:
    """`CHANGELOG.md` must be newest first and name every released version exactly once."""
    errors: list[str] = []
    text = path.read_text(encoding="utf-8")
    versions = re.findall(r"^##\s+\[([0-9][^\]]*)\]\s+-\s+([0-9]{4}-[0-9]{2}-[0-9]{2})$", text, re.M)
    if not versions:
        return [f"{path}: no '## [X.Y.Z] - YYYY-MM-DD' entries"]
    released = [d.name.lstrip("v") for d in release_dirs if (d / "release-notes.md").is_file()]
    listed = [version.strip() for version, _date in versions]
    for version in released:
        if version not in listed:
            errors.append(f"{path}: missing an entry for released version {version}")
    for version in listed:
        if version not in released:
            errors.append(f"{path}: lists {version}, which has no releases/v{version}/release-notes.md")
    if listed != sorted(listed, key=lambda v: [int(x) for x in v.split(".") if x.isdigit()], reverse=True):
        errors.append(f"{path}: entries must run newest first")
    for version in released:
        entry = f"releases/v{version}/release-notes.md"
        if entry not in text:
            errors.append(f"{path}: entry for {version} does not link to {entry}")
    return errors


if __name__ == "__main__":
    raise SystemExit(main())
