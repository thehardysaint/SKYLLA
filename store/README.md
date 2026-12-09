# SKYLLA — release & store hub

Everything needed to publish SKYLLA, kept in one place so a release never means hunting through folders.

**Latest release:** [`v0.3.0` — Constellation Ascension](https://github.com/thehardysaint/SKYLLA/releases/tag/v0.3.0) ·
Minecraft `1.20.1` · Forge `47.x` — any 1.20.1 build, 47.0.0 through 47.4.29 · Java `17` · required on client **and** server.

| I want to… | Go here |
| :--- | :--- |
| Download the current jar | [GitHub release](https://github.com/thehardysaint/SKYLLA/releases/latest) · [`store/links.md`](links.md) |
| Publish a build to CurseForge | [`store/curseforge/upload.md`](curseforge/upload.md) |
| Publish a build to Modrinth | [`store/modrinth/upload.md`](modrinth/upload.md) |
| Paste a changelog | [`store/curseforge/`](curseforge) · [`store/modrinth/`](modrinth) |
| Check how a changelog will look | [`store/preview/index.html`](preview/index.html) |
| Fill in the project page | [`store/curseforge/project-description.md`](curseforge/project-description.md) · [`store/modrinth/project-body.md`](modrinth/project-body.md) |
| Write the next release | [`store/templates/`](templates) |

---

## What lives here

```
store/
├── links.md                     every release: download, checksum, changelog, store links
├── curseforge/
│   ├── upload.md                upload sheet: file, fields, dropdowns, checklists
│   ├── <version>-changelog.md   paste-in changelog
│   └── project-description.md   the project page body
├── modrinth/
│   ├── upload.md
│   ├── <version>-changelog.md
│   └── project-body.md
├── github/
│   └── <version>-changelog.md   frozen copy of what the GitHub release published
├── preview/
│   ├── index.html               local, styled preview — open in a browser
│   ├── curseforge.html
│   └── modrinth.html
└── templates/
    ├── release-notes.md         GitHub changelog skeleton
    ├── curseforge-changelog.md  store changelog skeleton
    └── upload-checklist.md      the go/no-go list before hitting publish
```

## The one rule

`releases/<tag>/release-notes.md` is the **only** changelog anyone edits. Everything in
`store/curseforge/`, `store/modrinth/`, `store/github/`, `store/preview/` and the upload sheets is
generated from it:

```bash
python3 tools/sync_release_platforms.py --all      # regenerate everything
python3 tools/sync_release_platforms.py --check    # fail if anything is stale (safe for CI)
python3 tools/sync_release_platforms.py --stats    # per-release store copy sizes
```

Edit a store file by hand and the next sync overwrites it — that is the point. Change the GitHub
changelog, re-sync, and the store copies follow.

## Why the store changelogs look different from GitHub

GitHub owns its own page, so the release changelog uses `###` sections, `####` subsections, tables, a
poster image and compare links. CurseForge and Modrinth render changelogs inside *their* frame, where that
structure fights the page:

| GitHub changelog | Store changelog |
| :--- | :--- |
| `### Highlights` / `### Changes` headings | bold `**✦ Highlights**` lead-ins, `---` separators |
| Markdown tables | one bullet per row (`**Worn Chest** — Price: 100 · Rune Chance: 62.11% …`) |
| Poster image at the top | dropped — the store already shows a project logo and screenshot |
| `compare/v0.2.5...v0.3.0` links | dropped — store readers are not browsing the git history |
| `## [0.3.0 · …](compare) (date)` title | a plain metadata line with version, loader, and date |
| — | appended **Links** block and download-verification line |

Subsections are kept as bold labels, so the store copy still reads like a changelog rather than a wall of
text, just without a heading ladder the store editor will reflow.

## Releasing, end to end

1. Bump `mod_version` in `gradle.properties`.
2. Write `releases/v<version>/release-notes.md` (start from [`templates/release-notes.md`](templates/release-notes.md)).
3. Run `python3 tools/sync_release_platforms.py --all` and open `store/preview/index.html` to check how the
   store copy reads.
4. Push, tag `v<version>`, and let the **Release** workflow publish the GitHub release.
5. For each store, open its `upload.md`, then paste its `<version>-changelog.md`.
6. Tick through [`templates/upload-checklist.md`](templates/upload-checklist.md).

## Links

- Repository: <https://github.com/thehardysaint/SKYLLA>
- Releases: <https://github.com/thehardysaint/SKYLLA/releases>
- Issues: <https://github.com/thehardysaint/SKYLLA/issues>
- CurseForge: <https://www.curseforge.com/minecraft/mc-mods/skylla>
- Modrinth: <https://modrinth.com/mod/skylla>
