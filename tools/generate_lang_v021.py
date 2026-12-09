"""Updates assets/skylla/lang/en_us.json for SKYLLA v0.3.0 (36 families x 7 levels = 252 runes).

Preserves every existing GUI/economy/chest/settings key not explicitly superseded and writes stable,
human-authored names, descriptions, lore, discovery hints, family labels, and proc actionbar lines.

Run:
    python tools/generate_lang_v021.py
"""
from __future__ import annotations

import json
import pathlib

LANG_PATH = pathlib.Path("src/main/resources/assets/skylla/lang/en_us.json")
ROMAN = ["", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"]
TIER_WORD = ["", "faint", "keen", "potent", "mighty", "mythical", "relic", "transcendent",
             "ascendant", "sovereign", "eternal"]
# v0.3.1 apex ladder: VIII Ascendant -> IX Sovereign -> X Eternal, ascended from the tier below.
APEX_HINTS = {
    10: "Eternal X apex: own {name} IX and Ascend with Resonance + Runic Coins (previous tier kept).",
    9: "Sovereign IX: own {name} VIII and Ascend with Resonance + Runic Coins, or find Eternal Vault caches.",
    8: "Ascendant VIII: own {name} VII and Ascend with Resonance + Runic Coins (farming Resonance from keystones, tomes, and chests).",
}

# path -> (display base name, category, mechanic summary, lore line, discovery hint, proc actionbar)
FAMILIES: dict[str, tuple[str, str, str, str, str, str]] = {
    # Vitality
    "lifesteal": (
        "Lifesteal", "vitality",
        "Drinks life from every wound you inflict upon living foes, mending you with each strike.",
        "Etched in dried crimson: what spills from another may mend you.",
        "Slay undead, earn Monsters Hunted, buy in the Store, or decipher Sealed Runes.",
        "",
    ),
    "renewal": (
        "Renewal", "vitality",
        "Quietly knits your wounds back together whenever you stay out of combat.",
        "Even the deepest scar forgets its blade in stillness.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in dungeons.",
        "Renewal mends your wounds.",
    ),
    "reaper": (
        "Reaper", "vitality",
        "Harvests lingering vitality from slain foes as temporary absorption hearts.",
        "The scythe takes life; a tithe of it stays behind for you.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in strongholds.",
        "Reaper harvests a soul-shield!",
    ),
    # Soul
    "shura": (
        "Shura", "soul",
        "When a foe falls by your hand, a wrathful spirit may restore a share of your health.",
        "Six silent faces watch from violet ash, waiting for the next soul to be claimed.",
        "Vanquish bosses, free the End, buy in the Store, or decipher Sealed Runes.",
        "Shura answers — your wounds are mended.",
    ),
    "soulbolt": (
        "Soulbolt", "soul",
        "Hurls a spectral bolt of magic through your strikes on a short cooldown.",
        "A fragment of the beyond rides along the edge of every blow.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in strongholds.",
        "Soulbolt pierces the veil!",
    ),
    "undying": (
        "Undying", "soul",
        "Refuses a lethal blow once per long cooldown, restoring health and brief damage resistance.",
        "Death knocked once; the phoenix declined.",
        "Buy in the Store, defeat bosses, or find Sealed Runes in End Cities & Ancient Cities.",
        "Undying defies death!",
    ),
    # Fury
    "execution": (
        "Execution", "fury",
        "Your strikes bite deeper into wounded prey, dealing bonus damage to foes below a health threshold.",
        "The headsman's cleaver never asks for a second swing.",
        "Slay raiders, earn Hero of the Village, buy in the Store, or open Rune Chests.",
        "",
    ),
    "bloodrush": (
        "Bloodrush", "fury",
        "Each foe you slay stokes an inner fire, surging your speed and strength for a refreshable burst.",
        "Momentum is a feast; hesitation is starvation.",
        "Slay blazes, survive every effect at once, buy in the Store, or open Rune Chests.",
        "Bloodrush surges through you!",
    ),
    "berserker": (
        "Berserker", "fury",
        "The closer you stand to death, the harder your blows land.",
        "Fear is fuel once the horns are lowered.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in Nether fortresses.",
        "Berserker rage ignites!",
    ),
    # Bulwark
    "stoneguard": (
        "Stoneguard", "bulwark",
        "An ancient bastion hardens your stance, passively reducing damage taken from living attackers.",
        "Mountains do not bow to the storm; they outlast it.",
        "Slay an iron golem, unearth ancient debris, buy in the Store, or open Rune Chests.",
        "",
    ),
    "aegis": (
        "Aegis", "bulwark",
        "A radiant ward flares against heavy blows, absorbing a large share of one hit before recharging.",
        "Forged for the single strike that should have ended the tale.",
        "Vanquish an Elder Guardian, power a full beacon, buy in the Store, or open Rune Chests.",
        "Aegis absorbs the blow!",
    ),
    "thorns": (
        "Thorns", "bulwark",
        "Briars of jade retaliate against direct melee attackers, returning part of the pain.",
        "Grasp the rose by the stem and learn its argument.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in jungle temples.",
        "Thorns retaliate!",
    ),
    # Storm
    "tempest": (
        "Tempest", "storm",
        "Calls arcs of chain lightning from your target to nearby foes on a short cooldown.",
        "One spark is only the storm clearing its throat.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in treasure chests.",
        "Tempest unleashes chain lightning!",
    ),
    "frostbite": (
        "Frostbite", "storm",
        "Chills struck foes with piercing cold, bonus magic damage, Slowness, and eventually Weakness.",
        "Winter does not hurry, yet nothing escapes it.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in ice boxes & dungeons.",
        "",
    ),
    "sunder": (
        "Sunder", "storm",
        "Detonates a shockwave on hit, blasting and knocking back nearby enemies on a short cooldown.",
        "The earth remembers every hammer that ever broke it.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in buried treasure.",
        "Sunder shatters the ground!",
    ),
    # Venom
    "venom": (
        "Venom", "venom",
        "Coats your strikes in toxin that poisons living foes and burns undead with magic damage.",
        "A single drop teaches the blood to betray its vessel.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in swamp & jungle loot.",
        "",
    ),
    "wither": (
        "Wither", "venom",
        "Answers attackers with retaliatory Wither decay on a short cooldown.",
        "What strikes the husk inherits its rot.",
        "Buy in the Store, defeat bosses, or find Sealed Runes in Nether fortresses.",
        "Wither curses your attacker!",
    ),
    "blight": (
        "Blight", "venom",
        "Saps struck foes with Weakness — and at higher levels, outlines them in spore-light.",
        "Fields wither where its shadow lingers.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in dungeons.",
        "",
    ),
    # Gale
    "deadeye": (
        "Deadeye", "gale",
        "Guides your projectiles with lethal precision for bonus ranged damage.",
        "The arrow knows its home before the string is drawn.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in pillager outposts.",
        "",
    ),
    "frenzy": (
        "Frenzy", "gale",
        "Rhythmic strikes build into bursts of Haste — and at Mythical rank, Speed — on a short cooldown.",
        "Strike, breathe, strike faster.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in shipwrecks.",
        "Frenzy quickens your strikes!",
    ),
    "tailwind": (
        "Tailwind", "gale",
        "Incoming blows propel you into a burst of Speed and leaping grace, pushing attackers back at higher tiers.",
        "Even a headwind becomes a sail if you turn correctly.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in End Cities.",
        "Tailwind carries you clear!",
    ),
    # Astral
    "opener": (
        "Opener", "astral",
        "Devastates healthy, unharmed foes with a massive first-strike damage bonus.",
        "Every duel is decided by the first word.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in Ancient Cities.",
        "",
    ),
    "spellblade": (
        "Spellblade", "astral",
        "Weaves starlight into your edge, dealing bonus magic damage that scales with the target's armor.",
        "Plate turns aside iron; it cannot turn aside a star.",
        "Buy in the Store, open Rune Chests, or find Sealed Runes in stronghold libraries.",
        "",
    ),
    "colossus": (
        "Colossus", "astral",
        "Anchors your soul to titanic stone, granting permanent bonus max health and knockback resistance.",
        "Stand long enough and the world learns to move around you.",
        "Buy in the Store, defeat bosses, or find Sealed Runes in End Cities & Ancient Cities.",
        "",
    ),
    # v0.3.0 — Ember
    "cinderwake": (
        "Cinderwake", "ember",
        "Kindles struck foes and deals bonus magic damage, burning hotter against targets already aflame.",
        "A single ember remembers every fire it will ever become.",
        "Slay blazes, conquer Return to Sender, buy in the Store, or loot Nether Sealed Runes.",
        "Cinderwake kindles the target!",
    ),
    "wildfire": (
        "Wildfire", "ember",
        "Striking a burning foe bursts flame and magic damage outward onto nearby enemies.",
        "No wall of stone has ever argued with a wind-fed flame.",
        "Slay ghasts, loot bastions, buy in the Store, or find Sealed Runes in the Nether.",
        "Wildfire leaps to nearby foes!",
    ),
    "phoenix": (
        "Phoenix", "ember",
        "When a blow would leave you badly wounded, quenches fire and wraps you in flame-warded absorption.",
        "Ash is only the phoenix resting between heartbeats.",
        "Defeat the Wither, charge a Respawn Anchor, or ascend Mythical V with Resonance.",
        "Phoenix rekindles your ward!",
    ),
    # v0.3.0 — Chronos
    "timewarp": (
        "Timewarp", "chronos",
        "Bends time around attackers when you are hurt, slowing and weakening them while hastening you.",
        "Between one heartbeat and the next, an eternity waits to be borrowed.",
        "Slay shulkers, travel via Subspace Bubble, buy in the Store, or loot stronghold Sealed Runes.",
        "Timewarp dilates the moment!",
    ),
    "rewind": (
        "Rewind", "chronos",
        "Banks a share of heavy blows and restores it moments later, up to half your maximum health.",
        "What has already bled may still be persuaded to return.",
        "Slay shulkers, pass an End Gateway, buy in the Store, or loot stronghold Sealed Runes.",
        "Rewind banks the blow.",
    ),
    "tempo": (
        "Tempo", "chronos",
        "Consecutive melee strikes build rhythm stacks that amplify follow-up hits and grant Haste.",
        "The blade keeps time; miss a beat and the song begins anew.",
        "Defeat raid foes, earn Who's the Pillager Now?, buy in the Store, or loot treasure Sealed Runes.",
        "Tempo quickens your rhythm!",
    ),
    # v0.3.0 — Void
    "singularity": (
        "Singularity", "void",
        "Collapses space around your target, dragging nearby foes inward with slowing void magic.",
        "Even starlight kneels at the rim of a hungry dark.",
        "Slay shulkers, earn Great View From Up Here, or loot End City and Ancient City Sealed Runes.",
        "Singularity draws them in!",
    ),
    "nullveil": (
        "Nullveil", "void",
        "Veils you against arrows, tridents, and indirect magic, blunting the hit and shrouding the shooter.",
        "Loosed into the dark, every arrow forgets where you stood.",
        "Slay pillagers, earn Ol' Betsy, buy in the Store, or loot stronghold and End Sealed Runes.",
        "Nullveil swallows the shot!",
    ),
    "eclipse": (
        "Eclipse", "void",
        "Slain foes detonate into a shroud of void magic and darkness that swallows nearby enemies.",
        "When the last light goes out, the sky remembers its older master.",
        "Slay the Ender Dragon, claim the Dragon Egg, or find Sealed Runes in the End.",
        "Eclipse devours the light!",
    ),
    # v0.3.0 — Tide
    "leviathan": (
        "Leviathan", "tide",
        "Bites into colossal foes for magic damage scaled to their maximum health, up to a heavy flat cap.",
        "Mountains of flesh are still only water waiting to part.",
        "Slay Elder Guardians, earn Tactical Fishing, buy in the Store, or loot ocean-ruin Sealed Runes.",
        "Leviathan rends titanic flesh!",
    ),
    "undertow": (
        "Undertow", "tide",
        "Melee attackers are repelled and slowed by a crushing current while you gain aquatic grace.",
        "The sea never strikes first, yet nothing that grabs the shore keeps hold of it.",
        "Slay drowned, boat with a goat, buy in the Store, or loot shipwreck and ruin Sealed Runes.",
        "Undertow drags them back!",
    ),
    "springtide": (
        "Springtide", "tide",
        "When hurt while afflicted or badly wounded, washes away harmful effects and restores health with Regeneration.",
        "Clear water carries no grudge downstream.",
        "Slay guardians, fight beside an axolotl, buy in the Store, or loot village and ocean Sealed Runes.",
        "Springtide washes you clean!",
    )
}

STAT_AND_UI_OVERRIDES = {
    # ---- Stat lines (placeholder counts verified against RuneStatLines.java) ----
    "gui.skylla.stat.lifesteal": "Healing: %s HP per hit",
    "gui.skylla.stat.renewal": "+%s HP every %ss after %ss out of combat",
    "gui.skylla.stat.reaper": "On kill: +%s absorption HP (%ss, cap %s HP)",
    "gui.skylla.stat.shura": "On kill: %s%% chance to restore %s%% max HP",
    "gui.skylla.stat.soulbolt": "On hit: +%s magic damage · %ss CD",
    "gui.skylla.stat.undying": "Lethal save: %s HP + Resistance %s (%ss) · %ss CD",
    "gui.skylla.stat.execution": "Execute: +%s%% damage at/below %s%% HP",
    "gui.skylla.stat.bloodrush": "On kill: Speed %s + Strength %s (%ss)",
    "gui.skylla.stat.berserker": "At/below %2$s%% HP: +%1$s%% damage",
    "gui.skylla.stat.stoneguard": "Passive: -%s%% incoming damage",
    "gui.skylla.stat.aegis": "Heavy hits (>=%s%% max HP): -%s%% dmg · %ss CD",
    "gui.skylla.stat.thorns": "Melee retaliation: %s%% of hit (max %s HP)",
    "gui.skylla.stat.tempest": "Chain lightning: %s magic dmg × %s foes (%s blocks) · %ss CD",
    "gui.skylla.stat.frostbite": "+%s magic dmg & Slowness %s (%ss)",
    "gui.skylla.stat.frostbite_weakness": "+%s magic dmg · Slowness %s (%ss) · Weakness %s",
    "gui.skylla.stat.sunder": "Shockwave: %s magic dmg (%s-block radius) · %ss CD",
    "gui.skylla.stat.venom": "Poison %s (%ss), or +%s magic dmg vs undead",
    "gui.skylla.stat.wither": "When hurt: Wither %s on attacker (%ss) · %ss CD",
    "gui.skylla.stat.blight": "On hit: Weakness %s (%ss)",
    "gui.skylla.stat.blight_glow": "On hit: Weakness %s & Glowing (%ss)",
    "gui.skylla.stat.deadeye": "Projectiles: +%s%% damage",
    "gui.skylla.stat.deadeye_mark": "Projectiles: +%s%% damage & Glowing (%ss)",
    "gui.skylla.stat.frenzy": "On hit: Haste %s (%ss) · %ss CD",
    "gui.skylla.stat.frenzy_speed": "On hit: Haste %s + Speed %s (%ss) · %ss CD",
    "gui.skylla.stat.tailwind": "When hurt: Speed %s + Jump %s (%ss) · %ss CD",
    "gui.skylla.stat.opener": "At/above %2$s%% HP: +%1$s%% first-strike damage",
    "gui.skylla.stat.opener_mark": "At/above %2$s%% HP: +%1$s%% dmg & Glowing (%3$ss)",
    "gui.skylla.stat.spellblade": "Bonus magic: %s%% of target armor (min %s HP)",
    "gui.skylla.stat.colossus": "Passive: +%s max HP",
    "gui.skylla.stat.colossus_kb": "Passive: +%s max HP · +%s%% knockback resist",

    # ---- New categories ----
    "rune_category.skylla.storm": "Storm",
    "rune_category.skylla.storm.desc": "Runes of chain lightning, biting frost, and earth-shattering force.",
    "rune_category.skylla.venom": "Venom",
    "rune_category.skylla.venom.desc": "Runes of toxins, withering curses, and creeping blight.",
    "rune_category.skylla.gale": "Gale",
    "rune_category.skylla.gale.desc": "Runes of precision shots, relentless tempo, and evasive winds.",
    "rune_category.skylla.astral": "Astral",
    "rune_category.skylla.astral.desc": "Runes of star-forged openers, spellblades, and titanic constitutions.",

    # ---- Inspector / HUD / Settings ----
    "gui.skylla.hud.ready": "Ready",
    "gui.skylla.hud.rage": "Rage",
    "gui.skylla.inspector.cooldown": "Cooldown",
    "gui.skylla.inspector.surge": "Surge",
    "gui.skylla.inspector.stance": "Rage Stance",
    "gui.skylla.inspector.surge_idle": "Idle",
    "gui.skylla.inspector.lineage": "%s Lineage (I–VII)",
    "gui.skylla.inspector.next_tier": "Next: %s — %s",
    "gui.skylla.settings.hud_ready_cooldowns": "Show Ready Cooldowns",
    "gui.skylla.settings.tip.hud": "Toggle in-game rune surge, rage, and family cooldown chips.",
    "gui.skylla.settings.tip.ready": "Keep ready cooldown chips visible when off cooldown (up to your HUD chip cap).",

    # ---- Store / Commands ----
    "gui.skylla.store.superseded": "Higher Tier Owned",
    "message.skylla.store.higher_tier_owned": "You already own a higher or equal level of %s.",
    "message.skylla.rune_list.hidden": "…and %s undiscovered rune(s) still hidden.",
    "message.skylla.rune_info.lineage": "Lineage: %s (Level %s of VII)",
}

V030_LANG: dict[str, str] = {
    # ---- Rarities & new categories ----
    "rarity.skylla.relic": "Relic",
    "rarity.skylla.transcendent": "Transcendent",
    "rune_category.skylla.ember": "Ember",
    "rune_category.skylla.ember.desc": "Runes of kindled strikes, spreading wildfire, and phoenix rebirth wards.",
    "rune_category.skylla.chronos": "Chronos",
    "rune_category.skylla.chronos.desc": "Runes of attacker time-dilation, delayed blow refunds, and melee rhythm.",
    "rune_category.skylla.void": "Void",
    "rune_category.skylla.void.desc": "Runes of gravity wells, projectile-swallowing veils, and kill detonations.",
    "rune_category.skylla.tide": "Tide",
    "rune_category.skylla.tide.desc": "Runes of titan-rending bites, crushing undertows, and cleansing springs.",

    # ---- Exact-arity stat lines (match RuneStatLines) ----
    "gui.skylla.stat.cinderwake": "On hit: %1$s magic dmg (+%2$s vs burning) & %3$ss fire",
    "gui.skylla.stat.wildfire": "Hit burning foe: %1$s magic dmg & %2$ss fire to %3$s foes (%4$s blk) · %5$ss CD",
    "gui.skylla.stat.phoenix": "Drop ≤%1$s%% HP: quench fire, Fire Res %3$s + up to %2$s absorb (%4$ss) · %5$ss CD",
    "gui.skylla.stat.timewarp": "When hurt: Slowness %1$s on attacker + Speed %3$s on you (%2$ss) · %4$ss CD",
    "gui.skylla.stat.timewarp_weak": "When hurt: Slowness %1$s + Weakness %2$s on attacker, Speed %4$s you (%3$ss) · %5$ss CD",
    "gui.skylla.stat.rewind": "Heavy hits (>=%1$s%% max HP): refund %2$s%% after 1.5s (cap 50%% HP) · %3$ss CD",
    "gui.skylla.stat.tempo": "Melee: +%1$s%% dmg per prior stack (max %2$s stacks, %3$ss window)",
    "gui.skylla.stat.tempo_haste": "Melee: +%1$s%% dmg/stack (max %2$s, %3$ss window) + Haste %4$s (%5$ss)",
    "gui.skylla.stat.singularity": "On hit: pull %1$s foes (%2$s blk, force %3$s) for %4$s magic dmg · %5$ss CD",
    "gui.skylla.stat.nullveil": "Ranged/indirect: -%1$s%% dmg + Invisibility/Resistance (%2$ss) · %3$ss CD",
    "gui.skylla.stat.nullveil_darkness": "Ranged/indirect: -%1$s%% dmg, Invisibility + shooter Darkness (%2$ss) · %3$ss CD",
    "gui.skylla.stat.eclipse": "On kill: %1$s magic dmg & Darkness (%2$ss) to %3$s foes (%4$s blk) · %5$ss CD",
    "gui.skylla.stat.leviathan": "On hit: %1$s%% of target max HP magic dmg (cap %2$s HP) · %3$ss CD",
    "gui.skylla.stat.undertow": "Melee hit on you: repulse (%1$s) + %2$s thorns & slow (%3$ss) · %4$ss CD",
    "gui.skylla.stat.springtide": "Debuffed or ≤60%% HP when hurt: cleanse %1$s, +%2$s HP, Regen %3$s (%4$ss) · %5$ss CD",

    # ---- Relic & Transcendent chests ----
    "chest.skylla.relic": "Relic Cache",
    "chest.skylla.relic.desc": "Star-forged reliquary weighted toward Mythical V keystones with a chance at Relic VI runes; grants +96 Resonance on rune unlocks.",
    "chest.skylla.transcendent": "Transcendent Vault",
    "chest.skylla.transcendent.desc": "Firmament vault of Relic VI & Transcendent VII runes with a ~1.4% Transcendent VII jackpot; grants +225 Resonance on rune unlocks.",
    "chest.skylla.ascendant": "Ascendant Reliquary",
    "chest.skylla.ascendant.desc": "Sun-gold reliquary weighted toward Relic VI & Transcendent VII with a ~1% Ascendant VIII jackpot; grants Resonance on every rune unlock. VIII\u2013X are Ascension-first.",
    "chest.skylla.sovereign": "Sovereign Sanctum",
    "chest.skylla.sovereign.desc": "Violet sanctum of Transcendent VII & Ascendant VIII runes with a ~1% Sovereign IX jackpot. The ladder, not the lock, is the real path to IX.",
    "chest.skylla.eternal": "Eternal Apex",
    "chest.skylla.eternal.desc": "Jade-nova apex cache of Ascendant VIII & Sovereign IX runes with a ~1% Eternal X jackpot. X is earned by Ascension; the lock only dreams of it.",
    "gui.skylla.chest.resonance_rule": "Rune unlock: +%s Resonance",
    "gui.skylla.chest.reveal_resonance": "+%s Resonance",
    "message.skylla.chest.resonance_bar": "+%s Resonance",

    # ---- Sealed Rune tomes ----
    "item.skylla.sealed_rune.salvage_hint_res": "Duplicate: salvages into %s coins + %s Resonance",
    "message.skylla.tome.salvaged_res": "Salvaged duplicate %s into %s coins and %s Resonance.",
    "message.skylla.tome.salvaged_res_bar": "+%s coins · +%s Resonance",

    # ---- Ascension & Resonance (exact arities) ----
    "message.skylla.ascend.ready": "%s is ready to ascend.",
    "message.skylla.ascend.disabled": "Rune Ascension is disabled on this server (%s).",
    "message.skylla.ascend.invalid_tier": "%s cannot be ascended (only V→VI Relic or VI→VII Transcendent).",
    "message.skylla.ascend.rune_disabled": "%s is disabled by server datapack rules.",
    "message.skylla.ascend.already_owned": "You already own %s.",
    "message.skylla.ascend.higher_owned": "You already own a higher tier than %s.",
    "message.skylla.ascend.missing_prereq": "Own the previous tier first to ascend into %s.",
    "message.skylla.ascend.unknown": "Unknown ascension target: %s.",
    "message.skylla.ascend.need_coins": "%s needs %s more Runic Coins.",
    "message.skylla.ascend.need_resonance": "%s needs %s more Resonance.",
    "message.skylla.ascend.need_both": "%s needs %s more Resonance and %s more Runic Coins.",
    "message.skylla.ascend.success": "Ascended to %s! Spent %s Resonance and %s coins (previous tier kept).",
    "message.skylla.ascend.success_bar": "Ascended: %s (-%s Res · -%sc)",
    "gui.skylla.ascend.button_short": "Ascend %s",
    "gui.skylla.ascend.tip_title": "Ascend to %s",
    "gui.skylla.ascend.cost_res": "Resonance: %s (have %s)",
    "gui.skylla.ascend.cost_coins": "Coins: %s (have %s)",
    "gui.skylla.ascend.keep_prereq": "Keeps your previous tier; server re-validates costs.",
    "gui.skylla.ascend.header": "Ascension → %s",
    "gui.skylla.ascend.complete": "%s Awakened",
    "gui.skylla.ascend.apex": "Transcendent VII apex lineage",
    "gui.skylla.ascend.sent": "Ascension requested: %s",
    "gui.skylla.resonance.short": "Res",
    "gui.skylla.coins.short": "Coins",
    "gui.skylla.tooltip.resonance": "Resonance: %s",
    "gui.skylla.tooltip.resonance_hint": "Earned from keystones, duplicate tomes & chests; spent on Ascension.",
    "gui.skylla.tooltip.resonance_click": "Click to view Resonance & Ascension in the Nexus.",
    "message.skylla.profile.resonance": "Resonance: %s (lifetime earned: %s)",
    "message.skylla.resonance.balance": "%s has %s Resonance.",
    "message.skylla.resonance.given": "Gave %s Resonance to %s.",
    "message.skylla.resonance.taken": "Took %s Resonance from %s.",
    "message.skylla.resonance.set": "Set %s's Resonance to %s.",
    "message.skylla.resonance.insufficient": "Not enough Resonance.",

    # ---- Inspector live gauges & keystones ----
    "gui.skylla.inspector.stacks": "Tempo Rhythm",
    "gui.skylla.inspector.bank": "Rewind Bank",
    "gui.skylla.inspector.keystones": "Keystones",

    # ---- Loadout presets (exact arities) ----
    "message.skylla.loadout.applied": "Applied loadout Set %s.",
    "message.skylla.loadout.invalid_slot": "Invalid loadout slot %s (use 1..3).",
    "message.skylla.loadout.empty": "Loadout Set %s has no saved active runes.",
    "message.skylla.loadout.no_usable": "Loadout Set %s has no owned, enabled runes available under the active cap.",
    "message.skylla.loadout.not_required": "Loadout Set %s ignored: activation is not required on this server.",
    "message.skylla.loadout.saved": "Saved active runes to loadout Set %s.",
    "message.skylla.loadout.cleared": "Cleared loadout Set %s.",
    "gui.skylla.loadout.title": "Attunement Sets",
    "gui.skylla.loadout.subtitle": "Save or apply owned-rune presets",
    "gui.skylla.loadout.apply": "Apply",
    "gui.skylla.loadout.applied_short": "Active",
    "gui.skylla.loadout.save": "Save",
    "gui.skylla.loadout.empty_slot": "Empty set",
    "gui.skylla.loadout.footer_always": "Activation off — all owned runes apply",
    "gui.skylla.loadout.footer": "P: sets · Ctrl+1..3: apply set",
    "gui.skylla.loadout.footer_capped": "Server active cap: %s runes",
    "gui.skylla.loadout.tip_unsaved": "No preset saved in this slot yet.",
    "gui.skylla.loadout.tip_resolved": "Will attune:",
    "gui.skylla.loadout.tip_unavailable": "Unavailable (unowned/disabled):",
    "gui.skylla.loadout.tip_already": "Already matches your current attunement.",
    "gui.skylla.loadout.tip_apply": "Apply Set (re-filters ownership & cap on server)",
    "gui.skylla.loadout.open_tip": "Attunement Sets (P · Ctrl+1..3)",
    "gui.skylla.loadout.save_tip": "Save current active runes into Set %s",
    "gui.skylla.loadout.save_tip_count": "Snapshots %s active rune(s) (one per lineage)",
    "gui.skylla.loadout.clear_tip": "Clear saved Set %s",
    "gui.skylla.loadout.unsaved_toast": "Set %s is empty — Save your active runes first.",
    "gui.skylla.loadout.tip_more": "…and %s more",
    "gui.skylla.loadout.sent_apply": "Applying Set %s…",
    "gui.skylla.loadout.sent_save": "Saving Set %s…",
    "gui.skylla.loadout.sent_clear": "Clearing Set %s…",
    "gui.skylla.loadout.tip_header": "Set %s · %s",
    "gui.skylla.loadout.tip_counts": "Attune %s (+%s / -%s) · %s unavailable",

    # ---- Header pills ----
    "gui.skylla.tooltip.active_cap": "Active runes: %s / %s",
    "gui.skylla.tooltip.active_presets": "Right-click or click ▾ for Attunement Sets (P).",

    # ---- Constellation tier filter ----
    "gui.skylla.tree.tier.all": "All Tiers",
    "gui.skylla.tree.tier.keystones": "V+",
    "gui.skylla.tree.tier.ascended": "VI+",
    "gui.skylla.tree.tier.transcendent": "VII",
    "gui.skylla.tree.tier.tip": "Cycle tier lens: All → Keystones V+ → Ascended VI+ → Transcendent VII.",

    # ---- Overhauled HUD & keybind ----
    "key.skylla.hud_details": "HUD Details (Hold)",
    "gui.skylla.settings.skin": "HUD Skin",
    "gui.skylla.settings.skin.abyssal": "Abyssal",
    "gui.skylla.settings.skin.prism": "Prism",
    "gui.skylla.settings.skin.relic": "Relic",
    "gui.skylla.settings.tip.skin": "Abyssal: obsidian glass & accent bar. Prism: light underline ribbon. Relic: double-beveled keystone frame.",
    "gui.skylla.settings.wallet": "Wallet Pill",
    "gui.skylla.settings.wallet.off": "Off",
    "gui.skylla.settings.wallet.on_change": "On Change",
    "gui.skylla.settings.wallet.always": "Always",
    "gui.skylla.settings.tip.wallet": "Coins & Resonance micro-pill beside the HUD: Off, On Change (6s or hold HUD Details), or Always.",
    "gui.skylla.settings.preset.ascendant": "Ascend",
    "gui.skylla.settings.hud_proc_flashes": "Proc Flashes",
    "gui.skylla.settings.tip.proc_flashes": "Flash chip rims with a rarity-colored bloom when the server confirms a rune proc (even with world particles muted).",
    "gui.skylla.settings.hud_rarity_rims": "Rarity Rims",
    "gui.skylla.settings.tip.rarity_rims": "Tint chip borders by rune rarity; Relic VI & Transcendent VII gain ascended double frames and gem pips.",
}


def main() -> None:
    lang = json.loads(LANG_PATH.read_text(encoding="utf-8"))
    # Retire superseded v0.2.0 Aegis-only settings label.
    lang.pop("gui.skylla.settings.hud_ready_aegis", None)
    lang.update(STAT_AND_UI_OVERRIDES)
    lang.update(V030_LANG)
    # v0.3.1 apex ladder (VIII-X) rarity names, tier lens, and ascension ladder copy.
    lang.update({
        "rarity.skylla.ascendant": "Ascendant",
        "rarity.skylla.sovereign": "Sovereign",
        "rarity.skylla.eternal": "Eternal",
        "gui.skylla.tree.tier.ascendant": "VIII+",
        "gui.skylla.tree.tier.eternal": "IX+",
        "gui.skylla.tree.tier.tip": "Cycle tier lens: All \u2192 Keystones V+ \u2192 Ascended VI+ \u2192 Transcendent VII "
                                    "\u2192 Ascendant VIII+ \u2192 Sovereign IX+.",
        "gui.skylla.ascend.apex": "Eternal X apex lineage (fully ascended)",
        "gui.skylla.ascend.ladder": "V \u2192 VI \u2192 VII \u2192 VIII \u2192 IX \u2192 X",
        "message.skylla.ascend.invalid_tier": "%s cannot be ascended (V\u2192VI through IX\u2192X are the ascendable steps).",
    })
    if "gui.skylla.settings.tip.max_chips" in lang:
        lang["gui.skylla.settings.tip.max_chips"] = (
            "Maximum visible HUD chips (1..16); extras collapse into +N. At 1 chip a kind summary shows; "
            "hold HUD Details (Left Alt) to expand temporarily."
        )

    default_procs = {
        "lifesteal": "Lifesteal draws vitality.",
        "execution": "Execution strikes true!",
        "stoneguard": "Stoneguard holds firm.",
        "frostbite": "Frostbite chills the target.",
        "venom": "Venom seeps in.",
        "blight": "Blight saps their strength.",
        "deadeye": "Deadeye finds its mark!",
        "opener": "Opener strikes first!",
        "spellblade": "Spellblade cleaves through armor!",
        "colossus": "Colossus stands unyielding.",
    }
    for path, (base_name, _cat, summary, lore, hint, proc) in FAMILIES.items():
        lang[f"rune_family.skylla.{path}"] = base_name
        lang[f"message.skylla.proc.{path}"] = proc or default_procs[path]
        for level in range(1, 11):
            rid = path if level == 1 else f"{path}_{level}"
            roman = ROMAN[level]
            lang[f"rune.skylla.{rid}"] = f"{base_name} {roman}"
            lang[f"rune.skylla.{rid}.desc"] = (
                summary if level == 1
                else f"{summary} ({TIER_WORD[level].capitalize()} rank {roman} of the {base_name} lineage.)"
            )
            lang[f"rune.skylla.{rid}.lore"] = lore
            if level in APEX_HINTS:
                lang[f"rune.skylla.{rid}.hint"] = APEX_HINTS[level].format(name=base_name)
            elif level == 7:
                lang[f"rune.skylla.{rid}.hint"] = (
                    "Transcendent VII: own " + base_name
                    + " VI and Ascend with Resonance + Runic Coins (the lineage continues to IX and X)."
                )
            elif level == 6:
                lang[f"rune.skylla.{rid}.hint"] = (
                    "Relic VI: own " + base_name
                    + " V and Ascend with Resonance + Runic Coins, or seek Relic Caches & rare boss drops."
                )
            elif level == 5:
                lang[f"rune.skylla.{rid}.hint"] = (
                    "Mythical keystone: unlock higher tiers of " + base_name
                    + " to reveal it; earn from bosses, Exalted/Mythical Chests, or rare Sealed Runes; ascend to VI."
                )
            else:
                lang[f"rune.skylla.{rid}.hint"] = (
                    hint if level == 1
                    else f"Revealed through the {base_name} lineage. " + hint
                )

    # Legacy direct message keys retained for datapack/script compatibility.
    lang.setdefault("message.skylla.proc.shura", "Shura answers — your wounds are mended.")
    lang.setdefault("message.skylla.proc.bloodrush", "Bloodrush surges through you!")
    lang.setdefault("message.skylla.proc.aegis", "Aegis absorbs the blow!")

    # Stable ordering: sort keys alphabetically for diff-friendly review.
    ordered = dict(sorted(lang.items()))
    LANG_PATH.write_text(json.dumps(ordered, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {len(ordered)} translation keys to {LANG_PATH}")


if __name__ == "__main__":
    main()
