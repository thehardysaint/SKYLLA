#!/usr/bin/env python3
"""Generate store-ready release copy (CurseForge & Modrinth) from the canonical GitHub changelogs.

`releases/<tag>/release-notes.md` stays the single source of truth for a release. This script derives
three things from it, so nothing has to be written twice and nothing can drift:

  store/curseforge/<version>-changelog.md   paste-in changelog (CurseForge "Changelog" field)
  store/modrinth/<version>-changelog.md     paste-in changelog (Modrinth version "Changelog" field)
  store/github/<version>-changelog.md       frozen snapshot of what the GitHub release published
  store/links.md                            every release's download / notes / compare shortcut

It also mirrors the long project description into both store editors:

  store/curseforge/project-description.md   (from docs/CURSEFORGE.md)
  store/modrinth/project-body.md            (from docs/CURSEFORGE.md)

Why the store copy is not a straight copy: CurseForge and Modrinth render inside their own page frame, so
Markdown `#` headings, GitHub compare links and long tables look wrong there. The store renderer drops the
heading ladder in favour of bold lead-ins, flattens tables into bullets (store editors render tables
inconsistently), drops the heading ladder, and appends install/links blocks that store
pages expect.

Standard library only. Usage:

  python3 tools/sync_release_platforms.py                # newest tag only
  python3 tools/sync_release_platforms.py --tags v0.3.0 v0.2.5
  python3 tools/sync_release_platforms.py --all
  python3 tools/sync_release_platforms.py --check        # exit 1 if any generated file is stale
"""
from __future__ import annotations

import argparse
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
REPO = "thehardysaint/SKYLLA"
REPO_URL = f"https://github.com/{REPO}"
STORE = ROOT / "store"

MOD_NAME = "SKYLLA"
TAGLINE = "Discover. Collect. Empower. Transcend."
MODRINTH_URL = f"https://modrinth.com/mod/skylla"
CURSEFORGE_URL = f"https://www.curseforge.com/minecraft/mc-mods/skylla"

DISPLAY_NAMES = {
    "Added": "Added",
    "Changed": "Changed",
    "Fixed": "Fixed",
    "Removed": "Removed",
    "Optimized": "Optimized",
    "⚠ Breaking changes": "⚠ Breaking changes",
    "Breaking changes": "⚠ Breaking changes",
    "Downloads": "Downloads",
    "Download": "Downloads",
    "Notes": "Notes",
    "Upgrading": "Installing & upgrading",
    "Verification": "How this build was tested",
}

IMAGE_RE = re.compile(r"^\s*!\[")
TABLE_DIVIDER_RE = re.compile(r"^\|[\s:|-]+\|?\s*$")
HEADING_RE = re.compile(r"^(#{2,4})\s+(.*)$")
# Current heading: `## [0.3.5] - 2026-12-10`. Every release from 0.3.5 onwards uses it.
TITLE_RE = re.compile(
    r"^##\s+\[(?P<version>[0-9][^\]]*)\]\s*[-–—]\s*(?P<date>[0-9]{4}-[0-9]{2}-[0-9]{2})\s*$"
)
# Historical heading (0.0.1 – 0.3.4): `## [0.3.4 · Third Loader](compare) (2026-12-06)`.
LEGACY_TITLE_RE = re.compile(
    r"^##\s+\[(?P<version>[0-9][^\]]*)\](?:\((?P<compare>[^)]+)\))?\s*\((?P<date>[0-9-]+)\)"
)
STATUS_RE = re.compile(r"^\s*(?:Production release|Pre-release)\.\s*$")


# --------------------------------------------------------------------------------------- parsing


def release_tags() -> list[str]:
    tags = [p.name for p in (ROOT / "releases").iterdir() if (p / "release-notes.md").is_file()]
    return sorted(tags, key=lambda t: [int(x) if x.isdigit() else x for x in re.split(r"[.\-]", t.lstrip("v"))])


def read_notes(tag: str) -> str:
    return (ROOT / "releases" / tag / "release-notes.md").read_text(encoding="utf-8")


