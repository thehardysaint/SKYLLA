"""Fail CI when runGameTestServer exits 0 without actually passing every expected GameTest.

ForgeGradle's dev GameTestMain can exit 0 when mod construction crashes before the test server
starts. Require the explicit vanilla 'All N required tests passed' banner and reject load crashes.
"""
from __future__ import annotations

import argparse
import pathlib
import re
import sys

FATAL_PATTERNS = (
    "Failed to create mod instance",
    "Failed to start the minecraft server",
    "LoadingFailedException",
    "required tests failed",
    "GAME TESTS FAILED",
    "GameTestServer]: Some required tests failed",
)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("log", type=pathlib.Path)
    parser.add_argument("--expected", type=int, default=0, help="Expected passing test count (0 = any > 0)")
    args = parser.parse_args()

    if not args.log.is_file():
        print(f"::error::Missing GameTest log {args.log}", file=sys.stderr)
        return 1
    text = args.log.read_text(encoding="utf-8", errors="replace")

    for pattern in FATAL_PATTERNS:
        if pattern in text:
            print(f"::error::GameTest log contains fatal marker: {pattern}", file=sys.stderr)
            return 1

    match = re.search(r"All (\d+) required tests passed", text)
    if match is None:
        print("::error::GameTest server never reported 'All N required tests passed'", file=sys.stderr)
        return 1
    passed = int(match.group(1))
    if passed <= 0 or (args.expected > 0 and passed != args.expected):
        print(
            f"::error::Expected {args.expected or '>0'} passing GameTests, log reported {passed}",
            file=sys.stderr,
        )
        return 1

    complete = re.search(r"=+\s*(\d+) GAME TESTS COMPLETE", text)
    if complete and int(complete.group(1)) != passed:
        print(
            f"::error::Completed count {complete.group(1)} != passed count {passed}",
            file=sys.stderr,
        )
        return 1

    print(f"Verified GameTest summary: all {passed} required tests passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
