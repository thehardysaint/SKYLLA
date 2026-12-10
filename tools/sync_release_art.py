#!/usr/bin/env python3
"""Keep each release's constellation poster in the repository — never on the GitHub release.

Posters are version-authentic 3200×1800 renders of that tag's constellation. They live in
`docs/art/posters/<tag>.png` and are published with the repository, because a release page is a list
of downloads: putting a large PNG next to the jars makes it look like something you are meant to
download, and an embedded image pushes the actual changelog below the fold. Release bodies are text.

Standard-library only (no Pillow needed unless --render-missing is used).

  python3 tools/sync_release_art.py --render-missing            # render any missing poster
  python3 tools/sync_release_art.py --verify                    # fail if a released tag has no poster
  python3 tools/sync_release_art.py --strip-from-releases       # remove the asset + image line from live GitHub releases
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import subprocess
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPO = "thehardysaint/SKYLLA"
def _release_tags() -> list[str]:
    """Every released tag, read from the repository rather than a list that goes stale on the next tag."""
    return sorted(
        p.name for p in (ROOT / "releases").iterdir() if (p / "release-notes.md").is_file()
    )


DEFAULT_TAGS = _release_tags()


POSTER_DIR = ROOT / "docs" / "art" / "posters"


def poster_path(tag: str) -> pathlib.Path:
    return POSTER_DIR / f"{tag}.png"


def release_asset_name(tag: str) -> str:
    """The asset name older releases used. Kept only so the strip step can find and delete it."""
    return f"skylla-{tag}-constellation.png"


RELEASE_HEADING_RE = re.compile(r"^##\s+\[")


def _collapse_blanks(lines: list[str]) -> list[str]:
    collapsed: list[str] = []
    for line in lines:
        if line == "" and len(collapsed) >= 2 and collapsed[-1] == "" and collapsed[-2] == "":
            continue
        collapsed.append(line)
    return collapsed


def strip_image_from_body(body: str) -> str:
    """Remove any constellation-poster embed from a release body, leaving the changelog text intact."""
    lines = body.replace("\r\n", "\n").split("\n")
    kept = [
        line for line in lines
        if not (line.lstrip().startswith("![") and "constellation.png" in line)
    ]
    return "\n".join(_collapse_blanks(kept)).rstrip("\n") + "\n"


def ensure_poster(tag: str, render_missing: bool) -> pathlib.Path:
    poster = poster_path(tag)
    if not poster.is_file():
        if not render_missing:
            raise FileNotFoundError(f"Missing {poster}; pass --render-missing to render it")
        venv_py = pathlib.Path("/tmp/skylla-venv/bin/python")
        py = str(venv_py) if venv_py.is_file() else sys.executable
        subprocess.run(
            [py, str(ROOT / "tools" / "render_release_trees.py"), "--out", "build/release-art", "--tags", tag],
            cwd=ROOT,
            check=True,
        )
        generated = ROOT / "build" / "release-art" / f"skylla-{tag}-constellation.png"
        poster.parent.mkdir(parents=True, exist_ok=True)
        poster.write_bytes(generated.read_bytes())
    return poster


def _release_assets(tag: str) -> list[dict]:
    return json.loads(subprocess.check_output(
        ["gh", "release", "view", tag, "--json", "assets"], cwd=ROOT, text=True))["assets"]


def _release_body(tag: str) -> str:
    return json.loads(subprocess.check_output(
        ["gh", "release", "view", tag, "--json", "body"], cwd=ROOT, text=True))["body"]


def strip_from_release(tag: str) -> None:
    """Delete the poster asset and the embedded image from one live GitHub release."""
    asset = release_asset_name(tag)
    if any(a.get("name") == asset for a in _release_assets(tag)):
        subprocess.run(["gh", "release", "delete-asset", tag, asset, "--yes"], cwd=ROOT, check=True)
        print(f"{tag}: deleted asset {asset}")
    body = _release_body(tag)
    stripped = strip_image_from_body(body)
    if stripped != body:
        with tempfile.NamedTemporaryFile("w", suffix=".md", delete=False, encoding="utf-8") as handle:
            handle.write(stripped)
            path = handle.name
        subprocess.run(["gh", "release", "edit", tag, "--notes-file", path], cwd=ROOT, check=True)
        print(f"{tag}: removed embedded poster from the release body")


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--tags", nargs="*", default=DEFAULT_TAGS)
    ap.add_argument("--render-missing", action="store_true",
                    help="Render any missing docs/art/posters/<tag>.png")
    ap.add_argument("--verify", action="store_true",
                    help="Exit 1 if a released tag has no poster in docs/art/posters/")
    ap.add_argument("--strip-from-releases", action="store_true",
                    help="Delete the poster asset and the embedded image from the live GitHub releases")
    args = ap.parse_args()

    if args.verify:
        missing = [tag for tag in args.tags if not poster_path(tag).is_file()]
        for tag in missing:
            print(f"error: {tag}: missing {poster_path(tag).relative_to(ROOT)}", file=sys.stderr)
        return 1 if missing else 0

    if args.strip_from_releases:
        for tag in args.tags:
            strip_from_release(tag)
        return 0

    for tag in args.tags:
        poster = ensure_poster(tag, args.render_missing)
        print(f"{tag}: {poster.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
