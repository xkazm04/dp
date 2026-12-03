# 2026-12-03 · F2: fixtures, pins with tags, the scan band

**Task.** Finish Phase 5 wave F2 (`docs/gap-analysis.md`): fixtures in the rooms, survey pins with paper tags and a
scan band with particles. Then check it in the emulator and commit.

**What changed.**
- **Fixture kit.** `tools/art/fixtures.py` builds five white fixtures. The bake picks one per feature (`fixture`):
  desks while a feature is being built or reviewed, otherwise a kind chosen steadily from its id.
  `TableScene.furnish()` stands one on every feature's footprint. Each kind loads once and the rest are clones.
- **Survey pins.** Every feature with an open finding under the lens has a pin: a stem, an amber head and an additive
  halo. The decisions waiting for you, and the focused feature's first finding, carry a paper tag (`Tags.kt`) with
  the finding id, its risk and the feature. Tagged pins stand at full height and bare pins at 55%, so the few that
  wait on you read first among the forty.
- **Scan band.** A curtain of light, not a wall:
  - a generated gradient texture, additive, bright at the paper and fading upward;
  - a bright foot bar and a glow trailing it on the paper;
  - fine cyan motes (a `ParticleComponent` in world space) that drift up behind it.
- **Bug fixed: the table paper was blank.**
  - Seen in the stand-up: plain white paper, no drawing.
  - Cause: a texture set on an `UnlitMaterial` that a `ModelComponent` already holds never reaches the renderer.
  - Fix: each drawing now gets a new material with its texture set before the material is attached, and the
    component is swapped. The paper shows its grid, title block, wing names and fixture footprints again.
- **Tags readable.** They are now about 15 cm across in the stand-up, and the code line no longer wraps.

**What the checks said.**
- `gen-kotlin --check`, `bake --check`, `contract --check`, node tests (21 pass), `testDebugUnitTest` and
  `assembleRelease` all pass.
- Emulator (PICO OS 6.2.1), captured with `pico-cli capture screenshot --spatial`:
  - the stand-up table with fixtures, pins and two tags (`docs/gap/f2-standup.jpg`);
  - a running scan on the light table window (`docs/gap/f2-scan.jpg`).
- The motes are too fine to make out in a 1080p capture. They need a look in the headset.

**Still open.**
- The paper is darker than the concept's bright backlit sheet.
- The light-table window still opens far to the right of the sheet (open item 2 in `docs/plan.md`).
- Agent note: `interact query` sees only the focused window. Relaunch the app to give the sheet focus before acting
  on its buttons.

## Then: the two follow-ups the 2026-12-01 challenge left

**What changed.**
- **The table reads as the sheet reads.** `TableScene.apply` builds one `Look` from the lens, time, scan, compare
  and preview. The paper is passed `revealed`, now redrawn once per crossed feature (`paperKey`), not once per frame.
  It is also passed `since` and the previewed approval, so it marks compare chevrons and what Approve would clear.
- **Ghost caps.** When "Show on plan" previews an approval, every room it would lower keeps today's height. It gets
  an amber ring and lid at its after-height (`Look.ghostCap`), on the light table and in the stand-up.
- Two acceptance cases in `MarksTest`, written first and watched fail: the paper marks a previewed approval's feature
  better, and only the room the preview lowers gets a cap, at its after-height.
- The challenge backlog is closed in `.claude/scan-history/open-backlogs.jsonl`.

**What the checks said.** All five checks pass (`MarksTest` 13 of 13). In the emulator, previewing KF-053 caps
Memberships & Payments one step under its roof (`docs/gap/f2-preview-ghost-cap.jpg`).