def parse(text: str) -> tuple[dict, list[tuple[int, str, list[str]]]]:
    """Split a changelog into (title metadata, ordered blocks).

    Blocks are (level, title, lines) where level is 2 for a `###` section and 3 for a `####` subsection.
    Content before the first heading is attached to a synthetic block titled "".
    """
    meta: dict = {"version": "", "date": "", "compare": "", "intro": [], "status": ""}
    blocks: list[tuple[int, str, list[str]]] = []
    current: tuple[int, str, list[str]] | None = None
    seen_heading = False

    for raw in text.replace("\r\n", "\n").split("\n"):
        if IMAGE_RE.match(raw):
            continue
        if not seen_heading:
            title = TITLE_RE.match(raw) or LEGACY_TITLE_RE.match(raw)
            if title:
                meta["version"] = title.group("version").strip()
                meta["date"] = title.group("date")
                meta["compare"] = (title.groupdict().get("compare") or "")
                seen_heading = True
                continue
        heading = HEADING_RE.match(raw)
        if heading:
            level = len(heading.group(1))
            if level == 2 and not seen_heading:
                # Legacy "# SKYLLA v0.2.5 — ..." heading.
                meta["version"] = re.sub(r"^SKYLLA\s+", "", heading.group(2)).strip()
                seen_heading = True
                continue
            if level in (3, 4):
                seen_heading = True
                current = (2 if level == 3 else 3, heading.group(2).strip(), [])
                blocks.append(current)
                continue
            continue
        if current is None:
            meta["intro"].append(raw)
        else:
            current[2].append(raw)

    trimmed = []
    for level, title, lines in blocks:
        body = list(lines)
        while body and not body[0].strip():
            body.pop(0)
        while body and not body[-1].strip():
            body.pop()
        if body or title:
            trimmed.append((level, title, body))
    return meta, trimmed


def split_trailing_footer(lines: list[str]) -> tuple[list[str], list[str]]:
    """Peel GitHub-only footer lines (`Full changelog: ...`) off the last block."""
    body = list(lines)
    footer: list[str] = []
    while body and (not body[-1].strip() or body[-1].lstrip().startswith("**Full changelog:**")):
        if body[-1].lstrip().startswith("**Full changelog:**"):
            footer.append(body.pop())
        else:
            body.pop()
    return body, footer


# ------------------------------------------------------------------------------------ rendering


IDENTITY_HEADERS = {"category", "family", "rune", "chest", "name", "feature", "tier", "item"}


def _emphasize(cell: str) -> str:
    """Bold a cell unless it already carries emphasis, so store bullet leads never double-bold."""
    cell = cell.strip()
    if "**" in cell or "*" in cell or cell.startswith("`"):
        return cell
    return f"**{cell}**"


def flatten_table(rows: list[str]) -> list[str]:
    """Turn a Markdown table into a bullet per row — store changelog editors render tables poorly."""
    cells: list[list[str]] = []
    for row in rows:
        if TABLE_DIVIDER_RE.match(row):
            continue
        parts = [cell.strip() for cell in row.strip().strip("|").split("|")]
        cells.append(parts)
    if len(cells) < 2:
        return rows

    header, body = cells[0], cells[1:]
    out = []
    for parts in body:
        if not any(parts):
            continue
        # Merge short identity columns (Category + Family, Rune + Category, ...) into one lead.
        merged = 1
        while (
            merged < min(2, len(parts) - 1)
            and merged < len(header)
            and header[merged].strip().lower() in IDENTITY_HEADERS
        ):
            merged += 1
        lead = " · ".join(cell for cell in parts[:merged] if cell)
        rest = []
        for index, (name, value) in enumerate(zip(header[merged:], parts[merged:]), start=merged):
            value = value.strip()
            if not value or value in {"—", "-", "–"}:
                continue
            rest.append(f"{name}: {value}" if name else value)
        line = f"- {_emphasize(lead)}"
        if rest:
            line += " — " + " · ".join(rest)
        out.append(line)
    return out


def convert_body(lines: list[str], platform: str) -> list[str]:
    out: list[str] = []
    table: list[str] = []
    fence = False

    def flush_table() -> None:
        if table:
            out.extend(flatten_table(table))
            table.clear()

    for line in lines:
        stripped = line.strip()
        if stripped.startswith("```"):
            flush_table()
            fence = not fence
            out.append(line)
            continue
        if fence:
            out.append(line)
            continue
        if stripped.startswith("|"):
            table.append(line)
            continue
        flush_table()
        if stripped.startswith("**Full changelog:**"):
            continue
        out.append(line)
    flush_table()

    while out and not out[-1].strip():
        out.pop()
    return out


# What each release actually shipped. The store header must never claim a loader that has no jar.
LOADERS_ONLY_FORGE = "Forge 47.x (any 1.20.1 build)"
LOADERS_FORGE_OLD = "Forge 47.4.27+"
LOADERS_FORGE_NEOFORGE = "Forge 47.x (any 1.20.1 build) · NeoForge 47.1.x"
LOADERS_ALL = "Forge 47.x (any 1.20.1 build) · NeoForge 47.1.60+ · Fabric 0.15.6+ + Fabric API"


