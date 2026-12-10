#!/usr/bin/env python3
"""Prove the Fabric config reads exactly what the Forge spec writes.

The two loaders keep their config in the same file name (``skylla-server.toml``), and a server
admin is expected to be able to keep that file when switching loaders. They describe it very
differently: Forge's ``ForgeConfigSpec`` writes nested tables (``[discovery.tomes]`` +
``worldLootEnabled = true``) while Fabric keys a flat map by accessor name (``tomeWorldLootEnabled``).

That gap shipped once already: Fabric defaulted the two discovery fallbacks to 2%/2% instead of
0.5%/4%, and never read ``[discovery.tomes]`` at all, so a Forge-authored file was silently ignored
on Fabric. Nothing failed at build time because nothing compared the two spellings.

This checker compares them statically and fails on:

  * a Forge key with no route to a Fabric default (the file would be ignored),
  * a mapped pair whose defaults disagree (the loaders would behave differently),
  * an accessor that reads a key with no default (``raw()`` returns null and the getter NPEs),
  * a Fabric default nothing can reach (dead config surface).

Run it from the repository root:  python3 tools/check_config_parity.py
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

FORGE = Path("src/forge/java/com/hardysaint/skylla/config/SkyllaConfig.java")
FABRIC = Path("src/fabric/java/com/hardysaint/skylla/config/SkyllaConfig.java")

DEFINE_RE = re.compile(r'\.define(?:InRange|List)?\(\s*"([^"]+)"\s*,\s*([^,)]+)')
PUSH_RE = re.compile(r'(?:builder\.)?push\(\s*"([^"]+)"\s*\)')
POP_RE = re.compile(r'(?:builder\.)?pop\(\)')
FAMILY_PUSH_RE = re.compile(r'builder\.push\(\s*family\.id\(\)\.getPath\(\)\s*\)')

# The alias table is a list of {forge.path, accessorKey} pairs, not a switch statement. Reading the
# switch form here silently matched unrelated switches elsewhere in the file and reported a false pass.
KEY_PATH_RE = re.compile(r'new\s+String\[\]\s*\{\s*"([^"]+)"\s*,\s*"([^"]+)"\s*\}')
ACCESSOR_RE = re.compile(
    r'\b(?:raw|rawBool|bool|dbl|lng|integer|strings)\(\s*"([^"]+)"\s*\)'
)


def strip_java_comments(text: str) -> str:
    """Drop comments but keep string literals, which do contain '//' inside comments only."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    break
                j += 1
            out.append(text[i : j + 1])
            i = j + 1
        elif text.startswith("//", i):
            j = text.find("\n", i)
            i = n if j < 0 else j
        elif text.startswith("/*", i):
            j = text.find("*/", i)
            i = n if j < 0 else j + 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def parse_java_literal(raw: str):
    """Turn the Java default expression into a comparable Python value."""
    expr = raw.strip().rstrip("DdFfLl")
    expr = {
        "Boolean.TRUE": "true",
        "Boolean.FALSE": "false",
    }.get(expr, expr)
    if expr in ("true", "false"):
        return expr == "true"
    try:
        return int(expr.replace("_", ""))
    except ValueError:
        pass
    try:
        return float(expr.replace("_", ""))
    except ValueError:
        pass
    if expr.startswith("List.of(") or expr.startswith("new ArrayList"):
        return "<list>"
    return "<expr:%s>" % expr


def forge_keys() -> dict[str, object]:
    """Qualified key -> default value, exactly as ForgeConfigSpec would write it."""
    text = strip_java_comments(FORGE.read_text())
    keys: dict[str, object] = {}
    stack: list[str] = []
    families_seen = False
    for line in text.splitlines():
        for push in PUSH_RE.finditer(line):
            stack.append(push.group(1))
        if FAMILY_PUSH_RE.search(line) and stack and stack[-1] == "families":
            # Every family repeats the same four keys one table deeper; record the template once.
            families_seen = True
        for match in DEFINE_RE.finditer(line):
            name, default = match.group(1), match.group(2)
            if families_seen and "families" in stack:
                # One table per family, generated in a loop: record the template key
                # ("families.<family>.<leaf>") once instead of 36 concrete tables.
                keys[".".join(stack + ["<family>", name])] = parse_java_literal(default)
                continue
            keys[".".join(stack + [name])] = parse_java_literal(default)
        for _ in POP_RE.finditer(line):
            if stack:
                stack.pop()
    return keys


def split_top_level_args(call: str) -> list[str]:
    """Split 'key, value' on the comma that is not inside a nested call or literal.

    ``DEFAULTS.put("sellBlacklist", new ArrayList<>(List.of("a", "b")))`` wraps onto several lines,
    so a per-line regex silently dropped the list-valued defaults and then reported them missing.
    """
    args, depth, current, i = [], 0, [], 0
    while i < len(call):
        c = call[i]
        if c == '"':
            j = i + 1
            while j < len(call):
                if call[j] == "\\":
                    j += 2
                    continue
                if call[j] == '"':
                    break
                j += 1
            current.append(call[i : j + 1])
            i = j + 1
            continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        if c == "," and depth == 0:
            args.append("".join(current).strip())
            current = []
            i += 1
            continue
        current.append(c)
        i += 1
    if "".join(current).strip():
        args.append("".join(current).strip())
    return args


