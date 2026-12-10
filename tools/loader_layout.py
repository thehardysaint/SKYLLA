#!/usr/bin/env python3
"""Single source of truth for the multi-loader source layout.

WHY THIS EXISTS
---------------
SKYLLA ships one jar per loader from one repository. Almost all of the code is *vanilla* Minecraft
and is therefore identical on every loader (Forge, NeoForge and Fabric for 1.20.1 all compile against
Mojang official mappings). Only the files that touch loader APIs differ.

Keeping three full copies of ~30k lines would guarantee drift. Instead:

    src/main/java   shared vanilla core — must stay free of loader imports (tools/check_static.py
                    enforces this, and a second loader build fails loudly if it drifts)
    src/main/resources   shared assets + datapack data (identical jar payload on every loader)
    src/forge/java       Forge-only files (the NeoForge jar reuses these: NeoForge 1.20.1 *is* Forge 47.1)
    src/neoforge/java    NeoForge-only deltas (currently none, by design)
    src/fabric/java      Fabric-only files (the port, tracked in docs/FABRIC_PORT.md)
    src/test/java        loader-coupled GameTests: 85 for Forge/NeoForge, 85 for Fabric

Any file whose package exists in both `src/main/java` and a loader directory would be a duplicate class
and a compile error — so the split is enforced by the compiler, not by convention.
"""

from __future__ import annotations

import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent

# Directories that hold compiled sources, in precedence order.
SHARED_JAVA = ROOT / "src/main/java"
SHARED_RESOURCES = ROOT / "src/main/resources"
TEST_JAVA = ROOT / "src/test/java"

LOADER_JAVA = {
    "forge": ROOT / "src/forge/java",
    "neoforge": ROOT / "src/neoforge/java",
    "fabric": ROOT / "src/fabric/java",
}

# NeoForge's 1.20.1 line is Forge 47.1 forked, so it shares the Forge sources.
LOADER_SOURCE_DIRS = {
    "forge": [SHARED_JAVA, LOADER_JAVA["forge"]],
    "neoforge": [SHARED_JAVA, LOADER_JAVA["forge"], LOADER_JAVA["neoforge"]],
    "fabric": [SHARED_JAVA, LOADER_JAVA["fabric"]],
}

LOADERS = ("forge", "neoforge", "fabric")


def java_source_dirs(loader: str) -> list[pathlib.Path]:
    if loader not in LOADER_SOURCE_DIRS:
        raise ValueError(f"unknown loader {loader!r}; expected one of {LOADERS}")
    return [d for d in LOADER_SOURCE_DIRS[loader] if d.is_dir()]


def shared_java_files() -> list[pathlib.Path]:
    return sorted(SHARED_JAVA.rglob("*.java"))


def loader_java_files(loader: str) -> list[pathlib.Path]:
    return sorted(LOADER_JAVA[loader].rglob("*.java")) if LOADER_JAVA[loader].is_dir() else []


def all_java_files(loader: str) -> list[pathlib.Path]:
    files: list[pathlib.Path] = []
    for base in java_source_dirs(loader):
        files.extend(sorted(base.rglob("*.java")))
    return files


def rel(path: pathlib.Path) -> str:
    return str(path.relative_to(ROOT))
