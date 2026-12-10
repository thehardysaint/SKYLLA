# Publish checklist

Copy this into the release PR description, or tick through it in place. Anything unchecked is a reason not to
publish.

## Before the GitHub release

- [ ] `mod_version` in `gradle.properties` equals the version in the tag name.
- [ ] `releases/v<version>/release-notes.md` exists and starts with `## [<version>] - YYYY-MM-DD`.
- [ ] The changelog follows the house style: categorised `###` sections with verb-led bullets, a
      `### Downloads` list near the end, and a closing `Production release.` or `Pre-release.` line.
- [ ] `CHANGELOG.md` has a new entry for this version at the top, newest first.
- [ ] The poster line is the second block and points at `.../releases/download/v<version>/skylla-v<version>-constellation.png`.
- [ ] `python3 tools/check_static.py` passes locally.
- [ ] `python3 tools/sync_release_platforms.py --check` passes (store copy is not stale).
- [ ] The Build workflow is green and GameTests report the expected count (`--expected` in `.github/workflows/`).
- [ ] `releases/v<version>/constellation.png` is the poster you want on the release page.
- [ ] `python3 tools/sync_release_platforms.py --all` ran **after** the last changelog edit.

## After the GitHub release

- [ ] Release is published (not a draft), the poster is embedded at the top, and one jar per loader plus
      the poster are attached: `skylla-<version>-{forge,neoforge,fabric}-1.20.1.jar` and
      `skylla-v<version>-constellation.png`. No checksum file.
- [ ] `main` is green after the merge and the tag points at the merge commit.

## CurseForge

- [ ] `store/curseforge/upload.md` open, jar downloaded from the release page.
- [ ] Version name matches `SKYLLA <version>`.
- [ ] Game version `1.20.1`, mod loader **Forge**, environment **Client and server**.
- [ ] Changelog pasted from `store/curseforge/<version>-changelog.md` and previewed in the editor.
- [ ] Preview image attached; project logo unchanged unless the art changed.
- [ ] Published, then the live page opened and the changelog confirmed to render.

## Modrinth

- [ ] `store/modrinth/upload.md` open, jar downloaded from the release page.
- [ ] Version number `<version>`, channel **Release**, loaders **Forge**, game version `1.20.1`.
- [ ] Changelog pasted from `store/modrinth/<version>-changelog.md`.
- [ ] Dependencies set: Minecraft `1.20.1` and Forge `>= 47.4.27` (required).
- [ ] Published, then the live version page opened and the changelog confirmed to render.

## Afterwards

- [ ] `store/links.md` updated with any platform file IDs you want to keep stable.
- [ ] Announcement or Discord post links to all three listings.
- [ ] `docs/DEVLOG.md` records the run IDs and the store publication.
