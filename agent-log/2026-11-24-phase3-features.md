# 2026-11-24 · Phase 3: demo features

**Task.** Build the demo features of `docs/plan.md` Phase 3, written new in DP:
- the zoom levels;
- next in trouble;
- four verdicts;
- the per-lens scan replay;
- Glim as a lamp with captions;
- a baked first-launch tour.

**Bake (`tools/bake.mjs`, `contract/schema/bake-1.schema.json`).** New DP-owned sources:
- `sample/kettle/depends.json`: what each feature needs;
- `sample/kettle/tour.json`: eight steps, with `{trouble:<lens>}`-style counts;
- a plain `reads` sentence per lens in `lenses.json`.

The bake now writes:
- `readings`: for each feature in trouble under each lens, why it is in trouble (a measurement, else the open
  finding's own reading, else the lens's sentence; under General, which lenses read bad or watch), and the open
  proposals that would clear it;
- `depends`: both directions;
- `walk`: bad before watch, then plan order;
- `replay`: the order the scan line reaches each feature;
- `glim`: lines per lens, per scan start and end, and per verdict per decision;
- `tour`: the steps, with places and lenses checked and counts filled in.

**App.**
- **Levels.** `Focus` is wing, room and feature.
  - Site: tap a wing.
  - Wing: the wing's rooms drawn with their fixtures, and a side panel listing the rooms.
  - Room: as before.
  - Feature: the room with a feature sheet beside it.
  - Up walks back out, and the breadcrumb shows where you are.
- **Next in trouble.** It walks the baked order and skips what an approval cleared. Glim says why each feature is there.
- **Verdicts.** Approve, Defer, Hold and Decline, on the card and in the stand-up.
  - Defer moves the decision to the back of the queue.
  - Hold takes it out of the queue and leaves the finding open.
  - Only Approve clears trouble.
  - Decline stays free.
- **Scan replay under the lens.** Marks, ribbon bars and room heights (sheet and table) show only behind the line. Glim
  names each bad feature in red as the line reaches it, then gives the baked summary.
- **Glim (`ui/common/Glim.kt`).** A lamp in four moods:
  - idle: a steady glow;
  - scanning: a sweeping beam;
  - speaking: breathing;
  - alert: a red pulse.

  It sits beside the latest line, which is a polite live region for accessibility.
- **Tour.** It plays on the first launch (a flag in SharedPreferences) and again under Tour. Its buttons have their own
  accessibility names, because "Next" also matched "Next in trouble".
- **Stand-up deck.** The four verdicts in one row, a smaller type size, and the deck lowered and tilted further, so the
  table stays clear above it.

**What the checks said.**
- `gen-kotlin --check` ok.
- `bake --check` ok.
- Unit tests 12 of 12. New ones cover: every trouble explained, walk and replay matching the trouble, Defer and Hold in
  the queue, the walk skipping a cleared feature, and the replay revealing trouble behind the line.
- `assembleRelease` builds (8.4 MB).

In the emulator I checked:
- the tour on first launch at site, wing and feature;
- the feature sheet for Payout reconciliation under Security;
- the Security scan mid-sweep, with marks only behind the line and Glim's red line;
- Defer on the card bringing up decision 2 of 3;
- Approve in the stand-up advancing the deck with Glim's line;
- Exit to desk.

**Still open.**
- At the default head pose, the stand-up's verdict row sits below the view; it shows with a 20° glance down.
- Wing zoom gains detail but not scale, because the wings are tall and the sheet is wide.
- The feature sheet shows its reading even ahead of the scan line.
- "Up" also matches "Stand-up" when driven by text through accessibility.