def _version_tuple(tag: str) -> tuple[int, ...]:
    return tuple(int(part) for part in tag.lstrip("v").split(".") if part.isdigit())


def loaders_for(tag: str) -> str:
    version = _version_tuple(tag)
    if version < (0, 3, 2):
        return LOADERS_FORGE_OLD
    if version < (0, 3, 3):
        return LOADERS_ONLY_FORGE
    if version < (0, 3, 4):
        return LOADERS_FORGE_NEOFORGE
    return LOADERS_ALL


def store_header(meta: dict, tag: str) -> list[str]:
    version = tag.lstrip("v")
    name = f"{MOD_NAME} {version}"
    line = f"**{name}** · Minecraft 1.20.1 · {loaders_for(tag)} · Java 17 · Client & Server"
    if meta.get("date"):
        line += f" · {meta['date']}"
    return [line, ""]


def render_store_changelog(tag: str, platform: str) -> str:
    meta, blocks = parse(read_notes(tag))
    out = store_header(meta, tag)

    intro = list(meta["intro"])
    while intro and not intro[0].strip():
        intro.pop(0)
    while intro and not intro[-1].strip():
        intro.pop()
    if intro:
        out.extend(convert_body(intro, platform))
        out.append("")

    for index, (level, title, lines) in enumerate(blocks):
        body, footer = split_trailing_footer(lines)
        if title in {"Upgrading", "Verification", "Downloads"}:
            # Both are re-issued at the end in store-friendly form.
            continue
        display = DISPLAY_NAMES.get(title, title)
        body = convert_body(_strip_status(body), platform)
        if not body:
            continue
        if level == 2:
            if index:
                out.append("---")
                out.append("")
            out.append(f"**✦ {display}**")
        else:
            out.append(f"**{display}**")
        out.append("")
        out.extend(body)
        out.append("")

    downloads = _section_lines(blocks, "Downloads")
    if downloads:
        out.extend(["---", "", "**Downloads**", ""])
        out.extend(downloads)
        out.append("")

    upgrading = _section_lines(blocks, "Upgrading")
    if upgrading:
        out.extend(["---", "", "**Installing & upgrading**", ""])
        out.extend(convert_body(upgrading, platform))
        out.append("")

    verification = _section_lines(blocks, "Verification")
    if verification:
        out.extend(["---", "", "**How this build was tested**", ""])
        out.extend(convert_body(verification, platform))
        out.append("")

    out.extend(store_footer(tag))
    return "\n".join(out).rstrip("\n") + "\n"


def _strip_status(lines: list[str]) -> list[str]:
    """Drop the trailing `Production release.` / `Pre-release.` sign-off.

    It exists so a GitHub release states its own status, but a store version already has a release
    type, so repeating it between the downloads and the links block only reads as stray text.
    """
    return [line for line in lines if not STATUS_RE.match(line)]


def _section_lines(blocks, name: str) -> list[str]:
    for _level, title, lines in blocks:
        if title == name:
            body, _ = split_trailing_footer(lines)
            return convert_body(_strip_status(body), "store")
    return []


# One jar per loader since 0.3.3 (two since 0.3.3, three since 0.3.4). Keep the list here so every
# generated surface (links table, upload sheets) stays in step; a stale jar name would point users at
# a download that does not exist. History is 0.0.1–0.3.2 forge only, 0.3.3 forge+neoforge.
LOADER_LABELS = {
    "forge": "Forge 47.x (any 1.20.1 build)",
    "neoforge": "NeoForge 47.1.x (1.20.1)",
    "fabric": "Fabric Loader 0.15.6+ + Fabric API (1.20.1)",
}
LOADER_TITLES = {"forge": "Forge", "neoforge": "NeoForge", "fabric": "Fabric"}
LOADER_RANGES = {
    "forge": "`[47,)` — any 1.20.1 Forge build",
    "neoforge": "`[47.1.60,)` — every NeoForge 1.20.1 build that boots (47.1.60 is the first)",
    "fabric": "Minecraft `~1.20.1`; needs Fabric Loader 0.15.6+ and Fabric API",
}


def loaders_for_version(version: str) -> tuple[str, ...]:
    parsed = _version_tuple(f"v{version}")
    if parsed < (0, 3, 3):
        return ("forge",)
    if parsed < (0, 3, 4):
        return ("forge", "neoforge")
    return ("forge", "neoforge", "fabric")


def jar_names(version: str) -> list[str]:
    return [f"skylla-{version}-{loader}-1.20.1.jar" for loader in loaders_for_version(version)]


