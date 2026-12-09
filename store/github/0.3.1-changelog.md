## [0.3.1 · Tenfold Ascension](https://github.com/thehardysaint/SKYLLA/compare/v0.3.0...v0.3.1) (2026-12-06)

![SKYLLA v0.3.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.1/skylla-v0.3.1-constellation.png)

*Discover. Collect. Empower. Transcend. **Ascend again.***

SKYLLA's lineages no longer stop at VII. Every one of the **36 families** now runs the full **I → X** ladder, adding **VIII Ascendant**, **IX Sovereign**, and **X Eternal** — three tiers that are not a footnote on Transcendent VII but a different league entirely. That is **360 runes**, 108 of them new, all reachable only by climbing.

### Highlights

- **360 runes: 12 categories × 36 families × 10 tiers (I–X).** I–VII are untouched to the digit; VIII–X are new apex metal.
- **VIII Ascendant** (`#FFC94D`), **IX Sovereign** (`#C77DFF`), and **X Eternal** (`#7DFFD4`) — three new rarities sorted above Transcendent, each inheriting keystone + ascended semantics automatically.
- **Ascension becomes a five-step ladder:** `V→VI→VII→VIII→IX→X`, priced at **40 / 120 / 450 / 1,500 / 5,000 Resonance** plus a family-price share, and coin floors of **1,500 / 1,500 / 60,000 / 250,000 / 1,000,000**.
- **"Much better" is measurable, not marketing.** X averages **+82% power** over VII (e.g. Lifesteal **8.5 → 15.5 HP**, Colossus **18 → 33 HP**, Bloodrush **220 → 418 ticks**), while cooldowns fall **~12–29%** (Aegis **12s → 9.35s**, Phoenix **27s → 20.9s**).
- **Three apex caches** — Ascendant Reliquary (20,000), Sovereign Sanctum (55,000), Eternal Apex (150,000) — each with only a **~1.0%** own-tier jackpot, because VIII–X are meant to be *ascended*, not bought.
- **Constellation grows to 373 nodes** and its tier lens now cycles `All → V+ → VI+ → VII → VIII+ → IX+`, and a new 16-lance apex corona for VIII–X.
- **GameTest coverage rises to 85**, including a new suite that proves every one of the 36 families is strictly stronger at X than at VII.

### Changes

#### Rune catalog

Levels I–VII keep their exact v0.3.0 numbers, IDs, prices, and datapack behaviour. VIII–X are generated from VII by a single auditable curve (`RuneTierCurve`) of **+25% / +22% / +20% power**, **−10% / −8% / −6% cooldown**, and **+26% / +24% / +22% duration**, then clamped to what each mechanic can actually consume.

| Tier | Rarity | Accent | Power vs VII | Cooldown vs VII | Store price share |
| :--- | :--- | :--- | ---: | ---: | ---: |
| VII | Transcendent | `#9BF6FF` | 1.00× | 1.00× | 200,000‰ |
| **VIII** | **Ascendant** | `#FFC94D` | **1.25×** | **0.90×** | **500,000‰** |
| **IX** | **Sovereign** | `#C77DFF` | **1.53×** | **0.83×** | **1,200,000‰** |
| **X** | **Eternal** | `#7DFFD4` | **1.83×** | **0.78×** | **3,000,000‰** |

Representative families — VII → VIII · IX · X:

| Family | Reads | VII · VIII · IX · X |
| :--- | :--- | :--- |
| **Lifesteal** | HP healed per hit | **8.5 · 10.6 · 12.9 · 15.5** |
| **Aegis** | Damage absorbed / cooldown | **82% · 100% · 100% · 100%** / **12s · 10.7s · 9.9s · 9.35s** |
| **Colossus** | Bonus max HP | **18 · 22.5 · 27.5 · 33** |
| **Phoenix** | Trigger threshold / absorption | **40% · 50% · 61% · 73%** / **16 · 20 · 24 · 29** |
| **Renewal** | HP healed / lockout | **3.5 · 4.4 · 5.3 · 6.5** / **3.5s · 2.8s · 2.3s · 1.9s** |
| **Bloodrush** | Effect duration / amplifiers | **220t · 277t · 344t · 418t** / **III · IV · V · V** |
| **Shura** | Execute chance / damage | **3.5% · 4.4% · 5.3% · 6.5%** / **100% (capped)** |

Where a stat is already at its engine ceiling (Shura's 100% damage, Stoneguard/Nullveil's 60% mitigation), the apex tiers improve the *other* axes — proc chance, cooldown, duration, amplifier — and never regress. The curve also knows that **Aegis, Rewind, and Renewal want smaller `secondary` values**: a lower heavy-hit threshold and a shorter lockout are the upgrade, so those three descend instead of climbing.

#### Ascension ladder

- **`V→VI` and `VI→VII` keep their v0.3.0 defaults** (40 + price/100 and 120 + price/100 Resonance, 35% of the prerequisite price in coins, 1,500 floor).
- **New steps:** `VII→VIII` **450** Resonance / 60% coins / 60,000 floor; `VIII→IX` **1,500** / 90% / 250,000; `IX→X` **5,000** / 150% / 1,000,000. The apex share exceeds 100% on purpose: X Eternal should cost more than the VIII you feed it.
- **New config keys** in `[ascension]`: `ascendantResonanceBase` (`450`), `sovereignResonanceBase` (`1500`), `eternalResonanceBase` (`5000`). Existing TOMLs are upgraded in place; the three older keys keep their meaning.
- **Keystone rebates extend:** first-time unlocks pay **+150 / +375 / +900** Resonance at VIII / IX / X, and duplicate tome salvage now yields **240 / 650 / 1,750** base (before the salvage-percent scale) — 90 → 1,750 across the full ladder.
- Every quote is still one server-validated, atomic transaction that keeps your previous tier and refunds the coins if anything fails.

