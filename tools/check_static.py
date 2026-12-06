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
CLIENT_PREFIXES = ("net.minecraft.client.", "net.minecraftforge.client.")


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

    if errors:
        print("\n".join(errors))
        return 1
    print(f"Static checks passed ({len(internal)} Java classes checked).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