def primary_jar(version: str) -> str:
    return jar_names(version)[0]


def store_footer(tag: str) -> list[str]:
    return [
        "---",
        "",
        "**Links**",
        "",
        f"- GitHub release (one jar per loader): {REPO_URL}/releases/tag/{tag}",
        f"- Constellation poster: {REPO_URL}/blob/main/docs/art/posters/{tag}.png",
        f"- Source & full changelog: {REPO_URL}",
        f"- Report an issue: {REPO_URL}/issues",
        f"- Every version: {REPO_URL}/releases",
    ]


# -------------------------------------------------------------------------- project page mirrors


def _strip_html_comments(text: str) -> str:
    return re.sub(r"<!--.*?-->\n?", "", text, flags=re.DOTALL)


def render_project_body(platform: str) -> str:
    """Mirror the canonical store description (docs/CURSEFORGE.md) into a platform body.

    CurseForge already owns the title, logo and tagline fields, so its description only needs the
    stripped Markdown. Modrinth renders the body as the page itself, so it gets a self-contained
    title, tagline and intro before the same content.
    """
    source = _strip_html_comments((ROOT / "docs" / "CURSEFORGE.md").read_text(encoding="utf-8"))
    source = re.sub(r"\n{3,}", "\n\n", source).strip()

    if platform == "curseforge":
        return source.rstrip("\n") + "\n"

    body = source
    body = re.sub(r"^!\[SKYLLA\]\([^)]*\)\n+", "", body)          # logo (lives in the project icon slot)
    body = re.sub(r"^#\s+SKYLLA[^\n]*\n+", "", body)                # page title
    body = re.sub(r"^>\s*\*Discover[^\n]*\n+", "", body)            # tagline (re-added below)
    header = [
        f"# {MOD_NAME}",
        "",
        f"**{TAGLINE}**",
        "",
        "*A vanilla+ rune collection, ability, discovery and runic economy mod for Minecraft 1.20.1 "
        "(Forge). Required on both client and server.*",
        "",
    ]
    return "\n".join(header) + "\n" + body.lstrip("\n").rstrip("\n") + "\n"


# ----------------------------------------------------------------------------------- links index


def render_links() -> str:
    tags = release_tags()
    latest = tags[-1]
    version = latest.lstrip("v")
    jar = primary_jar(version)

    lines = [
        f"# {MOD_NAME} — release shortcuts",
        "",
        "Every download, changelog and store link for SKYLLA in one place. Generated by",
        "`tools/sync_release_platforms.py` — edit the script, not this file.",
        "",
        f"## Latest — {latest}",
        "",
        "| What | Shortcut |",
        "| :--- | :--- |",
        f"| Download jar | <{REPO_URL}/releases/download/{latest}/{jar}> |",
        f"| Poster (3200×1800) | [`docs/art/posters/{latest}.png`](../docs/art/posters/{latest}.png) |",
        f"| GitHub release | <{REPO_URL}/releases/tag/{latest}> |",
        f"| Changelog (repo) | [`releases/{latest}/release-notes.md`](../releases/{latest}/release-notes.md) |",
        f"| CurseForge changelog copy | [`store/curseforge/{version}-changelog.md`](curseforge/{version}-changelog.md) |",
        f"| Modrinth changelog copy | [`store/modrinth/{version}-changelog.md`](modrinth/{version}-changelog.md) |",
        "",
        "### Paste-in commands",
        "",
        "```bash",
        "# Re-render every store copy after editing releases/<tag>/release-notes.md",
        "python3 tools/sync_release_platforms.py --all",
        "",
        "# Fail loudly instead of silently shipping stale store copy",
        "python3 tools/sync_release_platforms.py --check",
        "```",
        "",
        "### Store listings",
        "",
        "| Platform | Listing | Project body source |",
        "| :--- | :--- | :--- |",
        f"| CurseForge | <{CURSEFORGE_URL}> | [`store/curseforge/project-description.md`](curseforge/project-description.md) |",
        f"| Modrinth | <{MODRINTH_URL}> | [`store/modrinth/project-body.md`](modrinth/project-body.md) |",
        f"| GitHub | <{REPO_URL}> | [`README.md`](../README.md) |",
        "",
        "## All releases",
        "",
        "| Version | Released | Changelog | Download | CurseForge | Modrinth |",
        "| :--- | :--- | :--- | :--- | :--- | :--- |",
    ]

    for tag in reversed(tags):
        meta, _blocks = parse(read_notes(tag))
        ver = tag.lstrip("v")
        lines.append(
            f"| **{ver}** | {meta.get('date') or '—'} "
            f"| [GitHub](../releases/{tag}/release-notes.md) · "
            f"[CF](curseforge/{ver}-changelog.md) · "
            f"[MR](modrinth/{ver}-changelog.md) "
            f"| " + " · ".join(
                f"[`{name}`]({REPO_URL}/releases/download/{tag}/{name})" for name in jar_names(ver)
            ) + " "
            f"| <{CURSEFORGE_URL}/files/{ver}> "
            f"| <{MODRINTH_URL}/version/{ver}> |"
        )

    lines.extend(
        [
            "",
            "> CurseForge and Modrinth assign their own file IDs, so the `/files/<version>` and",
            "> `/version/<version>` links above are version-shaped shortcuts: they work once that exact",
            "> version string has been published on the platform. Swap in the real file ID from the",
            "> platform dashboard if you prefer stable permalinks.",
            "",
            "## Preview on GitHub",
            "",
            "A rendered preview of every store copy lives under `store/preview/` (generated with the same",
            "script), so you can eyeball a changelog in the browser before pasting it into a store editor.",
            "",
        ]
    )
    return "\n".join(lines)


