## [X.Y.Z] - YYYY-MM-DD

![SKYLLA vX.Y.Z](https://github.com/thehardysaint/SKYLLA/releases/download/vX.Y.Z/skylla-vX.Y.Z-constellation.png)

<!-- One sentence, at most two: what this release is, in the player's terms. No architecture, no
     debugging story, no "we". If the release is a hotfix, say which build it fixes and what was wrong.
     The poster line stays third: tools/sync_release_art.py anchors on it and the Release workflow
     uploads that PNG as an asset. -->

### Added

<!-- Categories are the fixed ladder below; delete the ones a release does not use, in this order:
       ### Added      new runes, mechanics, views, commands, config keys
       ### Changed    behaviour, balance, defaults that moved
       ### Fixed      bugs, with the symptom a player saw
       ### Removed    anything dropped
       ### Optimized  performance work, only when it is the point of the release
     One bullet per change, grouped by area, and each bullet leads with a verb: Add, Improve, Fix,
     Update, Optimize, Expand, Refactor, Restore, Remove, Support, Introduce.
     Keep every number a player can act on — percentages, cooldowns, tier names, config keys,
     permissions, commands. Drop anything they cannot: class names, caches, CI jobs, test tables. -->

- Add **the thing**, with the numbers that matter.

### Changed

- Update **the default** from X to Y.

### Fixed

- Fix the symptom a player reported, not the call site.

### ⚠ Breaking changes

<!-- Delete when nothing breaks. When it does: protocol bumps, schema migrations, config keys that
     moved, API changes for datapack or addon authors — and what to do about each. -->

- Network protocol is now **`N`**; mixed versions cannot connect.

### Downloads

<!-- Bullets, not a table: one line per jar with the loader and the range it declares. -->

- **Forge:** `skylla-X.Y.Z-forge-1.20.1.jar`
- **NeoForge:** `skylla-X.Y.Z-neoforge-1.20.1.jar`
- **Fabric:** `skylla-X.Y.Z-fabric-1.20.1.jar`

<!-- Status line last, always exactly one of these two: -->
Production release.
