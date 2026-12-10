#!/usr/bin/env python3
"""Verify that each loader's replacement class exposes the API the shared core expects.

`src/main/java` calls loader classes directly (SkyllaConfig, SkyllaClientConfig, ProfileService, ...).
Each loader therefore has its own copy of those classes, and they must declare the same public static
members or the shared core will not compile. CI catches that only after a 10-minute build; this catches
it in under a second.

For each class present on more than one loader path, compare the set of `public static` member
signatures (normalised so formatting does not matter) and report any member missing from one side.

Usage:
    python3 tools/check_api_parity.py            # all shared loader classes
    python3 tools/check_api_parity.py SkyllaConfig
"""

from __future__ import annotations

import pathlib
import os
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
LOADERS = ["forge", "fabric"]
# Classes that exist on multiple loaders and must agree.
PARITY_CLASSES = ["SkyllaConfig", "SkyllaClientConfig"]

# Config plumbing that is genuinely loader-specific: Forge/NeoForge register through their own config
# system (spec fields, mod-bus reload events), Fabric reads/writes the TOML itself. Everything the
# *shared core* calls lives in the parity set; only these bootstrap members are exempt.
LOADER_SPECIFIC = {
    "SERVER_SPEC", "CLIENT_SPEC",
    "onModConfigEvent", "onConfigEvent",
    # Registration is loader-specific by nature (Forge takes a ModContainer / registers a spec,
    # Fabric reads the file directly), so the signature legitimately differs.
    "register",
}


def class_files(name: str) -> dict[str, pathlib.Path]:
    found = {}
    for loader in LOADERS:
        for path in (ROOT / f"src/{loader}/java").rglob(f"{name}.java"):
            found[loader] = path
    return found


def public_statics(path: pathlib.Path) -> set[str]:
    """Normalised `public static` method signatures (name + parameter types) and fields."""
    text = path.read_text(encoding="utf-8")
    # Strip comments so javadoc words are not mistaken for code.
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    text = re.sub(r"//[^\n]*", "", text)

    members: set[str] = set()
    for match in re.finditer(r"public static[^;{]*?([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)\s*\{", text):
        name, params = match.group(1), match.group(2)
        types = []
        for param in filter(None, (p.strip() for p in params.split(","))):
            pieces = param.split()
            # "final ResourceLocation runeId" -> "ResourceLocation"
            types.append(pieces[-2] if len(pieces) >= 2 else pieces[0])
        members.add(f"{name}({','.join(types)})")
    for match in re.finditer(r"public static (?:final )?[\w<>,. ?\[\]]+? ([A-Z][A-Z0-9_]*)\s*[;=]", text):
        members.add(f"field {match.group(1)}")
    return members


def normalise(value: str) -> str:
    """Compare literals leniently: 40 == 40L == 40, and true == Boolean.TRUE."""
    value = value.strip().replace("Boolean.TRUE", "true").replace("Boolean.FALSE", "false")
    value = value.rstrip("LlDdFf")
    if value.startswith("HudLayoutMath."):
        value = value.rsplit(".", 1)[-1]
    return value


def spec_defaults(path: pathlib.Path) -> dict[str, str]:
    """Forge: `define("key", default, ...)`; Fabric: `DEFAULTS.put("key", default)`.

    Returns normalised key -> literal so the two implementations can be compared value by value. This is
    what catches "the numbers look right but aren't" drift, which a signature-only check cannot see.
    """
    text = path.read_text(encoding="utf-8")
    found: dict[str, list[str]] = {}
    for match in re.finditer(r'\.define(?:Enum|InRange)?\("([\w]+)",\s*([^,()]+(?:\.[A-Za-z_]+)?)', text):
        found.setdefault(match.group(1), []).append(match.group(2).strip())
    for match in re.finditer(r'DEFAULTS\.put\("([\w]+)",\s*([^;]+)\);', text):
        found.setdefault(match.group(1), []).append(match.group(2).strip())
    # Forge scopes TOML keys per section, so "enabled"/"scale" repeat. A key that occurs more than
    # once cannot be paired reliably across the two naming schemes, so only unique keys are compared.
    unique = {key: values[0] for key, values in found.items() if len(values) == 1}
    # Fabric prefixes its flat keys (tomeSalvagePercentOfStorePrice vs TOML "salvagePercentOfStorePrice").
    # Without this alias those entries looked merely "differently keyed" and a wrong default passed.
    for key, value in list(unique.items()):
        for prefix in ("tome", "economy", "sell"):
            unique.setdefault(prefix + key[0].upper() + key[1:], value)
    return unique


def main() -> int:
    targets = sys.argv[1:] or PARITY_CLASSES
    failures = 0
    for name in targets:
        files = class_files(name)
        if len(files) < 2:
            print(f"SKIP {name}: present on {sorted(files) or 'no'} loader path(s)")
            continue
        apis = {loader: public_statics(path) for loader, path in files.items()}
        reference = "forge"
        reference_api = apis[reference]
        def exempt(member: str) -> bool:
            name = member.replace("field ", "").split("(")[0]
            return name in LOADER_SPECIFIC

        for loader, api in apis.items():
            if loader == reference:
                continue
            missing = sorted(m for m in reference_api - api if not exempt(m))
            extra = sorted(m for m in api - reference_api if not exempt(m))
            # Only *missing* members break the shared core: it calls the loader class directly.
            # Fabric-only additions (loaded(), reload()) are fine and are reported as info.
            if missing:
                failures += 1
                print(f"DRIFT {name}: {loader} is missing members that {reference} declares")
                for item in missing:
                    print(f"   missing in {loader}: {item}")
            else:
                print(f"OK   {name}: {loader} implements all {len(reference_api - set())} {reference} members"
                      + (f" (+{len(extra)} fabric-only)" if extra else ""))

        # Compare documented default values, not just member names.
        ref_defaults = spec_defaults(files[reference])
        for loader, path in files.items():
            if loader == reference or not ref_defaults:
                continue
            theirs = spec_defaults(path)
            diffs = [(k, v, theirs.get(k)) for k, v in ref_defaults.items()
                     if k in theirs and normalise(v) != normalise(theirs[k])]
            missing = [k for k in ref_defaults if k not in theirs]
            if diffs:
                failures += 1
                print(f"DRIFT {name}: {loader} defaults differ from {reference}")
                for key, expected, actual in diffs:
                    print(f"   {key}: {reference}={expected} {loader}={actual}")
                if missing and os.environ.get("SKYLLA_PARITY_VERBOSE"):
                    for key in sorted(missing):
                        print(f"   {key}: not keyed identically on {loader} (scoped TOML section)")
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
