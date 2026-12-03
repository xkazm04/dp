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

## Then: F3, Glim in 3D, its paper card and the packs tray

**What changed.**
- **Glim as a lamp.**
  - `tools/art/glim_lamp.py` builds a white enamel drafting lamp in three parts: the weighted foot, one arm segment
    (used twice) and the shade with a warm inside.
  - `GlimRig` assembles it on a plinth by the table's right edge, at 1.5 times real size. The arm leans back, then
    reaches over the table.
  - `GlimSystem` sways the arm. It also eases the shade's yaw and pitch toward the focused room's roof
    (`TableScene.placeTop`), and makes the halo and a warm point light breathe while Glim talks and pulse red when it
    warns.
  - The stage's own warm light is gone; Glim's light replaces it, so the stage keeps to two lights.
- **The paper decision card** (`PaperCard.kt`). Warm drafting paper beside the lamp at about eye height: the finding's
  code, risk, lens and stop-ship flag, the headline and room, Glim's recommendation, then the answers. Approve is an
  amber stamp, and Decline, Defer and Hold are inked outlines. Decline stays free. The lectern now points to the card
  instead of repeating the verdicts.
- **The packs tray** (`PacksTray.kt`). Opposite Glim, at the table's left: one ring per pack, filled mint for done,
  amber for sent back and red for failed, from the new baked `packs`. A "built of" total heads the tray.

**What the checks said.**
- All five checks pass. `PacksTest` (3 cases) was written after the bake change, so it guards the counts rather than
  having driven them.
- Emulator:
  - Glim aims at the room on each card.
  - Approve on the paper card (through accessibility) moved the deck to card 5, and Glim's line confirmed it.
  - The tray reads 3/5, 1/1 and 2/2.
  - Captures: `docs/gap/f3-standup.jpg`, `f3-glim-card.jpg` and `f3-paper-card.jpg`.

**Learned.**
- `EulerAngles` yaw is a plain right-handed turn about +Y, like X and Z. A card that looked over-turned at -36° was
  only over-turned; flipping the sign made it edge-on.
- An attachment panel placed close beside the table frame (x -0.84, z -1.72) does not draw at all. The same panel at
  x -0.95, z -1.6 does. The cause is unknown.

## Then: F4, the place

**What changed.**
- **The studio** (`tools/art/studio.py`, modelled in stage space). A dim loft:
  - a back wall 4.2 m ahead with three tall steel-framed windows and deep sills;
  - side walls and a ceiling;
  - shelving on the left with binders, drawing tubes and rolled drawings in a bin;
  - a pinboard on the right with pinned drawings;
  - a desk at the back right with its own small lamp, a mug and paper.
  Everything is near-black, so the table stays the one lit object.
- **The night city** (`tools/art/skyline.py`, Pillow and numpy).
  - A seeded 4096×1024 panorama: a navy sky with stars, three hazy bands of towers with lit windows, red aviation
    lights and a street glow.
  - The app wraps it on an inward arc 11 m out (`MeshKit.arc`), its horizon at standing eye height, so it shows
    through the windows.
  - The SDK has no skybox, so the city is geometry.
- **Dust.** Faint motes drift slowly in a box over the table.

**What the checks said.** All five checks pass. Emulator: the city shows through all three windows behind the table,
and Glim, the desk and the tray sit in the room (`docs/gap/f4-studio.jpg`). The stage takes about 10 s to load all
models on the emulator. A first build had the horizon inverted (78% down the image is 22% up the arc); it was fixed
before the commit.

## Then: F5, the sheet's chrome

**What changed.**
- **A drawing set's title.** The sheet is headed as a sheet of a drawing set (`model/Sheet.kt`):
  - the number first (G-001 for the general arrangement, then a wing's letter with 100, its rooms 101 on, and a
    feature after a slash);
  - then the sheet's title (GENERAL ARRANGEMENT, WING A · …, ROOM PLAN · …, FEATURE SHEET · …);
  - then the lens and what the sheet holds.
- **Level strip.** L0 site to L4 feature, the current level lit and the levels above it a tap away.
- **Key plan.** The site in miniature with the place you are on filled.
- **Wing counts.** Each wing's label carries its trouble under the lens, with a small survey flag.
- **Scale bar.** 400 plan units in the plan's bottom left, shown while its blocks are a readable size.
- **Decision queue.** At site level the decisions waiting stand in a side column beside the plan. Each shows its lens
  glyph, code, risk, stop-ship flag, headline and room, and opens its feature on a tap; Decide opens the card. The
  column is 270 dp, narrower than the zoomed panels, so the thirteen rooms' names still fit.

**What the checks said.** All five checks pass (`SheetTest`, 3 cases). In the emulator the site and feature sheets
read as `docs/gap/f5-sheet-site.jpg` and `f5-sheet-feature.jpg`. The first version put the number last, and a
zoomed header with Up cut it off; it now leads.

## Then: F6, the light table window at desk scale

**What changed.**
- **Glim on the window's table.** The light-table window already carries the paper, fixtures, pins with tags, the
  scan curtain and the ghost caps (F1, F2 and the follow-ups). F6 adds Glim at desk scale, on open paper under the
  shortest wing (`TableScene.openGround`). It is a child of the table, so it turns and scales with it, and it looks at
  the focused room.
- **Stouter rods.** The lamp's arm rods are thicker (8.5 mm), so the arm reads at desk scale too.

**Learned.** A volumetric window clips what leaves its volume. With Glim at the table's far right corner, then its
near left corner, the foot and arm were cut away and only the leaning head showed. Standing on the paper keeps all of
it in view.

**What the checks said.** All five checks pass. Emulator: `docs/gap/f6-light-table.jpg`.

## Then: the stand-up stopped answering, and memory

**What was wrong.**
- The stand-up raised "isn't responding" (an input ANR) while it loaded. The main thread was blocked for more than
  5 s at a time. Timings measured in the emulator:

  | Step | Time |
  |---|---|
  | Building the table | 2.3 s |
  | Decoding the 4096-wide skyline | 3.1 s |
  | Glim's model loads | 3.5 s |
  | Studio | 2.5 s |
  | First paper drawing | 2.8 s |

  Loading the models side by side made the stall worse.
- The follow-up that made the table's paper follow the scan redrew the paper once per crossed feature. At seconds per
  drawing, that would have stalled every scan.
- One run was killed for low memory. The system's spatial runtime had grown to 3.6 GB over the evening's runs. After
  a reboot it grows about 30–40 MB per stage open.

**What changed.**
- The deck, Glim's card and the tray appear first. The models then load one at a time, with a 50 ms pause between
  them.
- The skyline is decoded at half size and made once per process; so is the floor-light texture.
- The studio's meshes are joined by material (`join_by_material` in `tools/art/common.py`): 2.5 s down to 0.5 s.
- Pins are built only for features some finding names.
- Glim's arm model is loaded once and cloned.
- The paper is drawn off the main thread, one drawing at a time behind a lock; a drawing that a newer state overtook
  is dropped. Through a scan it is redrawn in twelve steps, not per feature. Its text measurer caches 512 layouts. The
  table lets go of its paper when its view closes.

**What the checks said.**
- All five checks pass.
- Emulator: no ANR and no low-memory kill across three stage opens and a full Approve on Glim's card. The first paper
  apply went from 2.8 s on the main thread to 4 ms.
- Still on the main thread: building the table (about 2.3 s) and Glim's loads (about 3.5 s). They are now broken up by
  pauses; worth a profile on the headset.
