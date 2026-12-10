## [0.3.1] - 2026-12-09

![SKYLLA v0.3.1](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.1/skylla-v0.3.1-constellation.png)

Every lineage now runs the full **I → X** ladder. **VIII Ascendant**, **IX Sovereign** and **X Eternal** join as a new league above Transcendent VII — **360 runes**, 108 of them new, all reachable only by climbing.

### Runes

- Expand to **360 runes**: 12 categories × 36 families × 10 tiers. I–VII keep their v0.3.0 numbers, IDs, prices and datapack behaviour to the digit.
- Generate VIII–X from VII through one auditable curve (`RuneTierCurve`) of **+25% / +22% / +20% power**, **−10% / −8% / −6% cooldown** and **+26% / +24% / +22% duration**, clamped to what each mechanic can consume.
- Add rarities **VIII Ascendant** (`#FFC94D`), **IX Sovereign** (`#C77DFF`) and **X Eternal** (`#7DFFD4`), each inheriting keystone and ascended semantics automatically.
- Measure the result rather than assert it: X averages **+82% power** over VII (Lifesteal **8.5 → 15.5 HP**, Colossus **18 → 33 HP**, Bloodrush **220 → 418 ticks**) while cooldowns fall **~12–29%** (Aegis **12s → 9.35s**, Phoenix **27s → 20.9s**).
- Improve the other axes where a stat is already at its ceiling (Shura's 100% damage, Stoneguard and Nullveil's 60% mitigation), and let Aegis, Rewind and Renewal descend on secondary values where a lower threshold is the upgrade.

### Ascension

- Extend the ladder to five steps: `V→VI→VII→VIII→IX→X`, adding **450 / 1,500 / 5,000** Resonance for VIII / IX / X plus family-price shares and coin floors of **60,000 / 250,000 / 1,000,000**. The apex share exceeds 100% on purpose — X Eternal costs more than the VIII you feed it.
- Add `[ascension]` keys `ascendantResonanceBase` (`450`), `sovereignResonanceBase` (`1500`) and `eternalResonanceBase` (`5000`); existing TOMLs upgrade in place and the three older keys keep their meaning.
- Extend keystone rebates to **+150 / +375 / +900** Resonance at VIII / IX / X, and duplicate tome salvage to **240 / 650 / 1,750** base — 90 → 1,750 across the full ladder.
- Keep every quote one server-validated, atomic transaction that retains your previous tier and refunds coins on failure.

### Chests

- Add **Ascendant Reliquary** (20,000 coins), **Sovereign Sanctum** (55,000) and **Eternal Apex** (150,000), each with an own-tier jackpot of only **~1.04% / ~1.03% / ~1.02%** so VIII–X are ascended rather than bought.
- Raise duplicate cashback to **70% / 75% / 80%** for a maxed account.

### Constellation

- Grow the tree to **373 nodes** (360 runes, 12 category sigils, 1 nexus), with X Eternal sitting roughly **3,780** world units from the centre.
- Add tier lens stops `VIII+` and `IX+`, and a new `corona_apex.png` sprite — 16 lances, a triple orbital band and a 16-point prism star, tinted gold, violet and jade for VIII, IX and X.
- Widen camera soft and hard bounds to `4,600` / `7,200` and the world clamp to `7,400` / `7,600` so the new rings have room.

### Icons & language

- Add **108 new rune icons** with sun-gold, regal-violet and jade-nova rims, a glowing inner accent ring, a double prong ring, tier pips and tier-unique crown hardware.
- Add three chest emblems and rebuild the atlas to **383 slots** in a 576×864, 16-column sheet (was 272 in 576×612).
- Grow the language file to **2,064 keys**, including the three new rarity names, the two new lens labels, per-rune VIII–X hints and new chest descriptions.
- Existing v0.3.0 icon PNGs are byte-identical.

### ⚠ Breaking changes

- Network protocol is now **`9`**; v0.3.0 and v0.3.1 clients and servers cannot cross-connect.
- API changes for third-party code: `AscensionRules` gained three fields and `coinCost` is now `coinCost(targetLevel, prereqPrice)`; `RuneLevelSpec.MAX_LEVEL` is `10`, so APIs that assumed seven levels see `_8`, `_9` and `_10` IDs.
- Atlas consumers that hardcoded a 576×612 sheet must read the index header instead. The shipped client already does.
- Profiles, sealed runes and datapacks built against v0.3.0 keep working unchanged — nothing was renumbered.

### Downloads

- **Forge:** `skylla-0.3.1-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. No library mods. `skylla-server.toml` gains the three new `[ascension]` keys automatically; profiles, discovery, coins, Resonance and Attunement Sets carry over untouched.

Production release.
