#!/usr/bin/env python3
"""Upload each release's constellation poster as a GitHub Release asset and embed it in the release body.

Standard-library only (no Pillow needed unless --render-missing is used).

  python3 tools/sync_release_art.py --update-notes-files          # embed links in releases/<tag>/release-notes.md
  python3 tools/sync_release_art.py --upload                      # gh release upload + gh release edit (live GitHub)
  python3 tools/sync_release_art.py --tags v0.2.3 --render-missing --upload

Idempotent: existing constellation image lines for the tag are replaced, and all original release-note
content is preserved verbatim below the release H1 heading.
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
DEFAULT_TAGS = ["v0.0.1", "v0.0.2", "v0.0.3", "v0.1.0", "v0.1.1", "v0.2.0", "v0.2.1", "v0.2.2", "v0.2.3", "v0.2.4", "v0.2.5", "v0.3.0"]


def asset_name(tag: str) -> str:
    return f"skylla-{tag}-constellation.png"


def asset_url(tag: str) -> str:
    return f"https://github.com/{REPO}/releases/download/{tag}/{asset_name(tag)}"


def embed_image_in_notes(body: str, tag: str) -> str:
    url = asset_url(tag)
    block = f"![SKYLLA {tag} — Rune Constellation & Skill Tree]({url})"

    # Remove any prior embed for this asset so re-runs never duplicate or drift.
    lines = body.replace("\r\n", "\n").split("\n")
    cleaned: list[str] = []
    for line in lines:
        if url in line and line.lstrip().startswith("!["):
            continue
        cleaned.append(line)
    # Collapse 3+ consecutive blank lines introduced near the top.
    collapsed: list[str] = []
    for line in cleaned:
        if line == "" and len(collapsed) >= 2 and collapsed[-1] == "" and collapsed[-2] == "":
            continue
        collapsed.append(line)

    insert_at = 1 if collapsed and collapsed[0].startswith("# ") else 0
    if insert_at == 1:
        while insert_at < len(collapsed) and collapsed[insert_at] == "":
            insert_at += 1
        new_lines = [collapsed[0], "", block, ""] + collapsed[insert_at:]
    else:
        while collapsed and collapsed[0] == "":
            collapsed.pop(0)
        new_lines = [block, ""] + collapsed
    return "\n".join(new_lines).rstrip("\n") + "\n"


def ensure_poster(tag: str, render_missing: bool) -> pathlib.Path:
    poster = ROOT / "releases" / tag / "constellation.png"
    if not poster.is_file():
        if not render_missing:
            raise FileNotFoundError(f"Missing {poster}; pass --render-missing to generate it")
        venv_py = pathlib.Path("/tmp/skylla-venv/bin/python")
        py = str(venv_py) if venv_py.is_file() else sys.executable
        subprocess.run(
            [py, str(ROOT / "tools" / "render_release_trees.py"), "--out", "build/release-art", "--tags", tag],
            cwd=ROOT,
            check=True,
        )
        generated = ROOT / "build" / "release-art" / asset_name(tag)
        poster.parent.mkdir(parents=True, exist_ok=True)
        poster.write_bytes(generated.read_bytes())
    return poster


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--tags", nargs="*", default=DEFAULT_TAGS)
    ap.add_argument("--upload", action="store_true", help="Upload asset & update live GitHub release body via gh")
    ap.add_argument("--update-notes-files", action="store_true", help="Also update releases/<tag>/release-notes.md")
    ap.add_argument("--render-missing", action="store_true", help="Render releases/<tag>/constellation.png if absent")
    args = ap.parse_args()

    for tag in args.tags:
        poster = ensure_poster(tag, args.render_missing)
        notes_path = ROOT / "releases" / tag / "release-notes.md"
        if args.update_notes_files:
            if not notes_path.is_file():
                raise FileNotFoundError(notes_path)
            original = notes_path.read_text(encoding="utf-8")
            updated = embed_image_in_notes(original, tag)
            if updated != original:
                notes_path.write_text(updated, encoding="utf-8")
                print(f"Updated {notes_path.relative_to(ROOT)}")

        if args.upload:
            # `gh release upload path#label` sets a display label, NOT the asset filename.
            # Stage under the real versioned filename so download URLs & user downloads match.
            with tempfile.TemporaryDirectory(prefix="skylla_art_") as tmpdir:
                staged = pathlib.Path(tmpdir) / asset_name(tag)
                staged.write_bytes(poster.read_bytes())
                subprocess.run(["gh", "release", "upload", tag, str(staged), "--clobber"], cwd=ROOT, check=True)

            assets = json.loads(subprocess.check_output(
                ["gh", "release", "view", tag, "--json", "assets"], cwd=ROOT, text=True
            ))["assets"]
            if any(a.get("name") == "constellation.png" for a in assets):
                subprocess.run(
                    ["gh", "release", "delete-asset", tag, "constellation.png", "--yes"],
                    cwd=ROOT,
                    check=True,
                )

            info = json.loads(subprocess.check_output(
                ["gh", "release", "view", tag, "--json", "body"], cwd=ROOT, text=True
            ))
            live_body = info["body"]
            new_body = embed_image_in_notes(live_body, tag)
            if new_body.strip() != live_body.strip():
                with tempfile.NamedTemporaryFile("w", suffix=".md", encoding="utf-8", delete=False) as tf:
                    tf.write(new_body)
                    tmp_name = tf.name
                try:
                    subprocess.run(["gh", "release", "edit", tag, "--notes-file", tmp_name], cwd=ROOT, check=True)
                finally:
                    pathlib.Path(tmp_name).unlink(missing_ok=True)
            print(f"Published & embedded {asset_name(tag)} on release {tag}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
