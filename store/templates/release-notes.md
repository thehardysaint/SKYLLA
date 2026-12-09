## [X.Y.Z · Short Codename](https://github.com/thehardysaint/SKYLLA/compare/vPREV...vX.Y.Z) (YYYY-MM-DD)

![SKYLLA vX.Y.Z — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/vX.Y.Z/skylla-vX.Y.Z-constellation.png)

*Discover. Collect. Empower. Transcend.*

<!-- One paragraph. What is this release in a sentence or two, and what should a returning player care about?
     Keep the poster line above exactly as-is: tools/sync_release_art.py anchors on it, and the Release
     workflow uploads that PNG as a release asset. -->

### Highlights

<!-- 5–8 bullets, each starting with a bolded lead-in. These become the store "Highlights" block, so write
     them for someone deciding whether to download — outcome first, numbers second.
     - **Lead-in:** what changed and why it matters.
     - **Lead-in:** the headline numbers (runes, tiers, odds, cooldowns). -->

### Changes

<!-- Group related work under `####` subsections. GitHub renders a heading ladder; the store renderer
     flattens those subsections into bold labels, so keep titles short and descriptive.
     Tables are fine here — the store copy converts each row into a bullet automatically.
     If this release only fixes things, delete this section and use `### Fixed` instead.
-->

#### First area

- Bullet with **numbers the player can feel**, not internal ticket references.
- Bullet for configuration keys or commands, in `code` style.

#### Second area

- Bullet.

### ⚠ BREAKING CHANGES

<!-- Delete this whole section if nothing breaks. If it does break, say exactly what breaks, who is affected,
     and what to do — protocol bumps, schema migrations, config keys that moved. -->

- **What breaks** and what it means for an existing world or server.

### Upgrading

1. Fully close Minecraft, then **delete every older SKYLLA jar** from `mods/` so only one remains.
2. Drop in `skylla-X.Y.Z-forge-1.20.1.jar`, verify it against the attached `.sha256`, and install it on
   **both the client and the server** for multiplayer.
3. Requires **Minecraft 1.20.1**, **Forge 47.4.27+**, and **Java 17**. No library mods are required.

### Verification

- **`tools/check_static.py`:** class and lang-key counts, JSON/lang arity, client-leak audits, atlas checks,
  `@GameTest` ↔ CI `--expected` parity.
- **N automated Forge dedicated-server GameTests** (`--expected N` in the Build and Release workflows):
  summarize the new suites in one line each.
- **`tools/verify_release_jar.py`** audits manifest/`mods.toml`, counts, assets, and datapacks inside the
  published jar.
- Verify your download with `sha256sum -c skylla-X.Y.Z-forge-1.20.1.jar.sha256` (or
  `certutil -hashfile skylla-X.Y.Z-forge-1.20.1.jar SHA256` on Windows).

**Full changelog:** [`vPREV...vX.Y.Z`](https://github.com/thehardysaint/SKYLLA/compare/vPREV...vX.Y.Z)
