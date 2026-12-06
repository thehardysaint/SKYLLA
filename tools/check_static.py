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
import sys

PACKAGE_RE = re.compile(r"^package\s+([\w.]+);", re.M)
IMPORT_RE = re.compile(r"^import\s+([\w.]+);", re.M)
CLIENT_PREFIXES = ("net.minecraft.client.", "net.minecraftforge.client.", "org.lwjgl.")
TRANSLATABLE_RE = re.compile(r'Component\.translatable\(\s*"([\w.]+)"')
LANG_LITERAL_RE = re.compile(
    r'"((?:message|gui|state|rarity|key|screen|rune_category|chest)\.skylla\.[\w.]*[\w])"'
)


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

    main_root = pathlib.Path("src/main/java")
    internal: set[str] = set()
    for base in ("src/main/java", "src/test/java"):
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

    for base in ("src/main/java", "src/test/java"):
        for path in pathlib.Path(base).rglob("*.java"):
            for imp in IMPORT_RE.findall(path.read_text(encoding="utf-8")):
                if imp.startswith("com.hardysaint.skylla.") and imp not in internal:
                    errors.append(f"{path}: unresolved internal import {imp}")

    lang_path = pathlib.Path("src/main/resources/assets/skylla/lang/en_us.json")
    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        for path in pathlib.Path("src/main/java").rglob("*.java"):
            text = path.read_text(encoding="utf-8")
            keys = set(TRANSLATABLE_RE.findall(text)) | set(LANG_LITERAL_RE.findall(text))
            for key in sorted(keys):
                if key not in lang:
                    errors.append(f"{path}: missing en_us.json translation key '{key}'")

    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        for path in pathlib.Path("src/main/java").rglob("*.java"):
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

    # Data-driven completeness: every built-in rune, category, and chest tier must have all of its
    # dynamically constructed translation keys and texture assets present.
    if lang_path.exists():
        lang = json.loads(lang_path.read_text(encoding="utf-8"))
        runes_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/SkyllaRunes.java")
        if runes_src.exists():
            for rune_id in sorted(set(re.findall(r'Skylla\.id\("([\w/]+)"\)', runes_src.read_text(encoding="utf-8")))):
                for suffix in ("", ".desc", ".lore", ".hint"):
                    key = f"rune.skylla.{rune_id}{suffix}"
                    if key not in lang:
                        errors.append(f"SkyllaRunes: missing dynamic lang key '{key}'")
                icon = pathlib.Path(f"src/main/resources/assets/skylla/textures/gui/runes/{rune_id}.png")
                if not icon.is_file():
                    errors.append(f"SkyllaRunes: missing icon {icon}")

        cats_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java")
        if cats_src.exists():
            for cat_id in sorted(set(re.findall(r'Skylla\.id\("([\w/]+)"\)', cats_src.read_text(encoding="utf-8")))):
                for suffix in ("", ".desc"):
                    key = f"rune_category.skylla.{cat_id}{suffix}"
                    if key not in lang:
                        errors.append(f"RuneCategories: missing dynamic lang key '{key}'")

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
                data = json.loads(chest_json.read_text(encoding="utf-8"))
                runes_defined = set(re.findall(r'Skylla\.id\("([\w/]+)"\)', runes_src.read_text(encoding="utf-8")))
                for ref in data.get("runes", {}):
                    if ref.startswith("skylla:") and ref.split(":", 1)[1] not in runes_defined:
                        errors.append(f"{chest_json}: references unregistered built-in rune {ref}")

    if errors:
        print("\n".join(errors))
        return 1
    print(f"Static checks passed ({len(internal)} Java classes checked).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
