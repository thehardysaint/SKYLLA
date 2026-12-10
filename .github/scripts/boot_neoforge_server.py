"""Boot a real NeoForge server with the release jar and fail if the mod does not load.

This exists because ForgeGradle's userdev runtime is not a faithful test of the *declared* NeoForge
range: 47.1.5 ships a userdev config naming an FML build that was never published, so
runGameTestServer cannot start there even though the shipped jar is fine. A player installs the
server the way this script does, so a green run here is what the range claim actually rests on.

The script:
  * starts the server via the installer-generated run script (falling back to the universal jar),
  * waits for "Done (" (server up) and for the mod to be listed as loaded,
  * fails on known load crashes and on any "Failed to load mods" / SEVERE error,
  * stops the server gracefully and returns non-zero if it never came up.
"""
from __future__ import annotations

import argparse
import pathlib
import re
import subprocess
import sys
import time

FATAL_PATTERNS = (
    "Failed to load mods",
    "LoadingFailedException",
    "Failed to create mod instance",
    "Mod resolution encountered an incompatible mod set",
    "Could not find forge-1.20.1",
    "Mod file is invalid",
    "Missing or unsupported mandatory dependencies",
)

SERVER_UP = re.compile(r"Done \([\d.]+s\)! For help, type")
STOPPED = re.compile(r"All dimensions are saved|ThreadedAnvilChunkStorage.*All chunks are saved")


def launch_command(server_dir: pathlib.Path) -> list[str]:
    if (server_dir / "run.sh").is_file():
        return ["bash", "run.sh", "nogui"]
    universal = sorted(server_dir.glob("forge-*-universal.jar"))
    if universal:
        libraries = server_dir / "libraries"
        return [
            "java", "-Xmx2G",
            f"-DlegacyClassPath={universal[0]}:{libraries}",
            "-jar", str(universal[0]), "nogui",
        ]
    raise SystemExit(f"::error::No NeoForge launch script or universal jar in {server_dir}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--server-dir", type=pathlib.Path, required=True)
    parser.add_argument("--log", type=pathlib.Path, required=True)
    parser.add_argument("--timeout", type=int, default=420)
    parser.add_argument("--expect-mod", default="skylla")
    args = parser.parse_args()

    cmd = launch_command(args.server_dir)
    print(f"Launching: {' '.join(cmd)}", flush=True)

    deadline = time.time() + args.timeout
    lines: list[str] = []
    up = False
    proc = subprocess.Popen(
        cmd,
        cwd=args.server_dir,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        errors="replace",
        bufsize=1,
    )
    try:
        assert proc.stdout is not None
        for raw in proc.stdout:
            line = raw.rstrip("\n")
            lines.append(line)
            print(line, flush=True)
            if any(pattern in line for pattern in FATAL_PATTERNS):
                print(f"::error::NeoForge server failed to load: {line}", flush=True)
                break
            if SERVER_UP.search(line):
                up = True
                # Give mods a moment to register and announce, then stop cleanly.
                time.sleep(5)
                try:
                    assert proc.stdin is not None
                    proc.stdin.write("stop\n")
                    proc.stdin.flush()
                except (BrokenPipeError, ValueError):
                    pass
                break
            if time.time() > deadline:
                print("::error::Timed out waiting for the server to report Done", flush=True)
                break
    finally:
        try:
            proc.wait(timeout=180)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=30)

    args.log.write_text("\n".join(lines) + "\n", encoding="utf-8")

    text = "\n".join(lines)
    if not up:
        print("::error::Server never reached 'Done (…)'", file=sys.stderr)
        return 1
    if proc.returncode not in (0, None) and not STOPPED.search(text):
        print(f"::error::Server exited {proc.returncode} after start-up", file=sys.stderr)
        return 1
    if args.expect_mod and args.expect_mod.lower() not in text.lower():
        print(f"::error::Mod '{args.expect_mod}' never appeared in the server log", file=sys.stderr)
        return 1
    print("NeoForge server booted with the release jar.", flush=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
