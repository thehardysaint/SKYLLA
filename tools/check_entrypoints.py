#!/usr/bin/env python3
"""Jar-level half of the Fabric entrypoint contract.

SKYLLA v0.3.6 shipped a Fabric jar that crashed every player at "Initializing game":

    java.lang.IllegalAccessException: class DefaultLanguageAdapter cannot access a member of class
    com.hardysaint.skylla.client.SkyllaFabricClient with modifiers "private"

The constructor was private, so Fabric could not create the entrypoint. The dedicated-server GameTest run
never invokes the `client` entrypoint, so nothing caught it.

Two checks now exist, and this is the cheap one:

  * `tools/check_static.py` reads every entrypoint's source and requires a public, no-argument constructor
    (the loader's rule, enforced on the pull request).
  * `./gradlew checkClientEntrypoints` (`.github/scripts` job `Fabric client entrypoints`) runs
    `com.hardysaint.skylla.dev.EntrypointProbe` inside Loom's *client* runtime and actually instantiates
    each class reflectively, which is the exact call that failed.

This script checks the built jar: every declared entrypoint's class file must be inside it, and both the
`main` and `client` stages must be declared. Run from CI after `./gradlew build -Ploader=fabric`.
"""
from __future__ import annotations

import json
import pathlib
import sys
import zipfile


def declared_entrypoints(jar: pathlib.Path) -> dict[str, list[str]]:
    with zipfile.ZipFile(jar) as zf:
        with zf.open("fabric.mod.json") as fh:
            mod = json.load(fh)
    return {stage: list(values) for stage, values in (mod.get("entrypoints") or {}).items()}


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: check_entrypoints.py <fabric jar>", file=sys.stderr)
        return 2
    jar = pathlib.Path(sys.argv[1])
    if not jar.is_file():
        print(f"::error::missing jar {jar}", file=sys.stderr)
        return 1

    entrypoints = declared_entrypoints(jar)
    for required in ("main", "client"):
        if not entrypoints.get(required):
            print(f"::error::{jar.name}: no '{required}' entrypoint declared", file=sys.stderr)
            return 1

    with zipfile.ZipFile(jar) as zf:
        names = set(zf.namelist())
    missing = []
    total = 0
    for stage, entries in entrypoints.items():
        for entry in entries:
            class_name = str(entry).split("::", 1)[0]
            total += 1
            if class_name.replace(".", "/") + ".class" not in names:
                missing.append(f"{stage}:{class_name}")
    if missing:
        print(f"::error::{jar.name} is missing entrypoint classes: {', '.join(missing)}", file=sys.stderr)
        return 1

    print(f"{jar.name}: {total} entrypoint classes present across stages "
          + ", ".join(f"{stage}={len(v)}" for stage, v in sorted(entrypoints.items())))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