# --------------------------------------------------------------------------------------- preview

MD_ESCAPE = {"&": "&amp;", "<": "&lt;", ">": "&gt;"}


def _esc(text: str) -> str:
    for raw, safe in MD_ESCAPE.items():
        text = text.replace(raw, safe)
    return text


def _inline(text: str) -> str:
    text = _esc(text)
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    text = re.sub(r"!\[([^\]]*)\]\(([^)]+)\)", r'<img alt="\1" src="\2">', text)
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r'<a href="\2">\1</a>', text)
    text = re.sub(r"&lt;(https?://[^&]+?)&gt;", r'<a href="\1">\1</a>', text)
    text = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", text)
    text = re.sub(r"(^|[^*])\*([^*\n]+)\*(?!\*)", r"\1<em>\2</em>", text)
    return text


def md_to_html(markdown: str) -> str:
    """Render the Markdown subset the changelogs use into HTML for the local store preview."""
    out: list[str] = []
    in_list = False
    fence = False

    def close_list() -> None:
        nonlocal in_list
        if in_list:
            out.append("</ul>")
            in_list = False

    for raw in markdown.replace("\r\n", "\n").split("\n"):
        line = raw.rstrip()
        if line.strip().startswith("```"):
            close_list()
            out.append("<pre><code>" if not fence else "</code></pre>")
            fence = not fence
            continue
        if fence:
            out.append(_esc(raw))
            continue
        if not line.strip():
            close_list()
            continue
        if line.strip() == "---":
            close_list()
            out.append("<hr>")
            continue
        heading = re.match(r"^(#{1,4})\s+(.*)$", line)
        if heading:
            close_list()
            level = min(len(heading.group(1)) + 1, 5)
            out.append(f"<h{level}>{_inline(heading.group(2))}</h{level}>")
            continue
        if line.lstrip().startswith(">"):
            close_list()
            out.append(f"<blockquote>{_inline(line.lstrip()[1:].strip())}</blockquote>")
            continue
        bullet = re.match(r"^(\s*)-\s+(.*)$", line)
        if bullet:
            if not in_list:
                out.append("<ul>")
                in_list = True
            indent = " class=\"nested\"" if len(bullet.group(1)) >= 2 else ""
            out.append(f"<li{indent}>{_inline(bullet.group(2))}</li>")
            continue
        close_list()
        out.append(f"<p>{_inline(line.strip())}</p>")

    close_list()
    if fence:
        out.append("</code></pre>")
    return "\n".join(out)