#### Constellation

- The tree is now **373 nodes** (360 runes + 12 category sigils + 1 nexus), with X Eternal sitting roughly **3,780 world units** from the centre.
- **Tier lens gains two stops:** `VIII+` and `IX+`, so endgame players can hide the early game entirely.
- **New `corona_apex.png` sprite:** 16 lances, a triple orbital band, and a 16-point prism star, tinted gold / violet / jade for VIII / IX / X. Apex nodes are also declared visible from a further zoom so the new rings read at a glance.
- Camera soft-pull and hard bounds widened (`4,600` / `7,200`) so the extra rings have room to breathe, and the graph's world clamp moved to `7,400` / `7,600`.

#### Chests

Three new datapack tiers, all priced for the endgame and all deliberately stingy on their own tier:

| Chest | Price | Pool | Own-tier jackpot |
| :--- | ---: | :--- | ---: |
| **Ascendant Reliquary** | 20,000 | VI/Relic-weighted with VII support | **~1.04%** VIII |
| **Sovereign Sanctum** | 55,000 | VII-weighted with VIII support | **~1.03%** IX |
| **Eternal Apex** | 150,000 | VIII-weighted with IX support | **~1.02%** X |

Duplicate cashback climbs to **70% / 75% / 80%**, so a maxed account feels compensated rather than punished. For comparison, the Transcendent Vault's VII jackpot is **~1.40%** — the new caches are *rarer* per coin spent, not more generous.

#### Icons, language & tooling

- **108 new rune icons** (VIII–X × 36 families) built on the existing medallion metalwork: sun-gold, regal-violet, and jade-nova rims with a glowing inner accent ring, double prong ring, tier pips, and tier-unique crown hardware.
- **Three new chest emblems** and a rebuilt atlas — now **383 slots** in a 576×864, 16-column sheet (was 272 / 576×612).
- **Language file grows to 2,064 keys**, including `rarity.skylla.ascendant|sovereign|eternal`, the two new lens labels, per-rune `VIII–X` hints, and new chest descriptions.
- New generators: `tools/generate_v031_apex_icons.py`, `tools/generate_v031_chest_icons.py`, plus `gen_corona_apex()` in `tools/generate_tree_textures.py`. Existing v0.3.0 icon PNGs are byte-identical.

### ⚠️ BREAKING CHANGES

- **Network protocol is now `9`.** v0.3.1 clients and servers must match; v0.3.0 uses `8`. Mixed versions cannot connect.
- **`AscensionRules` gained three fields** (`ascendantResonanceBase`, `sovereignResonanceBase`, `eternalResonanceBase`) and `coinCost` is now `coinCost(targetLevel, prereqPrice)`. Any third-party code constructing these records directly must be updated; datapack authors are unaffected.
- **`RuneLevelSpec.MAX_LEVEL` is `10`.** APIs that assumed seven levels will now see `_8`, `_9`, and `_10` IDs. Profiles, sealed runes, and datapacks built against v0.3.0 keep working unchanged — nothing was renumbered.
- **Atlas consumers** that hardcoded a 576×612 sheet must read the index header instead (the shipped client already does).

### Upgrading

1. Fully close Minecraft, then **delete every older SKYLLA jar** from `mods/`.
2. Install **`skylla-0.3.1-forge-1.20.1.jar`** on **both client and server**, and verify it against the attached `.sha256`.
3. Requires **Minecraft 1.20.1**, **Forge 47.4.27+**, and **Java 17**. No library mods.
4. Your `skylla-server.toml` gains the three new `[ascension]` keys automatically; existing values, rune profiles, discovery progress, coins, Resonance, and Attunement Sets carry over untouched.

### Verification

- **`tools/check_static.py`:** **140 Java classes** — JSON/lang arity, package/import and client-leak audits, pure-math checks (now including `RuneTierCurve`), 383-slot 576×864 atlas validation, 360 rune icons + 12 category + 10 chest sprites, 10 chest / 7 loot / 86 discovery JSONs, 11 rarity constants, and exact `@GameTest` ↔ CI `--expected` parity.
- **85 automated Forge GameTests** (`--expected 85`): the 84 retained suites with 252 → 360 and tree 265 → 373 updated, plus **`v31_apex_tiers_are_strictly_stronger_than_vii`**, which walks all 36 families and asserts strict price growth across I–X, per-mechanic power/cooldown monotonicity, that X beats VII on at least one real axis, and that Aegis and Renewal (the ceiling-bound and descending-stat families) behave as designed.
- **`tools/verify_release_jar.py`** audits manifest/`mods.toml` version `0.3.1`, 36 families / 360 runes / 12 categories / 10 chests / ≥1,600 lang keys, atlas and sprites, and datapack tables inside the published jar.

**Full changelog:** [`v0.3.0...v0.3.1`](https://github.com/thehardysaint/SKYLLA/compare/v0.3.0...v0.3.1)
