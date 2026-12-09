# CurseForge upload sheet — 0.3.2

Generated from the newest GitHub release by `tools/sync_release_platforms.py`. Every value below is
copied from the repository, so the only things left are the platform's own dropdowns.

## 1. The file

- **Upload this file:** `skylla-0.3.2-forge-1.20.1.jar`
- **Download it from:** https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.2/skylla-0.3.2-forge-1.20.1.jar
- **Checksum:** `skylla-0.3.2-forge-1.20.1.jar.sha256` sits beside the jar on the same release page.
- **Preview image for the file/page:** `skylla-v0.3.2-constellation.png` (3200×1800) on the same release.

## 2. Fields to fill

| Field | Value |
| :--- | :--- |
| Version name / title | `SKYLLA 0.3.2 — Whole-Line Forge` |
| Version number | `0.3.2` |
| Release type | Release (use Beta only for hotfixes you want flagged) |
| Changelog | paste `store/curseforge/0.3.2-changelog.md` |

## 3. Compatibility dropdowns

| Dropdown | Selection |
| :--- | :--- |
| Game version | `1.20.1` |
| Mod loader | Forge |
| Forge version | leave empty / "all" — the jar declares `forge_version_range=[47,)` |
| Environment / side | Client and server (required on both) |
| Java | 17 |

## 4. Dependencies

| Dependency | Type | Version |
| :--- | :--- | :--- |
| Minecraft | required | `1.20.1` |
| Minecraft Forge | required | `>= 47` (built on `47.4.29`, tested on `47.0.0` through `47.4.29`) |

No library mods, no Fabric/NeoForge variants, no optional dependencies.

## 5. Before you publish

- [ ] Jar downloads and unzips (a jar is a zip — sanity check it once).
- [ ] Version string in the jar matches `0.3.2` (`mods.toml`).
- [ ] Changelog pasted and previewed in the store editor.
- [ ] Preview image attached (poster for the page, logo already set on the project).
- [ ] Game version and loader selected — wrong loader is the #1 upload mistake.

## 6. After you publish

- [ ] Open the live CurseForge page and confirm the changelog renders.
- [ ] Copy the platform file ID into `store/links.md` if you want stable permalinks.
- [ ] Announce it: `GitHub v0.3.2` · https://www.curseforge.com/minecraft/mc-mods/skylla · https://modrinth.com/mod/skylla

_Source of truth: `releases/v0.3.2/release-notes.md`. Regenerate with_
`python3 tools/sync_release_platforms.py --all`.