def fabric_defaults() -> dict[str, object]:
    text = strip_java_comments(FABRIC.read_text())
    defaults: dict[str, object] = {}
    needle = "DEFAULTS.put("
    start = 0
    while True:
        at = text.find(needle, start)
        if at < 0:
            break
        depth, i = 0, at + len(needle) - 1
        while i < len(text):
            if text[i] == '"':
                i += 1
                while i < len(text) and text[i] != '"':
                    i += 2 if text[i] == "\\" else 1
            elif text[i] == "(":
                depth += 1
            elif text[i] == ")":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        args = split_top_level_args(text[at + len(needle) : i])
        start = i
        if len(args) != 2:
            continue
        key = args[0].strip().strip('"')
        defaults[key] = parse_java_literal(args[1])
    return defaults


def fabric_aliases() -> dict[str, str]:
    text = strip_java_comments(FABRIC.read_text())
    table = {m.group(1): m.group(2) for m in KEY_PATH_RE.finditer(text)}
    if not table:
        raise SystemExit("could not read KEY_PATHS from the Fabric config; the checker needs updating")
    return table


def fabric_accessor_keys() -> set[str]:
    text = strip_java_comments(FABRIC.read_text())
    return {m.group(1) for m in ACCESSOR_RE.finditer(text)}


def main() -> int:
    problems: list[str] = []
    forge = forge_keys()
    defaults = fabric_defaults()
    aliases = fabric_aliases()
    accessors = fabric_accessor_keys()

    # The Forge spec pops "runes" before it pushes "families", so the per-family tables are top-level:
    # [families.<family>] with the four keys below. They are generated in a loop, so record the template
    # rather than 36 concrete keys.
    family_template = {k for k in forge if k.startswith("families.<family>.")}
    for key, expected in sorted(forge.items()):
        if key.startswith("families.<family>."):
            # Per-family tuning is one table per family, generated in a loop, so it has no fixed key.
            # The template is checked separately below.
            continue
        target = aliases.get(key, key.rsplit(".", 1)[-1])
        if key in accessors:
            # Accessors may read the qualified name directly (families.*); no default is required
            # because a missing line means "use the catalog default".
            continue
        if target not in defaults:
            problems.append(
                f"FORGE-ONLY KEY  {key}: Fabric has no default '{target}' — the line would be ignored"
            )
            continue
        actual = defaults[target]
        if isinstance(expected, (int, float)) and isinstance(actual, (int, float)):
            if expected not in ("<list>",) and abs(float(expected) - float(actual)) > 1e-9:
                problems.append(
                    f"DEFAULT DRIFT   {key}: Forge={expected} vs Fabric {target}={actual}"
                )
        elif expected != actual:
            problems.append(f"DEFAULT DRIFT   {key}: Forge={expected} vs Fabric {target}={actual}")

    for key in sorted(accessors - set(defaults)):
        problems.append(f"MISSING DEFAULT {key}: read by an accessor but absent from DEFAULTS (null deref)")

    reachable = set(aliases.values()) | set(accessors)
    reachable |= {k.rsplit(".", 1)[-1] for k in forge}
    for key in sorted(set(defaults) - reachable):
        problems.append(f"DEAD DEFAULT    {key}: no Forge key maps to it and no accessor reads it")

    if not family_template:
        problems.append("FAMILIES        no [families.*] keys found on the Forge side")
    else:
        expected_leaves = {"enabled", "powerMultiplier", "cooldownMultiplier", "allowProjectiles"}
        seen_leaves = {k.rsplit(".", 1)[-1] for k in family_template}
        if seen_leaves != expected_leaves:
            problems.append(
                f"FAMILIES        Forge family tables define {sorted(seen_leaves)}, "
                f"the reader looks up {sorted(expected_leaves)}")

        # The table name itself is the trap: Forge pushes family.id().getPath() (bare, "lifesteal")
        # while the accessors hold a ResourceLocation whose toString() is "skylla:lifesteal". A reader
        # built from family.id() therefore looks up [families.skylla:lifesteal], matches nothing, and
        # silently keeps every family default. Assert the namespace never reaches the config path.
        forge_family_push = [m for m in FAMILY_PUSH_RE.finditer(strip_java_comments(FORGE.read_text()))]
        if not forge_family_push:
            problems.append("FAMILIES        could not find the per-family push in the Forge spec")
        fabric_text = strip_java_comments(FABRIC.read_text())
        # Only the config-key construction matters: "families." + family.id() builds
        # "families.skylla:lifesteal". Elsewhere family.id() is a legitimate map/rune key. The negative
        # lookahead matters because the correct form starts with the incorrect one as a substring.
        if re.search(r'"families\."\s*\+\s*family\.id\(\)(?!\.getPath\(\))', fabric_text):
            problems.append(
                "FAMILIES        the Fabric reader builds a family key from family.id(), which "
                "stringifies as \"skylla:lifesteal\"; Forge writes the bare path \"lifesteal\""
            )
        if 'family.id().getPath()' not in fabric_text:
            problems.append(
                "FAMILIES        the Fabric reader never calls family.id().getPath(); the per-family "
                "tables are keyed by the bare path and would not be found"
            )

    for problem in problems:
        print(problem)
    if problems:
        print(f"\n{len(problems)} config parity problem(s).", file=sys.stderr)
        return 1
    print(
        f"Config parity OK: {len(forge)} Forge keys, {len(defaults)} Fabric defaults, "
        f"{len(aliases)} aliases."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
