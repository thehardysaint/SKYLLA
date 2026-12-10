# Publish checklist

Copy this into the release PR description, or tick through it in place. Anything unchecked is a reason not to
publish.

## Before the GitHub release

- [ ] `mod_version` in `gradle.properties` equals the version in the tag name.
- [ ] `releases/v<version>/release-notes.md` exists and starts with `## [<version>] - YYYY-MM-DD`.
- [ ] The changelog follows the house style: categorised `###` sections with verb-led bullets, a
      `### Downloads` list near the end, and a closing `Production release.` or `Pre-release.` line.
- [ ] `CHANGELOG.md` has a new entry for this version at the top, newest first.
- [ ] `python3 tools/check_static.py` passes locally.
- [ ] `python3 tools/sync_release_platforms.py --check` passes (store copy is not stale).
- [ ] The Build workflow is green and GameTests report the expected count (`--expected` in `.github/workflows/`).
- [ ] `docs/art/posters/v<version>.png` exists and is the poster you want for this version
      (`python3 tools/sync_release_art.py --tags v<version> --verify`).
- [ ] `python3 tools/sync_release_platforms.py --all` ran **after** the last changelog edit.

## After the GitHub release

- [ ] Release is published (not a draft) with exactly one jar per loader attached:
      `skylla-<version>-{forge,neoforge,fabric}-1.20.1.jar`. No checksum file and no image asset.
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
