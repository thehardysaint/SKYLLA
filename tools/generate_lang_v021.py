"""Updates assets/skylla/lang/en_us.json for SKYLLA v0.2.1 (24 families x 5 levels = 120 runes).

Preserves every existing GUI/economy/chest/settings key not explicitly superseded and writes stable,
human-authored names, descriptions, lore, discovery hints, family labels, and proc actionbar lines.

Run:
    python tools/generate_lang_v021.py
"""
from __future__ import annotations

import json
import pathlib

LANG_PATH = pathlib.Path("src/main/resources/assets/skylla/lang/en_us.json")
ROMAN = ["", "I", "II", "III", "IV", "V"]
TIER_WORD = ["", "faint", "keen", "potent", "mighty", "mythical"]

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
    "gui.skylla.inspector.lineage": "%s Lineage (I–V)",
    "gui.skylla.inspector.next_tier": "Next: %s — %s",
    "gui.skylla.settings.hud_ready_cooldowns": "Show Ready Cooldowns",
    "gui.skylla.settings.tip.hud": "Toggle in-game rune surge, rage, and family cooldown chips.",
    "gui.skylla.settings.tip.ready": "Keep ready cooldown chips visible when off cooldown (up to 4 HUD chips).",

    # ---- Store / Commands ----
    "gui.skylla.store.superseded": "Higher Tier Owned",
    "message.skylla.store.higher_tier_owned": "You already own a higher or equal level of %s.",
    "message.skylla.rune_list.hidden": "…and %s undiscovered rune(s) still hidden.",
    "message.skylla.rune_info.lineage": "Lineage: %s (Level %s of V)",
}


def main() -> None:
    lang = json.loads(LANG_PATH.read_text(encoding="utf-8"))
    # Retire superseded v0.2.0 Aegis-only settings label.
    lang.pop("gui.skylla.settings.hud_ready_aegis", None)
    lang.update(STAT_AND_UI_OVERRIDES)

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
        for level in range(1, 6):
            rid = path if level == 1 else f"{path}_{level}"
            roman = ROMAN[level]
            lang[f"rune.skylla.{rid}"] = f"{base_name} {roman}"
            lang[f"rune.skylla.{rid}.desc"] = (
                summary if level == 1
                else f"{summary} ({TIER_WORD[level].capitalize()} rank {roman} of the {base_name} lineage.)"
            )
            lang[f"rune.skylla.{rid}.lore"] = lore
            if level == 5:
                lang[f"rune.skylla.{rid}.hint"] = (
                    "Mythical keystone: unlock higher tiers of " + base_name
                    + " to reveal it; earn from bosses, Exalted/Mythical Chests, or rare Sealed Runes."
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