PREVIEW_STYLE = """
:root { color-scheme: dark; }
* { box-sizing: border-box; }
body { margin: 0; background: #0b0d14; color: #d8dbe6; font: 15px/1.65 -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; }
header.bar { position: sticky; top: 0; z-index: 5; display: flex; gap: 18px; align-items: baseline;
  padding: 14px 24px; background: rgba(11,13,20,.92); border-bottom: 1px solid #1e2333; backdrop-filter: blur(8px); }
header.bar b { color: #f4f6ff; letter-spacing: .12em; font-size: 13px; }
header.bar span { color: #6f7a96; font-size: 12px; }
header.bar nav { margin-left: auto; display: flex; gap: 10px; }
header.bar a { color: #9fb2ff; text-decoration: none; font-size: 12px; border: 1px solid #232a3d; padding: 4px 10px; border-radius: 999px; }
header.bar a.on { background: #1b2340; color: #cfd8ff; border-color: #33406b; }
.wrap { max-width: 780px; margin: 0 auto; padding: 28px 24px 80px; }
.panel { background: #10131d; border: 1px solid #1c2233; border-radius: 14px; padding: 26px 28px; margin-bottom: 26px; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; margin: 0 0 22px; }
.chips a { color: #b9c4e6; text-decoration: none; font-size: 12px; background: #151a28; border: 1px solid #232a3d;
  border-radius: 999px; padding: 5px 11px; }
.chips a:hover { border-color: #3b4a7a; color: #fff; }
h1, h2, h3, h4, h5 { color: #f1f4ff; line-height: 1.3; }
h1 { font-size: 26px; margin: 0 0 6px; }
h2 { font-size: 20px; margin: 26px 0 10px; }
h3 { font-size: 15px; letter-spacing: .04em; text-transform: uppercase; color: #8ea2ff; margin: 26px 0 8px; }
h4 { font-size: 14px; color: #b9c4e6; margin: 20px 0 6px; }
p { margin: 10px 0; }
a { color: #8fb0ff; }
ul { margin: 8px 0 8px 18px; padding: 0; }
li { margin: 5px 0; }
li.nested { margin-left: 16px; list-style: circle; color: #c3cade; }
code { font: 12.5px/1.5 ui-monospace, SFMono-Regular, Menlo, monospace; background: #1a2033; color: #cfe0ff;
  padding: 1.5px 5px; border-radius: 5px; }
pre { background: #0c1018; border: 1px solid #1c2233; border-radius: 10px; padding: 14px 16px; overflow-x: auto; }
pre code { background: none; padding: 0; }
hr { border: 0; border-top: 1px solid #1c2233; margin: 24px 0; }
blockquote { margin: 14px 0; padding: 2px 0 2px 14px; border-left: 3px solid #2f3a5c; color: #aab4cd; }
img { max-width: 100%; border-radius: 10px; display: block; margin: 16px 0; }
strong { color: #f4f6ff; }
.version { margin-bottom: 30px; }
.version > summary { cursor: pointer; font-size: 15px; color: #cdd6f4; padding: 12px 0; }
.version > summary::marker { color: #4a5680; }
.meta { color: #6f7a96; font-size: 12px; }
"""


def _preview_page(title: str, body: str, platform: str) -> str:
    nav = []
    for slug, label in (("curseforge", "CurseForge"), ("modrinth", "Modrinth"), ("index", "Overview")):
        if slug == "index":
            continue
        cls = ' class="on"' if slug == platform else ""
        nav.append(f'<a href="{slug}.html"{cls}>{label}</a>')
    nav.append(f'<a href="{REPO_URL}/releases">GitHub</a>')
    return (
        "<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">"
        f"<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
        f"<title>{_esc(title)}</title><style>{PREVIEW_STYLE}</style></head><body>"
        f"<header class=\"bar\"><b>{MOD_NAME}</b><span>store copy preview · {platform}</span>"
        f"<nav>{''.join(nav)}</nav></header>"
        f"<div class=\"wrap\">{body}</div></body></html>\n"
    )


def render_preview(platform: str) -> str:
    tags = release_tags()
    chips = "".join(
        f'<a href="#v{tag.lstrip("v")}">{tag.lstrip("v")}</a>' for tag in reversed(tags)
    )
    blocks = []
    for tag in reversed(tags):
        text = (STORE / platform / f"{tag.lstrip('v')}-changelog.md").read_text(encoding="utf-8")
        blocks.append(
            f'<div class="version" id="v{tag.lstrip("v")}"><div class="panel">{md_to_html(text)}</div></div>'
        )
    body = (
        f"<div class=\"panel\"><h1>{MOD_NAME} — {platform} changelogs</h1>"
        f"<p class=\"meta\">Rendered from <code>store/{platform}/&lt;version&gt;-changelog.md</code>. "
        f"Copy the Markdown, not this page.</p></div>"
        f"<div class=\"chips\">{chips}</div>" + "".join(blocks)
    )
    return _preview_page(f"{MOD_NAME} — {platform} preview", body, platform)


def render_preview_index() -> str:
    tags = release_tags()
    latest = tags[-1]
    version = latest.lstrip("v")
    cards = []
    for platform, label, note in (
        ("curseforge", "CurseForge", "Paste into the CurseForge changelog field when uploading a file."),
        ("modrinth", "Modrinth", "Paste into the Modrinth version changelog field."),
    ):
        cards.append(
            f'<div class="panel"><h2>{label}</h2><p class="meta">{note}</p>'
            f'<p><a href="{platform}.html">Open preview</a> · '
            f'<code>store/{platform}/{version}-changelog.md</code></p></div>'
        )
    body = (
        f'<div class="panel"><h1>{MOD_NAME} {version}</h1>'
        f'<p class="meta">Latest release copy, rendered the way a store page will read it.</p>'
        f'<p><a href="https://github.com/{REPO}/releases/tag/{latest}">GitHub release</a> · '
        f'<a href="../links.md">All shortcuts</a> · <a href="../">Store hub</a></p></div>'
        + "".join(cards)
    )
    return _preview_page(f"{MOD_NAME} — store preview", body, "index")


