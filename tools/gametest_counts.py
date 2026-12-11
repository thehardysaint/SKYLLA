#!/usr/bin/env python3
"""Keep every workflow's expected GameTest count equal to the number of tests in the source.

The counts were hand-written literals in two workflows, and 0.3.5 showed the failure mode exactly: the
count was bumped in `build.yml`, every build job went green, and the *tag* run then failed at
`release.yml --expected 73` after all three jars had been compiled and tested. The literals are still in
the workflows — they are what the runner asserts — but nothing may disagree with the sources.
"""
from __future__ import annotations

import pathlib
import re
import subprocess
import sys

SOURCES = {
    "forge": "src/test/java/com/hardysaint/skylla/gametest/SkyllaGameTests.java",
    # Generated from the Forge suite by tools/port_gametests.py; count it from the file, not from
    # what the generator claims.
    "fabric-generated": "src/fabric/java/com/hardysaint/skylla/gametest/SkyllaFabricGameTests.java",
    # Hand-written: the generator rewrites its own target and would delete these.
    "fabric-client": "src/fabric/java/com/hardysaint/skylla/gametest/SkyllaFabricClientSmokeTests.java",
    "fabric-extra": "src/fabric/java/com/hardysaint/skylla/gametest/SkyllaFabricConfigTests.java",
}

# Log file the workflow feeds to the verifier -> which sources the count covers.
LOG_TO_SOURCES = {
    "gametest-output.log": ("forge",),
    "compat-gametest.log": ("forge",),
    "neoforge-gametest.log": ("forge",),
    "fabric-gametest.log": ("fabric-generated", "fabric-client", "fabric-extra"),
    # v0.3.6 compat jobs: the same suites, booted on the oldest declared loader build.
    "neoforge-4710-gametest.log": ("forge",),
    "fabric-0150-gametest.log": ("fabric-generated", "fabric-client", "fabric-extra"),
}

VERIFIER_RE = re.compile(r"verify_gametest_log\.py\s+(\S+)\s+--expected\s+(\d+)")


def count_tests(path: pathlib.Path) -> int:
    return len(re.findall(r"@GameTest\b", path.read_text(encoding="utf-8")))


def expected_counts() -> dict[str, int]:
    return {name: count_tests(pathlib.Path(source)) for name, source in SOURCES.items()}


def check_workflow(path: pathlib.Path) -> list[str]:
    counts = expected_counts()
    problems: list[str] = []
    for log, literal in VERIFIER_RE.findall(path.read_text(encoding="utf-8")):
        sources = LOG_TO_SOURCES.get(log)
        if sources is None:
            problems.append(f"{path}: unknown GameTest log '{log}' — add it to tools/gametest_counts.py")
            continue
        expected = sum(counts[name] for name in sources)
        if int(literal) != expected:
            problems.append(
                f"{path}: asserts {literal} GameTests for {log}, but {', '.join(sources)} define "
                f"{expected} — the count is hand-written in two places, and they have to agree"
            )
    return problems


def main() -> int:
    counts = expected_counts()
    problems: list[str] = []
    for workflow in (".github/workflows/build.yml", ".github/workflows/release.yml"):
        problems.extend(check_workflow(pathlib.Path(workflow)))
    if problems:
        print("\n".join(problems))
        return 1
    print(
        "GameTest counts OK: forge {forge}, fabric {fabric-generated} generated + "
        "{fabric-extra} extra = {total}.".format(**counts, total=counts["fabric-generated"] + counts["fabric-extra"])
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
