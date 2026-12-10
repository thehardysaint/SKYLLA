## [0.0.3] - 2026-12-06

![SKYLLA v0.0.3](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.3/skylla-v0.0.3-constellation.png)

The core gameplay loop is complete: sell spare loot for Runic Coins, buy runes outright, or gamble on five tiers of Rune Chests.

### Rune Chests

- Add five tiers — **Worn Chest** (100 coins) through **Mythical Chest** (1,800) — each with its own medallion artwork and datapack-driven odds.
- Resolve every roll atomically on the server with **one RNG roll per chest**: either a rune unlock (optionally auto-activated) or a **0% / 20% / 50%** cashback band.
- Refund **50% of the chest price** when a roll lands on a rune you already own, so the Mythical Chest guarantees a new rune until you own both.
- Reject a pool with no valid runes **without** spending coins, and drop config-disabled runes from the pool before coins are deducted.
- Add a live reveal banner driven by the authoritative `S2CChestOpenedPacket`, with distinct sounds and particles for unlocks, cashback, duplicates and empty rolls.
- Rate-limit opens to 5 ticks per player, with a matching client button cooldown.
- Add the **Chests** view (`L` → Chests) showing exact server-synced per-rune odds, cashback bands, the duplicate rule, the price and your projected post-open balance.
- Open odds by tier: **Worn Chest** 100 coins at **15%** rune chance (45% / 25% / 15% cashback at 0% / 20% / 50%), **Runic Chest** 250 at **30%** (30% / 25% / 15%), **Arcane Chest** 550 at **50%** (15% / 20% / 15%), **Exalted Chest** 1,000 at **75%** (5% / 8% / 12%), and **Mythical Chest** 1,800 at **100%**.

### Configuration & commands

- Add datapack tiers at `data/<namespace>/skylla/chests/<tier>.json` with `enabled`, `price`, `color`, `runes` weights, `cashback_weights` for `"0"`/`"20"`/`"50"` and `duplicate_cashback_percent`; `/reload` re-syncs tiers to every connected client.
- Add the `economy.chestsEnabled` toggle (`true` by default).
- Add `/skylla chest list` and `/skylla chest open <tier>`.

### Compatibility

- Change the network protocol to `3`; v0.0.2 and v0.0.3 clients and servers cannot cross-connect.

### Downloads

- **Forge:** `skylla-0.0.3-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