# ------------------------------------------------------------------------- upload cheat sheets


def _release_title(tag: str) -> str:
    """`SKYLLA 0.3.5`. The heading carries the version and date only, so there is no codename to quote."""
    return f"{MOD_NAME} {tag.lstrip('v')}"


def render_upload_sheet(platform: str) -> str:
    tag = release_tags()[-1]
    version = tag.lstrip("v")
    meta, _blocks = parse(read_notes(tag))
    title = _release_title(tag)
    jar = primary_jar(version)
    store_changelog = f"store/{platform}/{version}-changelog.md"
    label = "CurseForge" if platform == "curseforge" else "Modrinth"

    lines = [
        f"# {label} upload sheet — {version}",
        "",
        "Generated from the newest GitHub release by `tools/sync_release_platforms.py`. Every value below is",
        "copied from the repository, so the only things left are the platform's own dropdowns.",
        "",
        "## 1. The files",
        "",
        f"{tag} ships one jar per loader. Upload them as separate files, each tagged with its own loader:",
        "",
        "| Loader | File | Declared range |",
        "| :--- | :--- | :--- |",
    ]
    for loader, name in zip(loaders_for_version(version), jar_names(version)):
        lines.append(f"| {LOADER_TITLES[loader]} | `{name}` | {LOADER_RANGES[loader]} |")
    lines += [
        "",
        f"- **Download them from:** {REPO_URL}/releases/download/{tag}/<file>",
        f"- **Preview image, if the platform asks for one:** `docs/art/posters/{tag}.png` (3200×1800, in the repo).",
        "",
        "## 2. Fields to fill",
        "",
        "| Field | Value |",
        "| :--- | :--- |",
        f"| Version name / title | `{title}` |",
        f"| Version number | `{version}` |",
        "| Release type | Release (use Beta only for hotfixes you want flagged) |",
        f"| Changelog | paste `{store_changelog}` |",
        "",
        "## 3. Compatibility dropdowns",
        "",
        "| Dropdown | Selection |",
        "| :--- | :--- |",
        "| Game version | `1.20.1` |",
        "| Mod loader | Forge for the forge jar, NeoForge for the neoforge jar, Fabric for the fabric jar (three files, three loaders) |",
        "| Forge version | leave empty / \"all\" — the jar declares `forge_version_range=[47,)` |",
        "| Environment / side | Client and server (required on both) |",
        "| Java | 17 |",
        "",
        "## 4. Dependencies",
        "",
        "| Dependency | Type | Version |",
        "| :--- | :--- | :--- |",
        "| Minecraft | required | `1.20.1` |",
        "| Minecraft Forge | required (forge + neoforge jars) | `>= 47` (built on `47.4.29`, tested on `47.0.0` through `47.4.29`) |",
        "| Fabric Loader | required (fabric jar) | `>= 0.15.6` (built and tested on 0.16.14) |",
        "| Fabric API | required (fabric jar) | `0.92.3+1.20.1` |",
        "",
        "No library mods on Forge or NeoForge. The Fabric jar needs Fabric API, which is the standard",
        "platform library and is listed as a dependency in `fabric.mod.json`.",
        "",
        "## 5. Before you publish",
        "",
        "- [ ] Jar downloads and unzips (a jar is a zip — sanity check it once).",
        f"- [ ] Version string in the jar matches `{version}` (`mods.toml` for Forge/NeoForge, `fabric.mod.json` for Fabric).",
        "- [ ] Changelog pasted and previewed in the store editor.",
        "- [ ] Preview image only if the platform requires one: use `docs/art/posters/<version>.png`.",
        "- [ ] Game version and loader selected — wrong loader is the #1 upload mistake.",
        "",
        "## 6. After you publish",
        "",
        f"- [ ] Open the live {label} page and confirm the changelog renders.",
        "- [ ] Copy the platform file ID into `store/links.md` if you want stable permalinks.",
        f"- [ ] Announce it: `GitHub {tag}` · {CURSEFORGE_URL} · {MODRINTH_URL}",
        "",
        f"_Source of truth: `releases/{tag}/release-notes.md`. Regenerate with_",
        "`python3 tools/sync_release_platforms.py --all`.",
        "",
    ]
    return "\n".join(lines)



