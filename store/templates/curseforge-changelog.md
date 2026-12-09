# Store changelog — shape reference

You normally never write this file. `tools/sync_release_platforms.py` derives
`store/curseforge/<version>-changelog.md` and `store/modrinth/<version>-changelog.md` from
`releases/<tag>/release-notes.md`. This template shows the shape it produces, so you can tell at a glance
whether a sync went wrong.

**Rules of the shape**

- No `#`/`##`/`###` headings — store editors reflow them. Sections become bold `**✦ Title**` lead-ins.
- No tables — each row becomes a bullet with `Header: value` segments.
- No poster image and no compare links — the store page provides its own chrome.
- A metadata line at the top, a `Links` block and a verify-your-download line at the bottom.

**Example of the generated output**

```markdown
**SKYLLA X.Y.Z** · Minecraft 1.20.1 · Forge 47.4.27+ · Java 17 · Client & Server · YYYY-MM-DD

*Discover. Collect. Empower. Transcend.*

<One-paragraph summary, kept verbatim from the GitHub changelog.>

**✦ Highlights**

- **Lead-in:** bullet text, verbatim from GitHub.

---

**What changed**

**First area**

- Bullet.

- **Row lead** — Column: value · Column: value

---

**⚠ Breaking changes**

- What breaks.

---

**Installing & upgrading**

1. Step.

---

**How this build was tested**

- Verification bullet.

---

**Links**

- GitHub release (jar + `.sha256` + 3200×1800 poster): https://github.com/thehardysaint/SKYLLA/releases/tag/vX.Y.Z
- Source & full changelog: https://github.com/thehardysaint/SKYLLA
- Report an issue: https://github.com/thehardysaint/SKYLLA/issues
- Every version: https://github.com/thehardysaint/SKYLLA/releases

Verify your download with `sha256sum -c skylla-X.Y.Z-forge-1.20.1.jar.sha256`, or on Windows
`certutil -hashfile skylla-X.Y.Z-forge-1.20.1.jar SHA256`.
```

**Length guidance**

| Store | Comfortable range | Notes |
| :--- | :--- | :--- |
| CurseForge | 2,000–12,000 characters | Long changelogs are fine; the file tab scrolls. |
| Modrinth | 2,000–20,000 characters | Version pages render the full Markdown. |

A hotfix lands around 4–5k characters. A flagship release pushes well past 15k — that is expected for an
expansion, not a mistake.
