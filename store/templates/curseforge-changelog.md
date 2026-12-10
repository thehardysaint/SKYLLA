# Store changelog — shape reference

You normally never write this file. `tools/sync_release_platforms.py` derives
`store/curseforge/<version>-changelog.md` and `store/modrinth/<version>-changelog.md` from
`releases/<tag>/release-notes.md`. This template shows the shape it produces, so you can tell at a glance
whether a sync went wrong.

**Rules of the shape**

- No `#`/`##`/`###` headings — store editors reflow them. Sections become bold `**✦ Title**` lead-ins.
- No tables — each row becomes a bullet with `Header: value` segments.
- No poster image, no compare links and no status line — the store page provides its own chrome.
- A metadata line at the top, then `Downloads` and a `Links` block at the bottom, in that order.

**Example of the generated output**

```markdown
**SKYLLA X.Y.Z** · Minecraft 1.20.1 · Forge 47.x (any 1.20.1 build) · NeoForge 47.1.x · Fabric 0.16.x + Fabric API · Java 17 · Client & Server · YYYY-MM-DD

<One-sentence summary, kept verbatim from the GitHub changelog.>

**✦ Added**

- Add the thing, with the numbers that matter.

---

**✦ Fixed**

- Fix the symptom.

---

**✦ ⚠ Breaking changes**

- Network protocol is now `N`.

---

**✦ Downloads**

- **Forge:** `skylla-X.Y.Z-forge-1.20.1.jar`

---

**✦ Links**

- GitHub release (jar + 3200×1800 poster): https://github.com/thehardysaint/SKYLLA/releases/tag/vX.Y.Z
```

**Length guidance**

| Release | Bullets | Rough size |
| :--- | :--- | :--- |
| Hotfix | 2–5 | 1–3k characters |
| Small | 3–8 | 3–6k characters |
| Regular | 8–18 | 6–15k characters |
| Major | as many as the changes need | 15k+ characters |

Length follows scope. Never drop a real change to hit a count, and never pad a hotfix to look bigger.
