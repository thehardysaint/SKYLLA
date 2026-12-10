# Releasing SKYLLA

One page, from a version bump to three live listings. The full upload copy lives in [`store/`](../store).

## 0. Prerequisites

- Local: **JDK 17** (Gradle wrapper handles the rest) and **Python 3.11+** for the repository tools.
- Network: GitHub is published by the **Release** workflow, so the tag is all you need to push.
- The store editors are manual steps: CurseForge and Modrinth have no API use in this repository.

## 0b. Forge compatibility contract

`gradle.properties` pins the **build** toolchain and declares the **supported** range separately:

| Key | Value | Meaning |
| :--- | :--- | :--- |
| `forge_version` | `47.4.29` | The Forge build CI compiles and runs GameTests against. |
| `forge_version_range` | `[47,)` | What the shipped jar accepts — every 1.20.1 Forge build. |
| `minecraft_version_range` | `[1.20.1,1.21)` | Only 1.20.1 is tested; nothing else is claimed. |

Rules:

- **Never narrow `forge_version_range`** to fix a compile error — raise `forge_version` instead, or stop using
  the newer API. The Build workflow's `Compat · oldest 1.20.1 Forge (47.0.0)` job builds against 47.0.0 and
  boots a dedicated server with the jar; if it fails, the mod genuinely needs a newer Forge and the range must
  be renegotiated deliberately (and documented in the release notes), not silently.
- `tools/check_static.py` fails if the three values drift from the table above or if `mods.toml` stops
  interpolating `${forge_version_range}`.
- Override the build toolchain locally with `-Pforge_version=...` (e.g. to reproduce the compat job).

## 1. Prepare the release

```bash
# 1. bump the version (Build and Release both refuse a tag that disagrees)
$EDITOR gradle.properties          # mod_version=X.Y.Z

# 2. write the changelog
$EDITOR releases/vX.Y.Z/release-notes.md   # start from store/templates/release-notes.md
$EDITOR CHANGELOG.md                       # one condensed entry at the top, newest first

# 3. derive every store copy from it
python3 tools/sync_release_platforms.py --all

# 4. look at it the way a store page will
xdg-open store/preview/index.html   # or just open the file in a browser

# 5. run the same static gate CI runs
python3 tools/check_static.py
```

### 1b. Changelog standard

Every release note — and every `CHANGELOG.md` entry — follows one shape, because a release is read by players,
not by the people who wrote it:

```markdown
## [X.Y.Z] - YYYY-MM-DD

<One sentence: what this release is.>

### Added | Changed | Fixed | Removed | Optimized

- Verb-led bullets, one per change, grouped by area.
- **⚠ Breaking changes** when protocol, schema, config or API compatibility breaks.
- **Downloads** — one bullet per jar, near the end.
- Closing status line: `Production release.` or `Pre-release.`
```

Rules that matter in review:

- **Outcome first.** State what a player gets or what stops going wrong. Class names, caches, CI jobs and
  test tables belong in the commit, not the changelog.
- **Keep the facts.** Minecraft version, loader ranges, commands, permissions, config keys and defaults,
  rune names and numbers, protocol and schema bumps, migrations, known limitations. Nothing factual gets
  cut for brevity.
- **Length follows scope:** hotfix 2–5 bullets, small 3–8, regular 8–18, major as many as the changes need.
  Never drop a real change to hit a count, and never pad a small release.
- No emojis other than the `⚠` on breaking changes, no marketing language, no diagrams, no "we found that…"
  narratives, and **no images** — the constellation poster for each version lives in
  [`docs/art/posters/`](art/posters) and is never embedded in a release body or attached to a release.

`CHANGELOG.md` carries one condensed entry per release, newest first, linking to `releases/<tag>/`.

Two things depend on the format:

- `tools/sync_release_platforms.py` parses that heading for the version and date and the `###` ladder for the
  store copy, so a heading it cannot read loses the version and date from every store surface.

## 2. Let CI prove it

```bash
./gradlew build runGameTestServer     # or just push and watch the Build workflow
python3 tools/sync_release_platforms.py --check   # fails if any store copy is stale
```

Both workflows assert an exact GameTest count (`--expected` in `.github/workflows/build.yml` and
`release.yml`). If you add or remove a test, update both numbers in the same commit.

## 3. Tag and publish

```bash
git tag -a vX.Y.Z -m "SKYLLA vX.Y.Z"
git push origin vX.Y.Z
```

The **Release** workflow then:

1. runs the static checks,
2. builds `skylla-X.Y.Z-forge-1.20.1.jar` and runs the GameTests (85/85),
3. builds `skylla-X.Y.Z-neoforge-1.20.1.jar` with `-Ploader=neoforge` and runs 85/85 on a NeoForge server,
4. runs `tools/verify_release_jar.py --loader <name>` against **each** staged jar, which checks the jar's
   declared Forge range matches its loader,
5. renders `docs/art/posters/vX.Y.Z.png` if it is missing (`tools/sync_release_art.py --render-missing`),
6. publishes the GitHub release using `releases/vX.Y.Z/release-notes.md` as the body — jars only, no
   poster asset and no embedded image.

Since v0.3.3 a release ships **one jar per loader**. Both must appear on every platform; a release with only
one of them is incomplete, because a user on the other loader has nothing to download.

If the release lands as a draft or without assets, fix the workflow or the tag — never re-tag a published
version.

## 4. Publish to CurseForge and Modrinth

For each platform:

1. Open `store/curseforge/upload.md` or `store/modrinth/upload.md` — it already contains the file name,
   download URL, title, version number, and every compatibility dropdown.
2. Download both jars from the GitHub release page and upload each as its own file, tagged with its
   loader (Forge file on Forge, NeoForge file on NeoForge). Never tag the NeoForge jar as Forge or vice versa.
3. Create the file/version, paste `store/<platform>/X.Y.Z-changelog.md` into the changelog field.
4. Only if the platform requires a preview image, use `docs/art/posters/X.Y.Z.png`. The GitHub release
   itself carries no image.
5. Publish, then tick through [`store/templates/upload-checklist.md`](../store/templates/upload-checklist.md).

## 5. Record it

- Update `store/links.md` if you want stable platform file IDs rather than the version-shaped shortcuts.
- Add the run IDs, SHAs, and store publication to [`docs/DEVLOG.md`](DEVLOG.md).

## Reference

| Task | Command |
| :--- | :--- |
| Static checks | `python3 tools/check_static.py` |
| Regenerate store copy | `python3 tools/sync_release_platforms.py --all` |
| Verify store copy is current | `python3 tools/sync_release_platforms.py --check` |
| Store copy sizes | `python3 tools/sync_release_platforms.py --stats` |
| Render a missing poster | `python3 tools/sync_release_art.py --tags vX.Y.Z --render-missing` |
| Check every release has a poster | `python3 tools/sync_release_art.py --verify` |
| Build the NeoForge jar | `./gradlew build -Ploader=neoforge` |
| Audit a built jar | `python3 tools/verify_release_jar.py build/libs/<jar> <version> --loader forge\|neoforge` |
| Re-render a poster | `python3 tools/render_release_trees.py --out build/release-art --tags vX.Y.Z --upload` |