# ---------------------------------------------------------------------------------- file planning


def plan() -> dict[pathlib.Path, str]:
    files: dict[pathlib.Path, str] = {}
    for tag in release_tags():
        version = tag.lstrip("v")
        files[STORE / "github" / f"{version}-changelog.md"] = read_notes(tag)
        files[STORE / "curseforge" / f"{version}-changelog.md"] = render_store_changelog(tag, "curseforge")
        files[STORE / "modrinth" / f"{version}-changelog.md"] = render_store_changelog(tag, "modrinth")
        for platform in ("curseforge", "modrinth"):
            path = STORE / platform / files_key(platform)
            files[path] = render_project_body(platform)
    files[STORE / "links.md"] = render_links()
    files[STORE / "curseforge" / "upload.md"] = render_upload_sheet("curseforge")
    files[STORE / "modrinth" / "upload.md"] = render_upload_sheet("modrinth")
    files[STORE / "preview" / "index.html"] = render_preview_index()
    files[STORE / "preview" / "curseforge.html"] = render_preview("curseforge")
    files[STORE / "preview" / "modrinth.html"] = render_preview("modrinth")
    return files


def files_key(platform: str) -> str:
    return "project-description.md" if platform == "curseforge" else "project-body.md"


def write_all(files: dict[pathlib.Path, str]) -> int:
    written = 0
    for path, content in sorted(files.items()):
        path.parent.mkdir(parents=True, exist_ok=True)
        if path.is_file() and path.read_text(encoding="utf-8") == content:
            continue
        path.write_text(content, encoding="utf-8")
        print(f"wrote {path.relative_to(ROOT)}")
        written += 1
    return written


def verify_all() -> list[str]:
    errors = []
    for path, content in sorted(plan().items()):
        if not path.is_file():
            errors.append(f"{path.relative_to(ROOT)}: missing (run tools/sync_release_platforms.py)")
            continue
        if path.read_text(encoding="utf-8") != content:
            errors.append(f"{path.relative_to(ROOT)}: stale (run tools/sync_release_platforms.py)")
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--tags", nargs="*", help="release tags to (re)generate, e.g. v0.3.0")
    parser.add_argument("--all", action="store_true", help="regenerate every release")
    parser.add_argument("--check", action="store_true", help="exit non-zero if any generated file is stale")
    parser.add_argument("--stats", action="store_true", help="print per-release store changelog sizes")
    args = parser.parse_args(argv)

    if args.check:
        errors = verify_all()
        for error in errors:
            print(f"error: {error}", file=sys.stderr)
        print("store copy is up to date" if not errors else f"store copy has {len(errors)} problem(s)")
        return 1 if errors else 0

    if args.all or args.tags:
        tags = release_tags() if args.all else list(args.tags)
        for tag in tags:
            if not (ROOT / "releases" / tag / "release-notes.md").is_file():
                print(f"error: no releases/{tag}/release-notes.md", file=sys.stderr)
                return 1
            version = tag.lstrip("v")
            (STORE / "github").mkdir(parents=True, exist_ok=True)
            (STORE / "curseforge").mkdir(parents=True, exist_ok=True)
            (STORE / "modrinth").mkdir(parents=True, exist_ok=True)
            write_all(
                {
                    STORE / "github" / f"{version}-changelog.md": read_notes(tag),
                    STORE / "curseforge" / f"{version}-changelog.md": render_store_changelog(tag, "curseforge"),
                    STORE / "modrinth" / f"{version}-changelog.md": render_store_changelog(tag, "modrinth"),
                }
            )
        for platform in ("curseforge", "modrinth"):
            write_all({STORE / platform / files_key(platform): render_project_body(platform)})
        write_all(
            {
                STORE / "links.md": render_links(),
                STORE / "curseforge" / "upload.md": render_upload_sheet("curseforge"),
                STORE / "modrinth" / "upload.md": render_upload_sheet("modrinth"),
                STORE / "preview" / "index.html": render_preview_index(),
                STORE / "preview" / "curseforge.html": render_preview("curseforge"),
                STORE / "preview" / "modrinth.html": render_preview("modrinth"),
            }
        )
    else:
        write_all(plan())

    if args.stats:
        print()
        for tag in release_tags():
            version = tag.lstrip("v")
            cf = (STORE / "curseforge" / f"{version}-changelog.md").read_text(encoding="utf-8")
            print(f"{tag:9s} CF {len(cf):6d} chars / {len(cf.split()):5d} words")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
