# Fidelity target: the light table

Written 2026-11-24, after the owner's review: the detail and fidelity of DP's scenes break immersion, and the app must
reach the quality of the light-table concept it was designed around.

## The concept

A dark drafting studio at night, with a city outside the windows. At its centre is one lit object: a backlit glass
light table with a white edge light and blueprint paper. The building is drawn on it in light:
- rooms are paper-thin volumes with glowing cyan edges, furnished with tiny fixtures;
- amber survey pins with paper tags mark the findings;
- a cyan scan band sweeps the table.

Beside it stands a character, Glim: a white jointed desk lamp with a glowing head, next to a warm paper decision card.
Every element is physical, lit and authored.

DP today (captures in `docs/gap/`) is the opposite:
- the stand-up is a black void;
- the table is a dark slab of opaque-looking pale boxes;
- the deck is a flat UI panel;
- Glim is a 2D glyph.

The 2D sheet is DP's strongest surface, but the light table is where the concept lives.

| Capture | What it shows |
|---|---|
| `dp-standup.jpg` | The stand-up stage |
| `dp-sheet-room.jpg` | The sheet at feature level |
| `dp-sheet-night.jpg` | The night replay |
| `dp-light-table.jpg` | The light table beside the sheet |

## Element by element

Each element is scored 0 to 3:
- **0** missing;
- **1** present, reads as a placeholder;
- **2** reads as the concept's element;
- **3** matches or beats it.

"How in DP" names the PICO SDK 6.2.8 means, all checked in the SDK binary (see "What PICO gives us").

### The light table and its scene

| # | Element | DP 2026-11-24 | The gap | How in DP |
|---|---|---|---|---|
| 1 | **Backlit glass table**: bright white edge light, metal frame and legs | 1 | A bare navy slab: no frame, no edge light, no glass | Scripted Blender model (frame, legs, glass), glTF. An emissive edge strip and a light under the glass |
| 2 | **Blueprint paper on the table**: grid, compass rose, scale bar, title block ("SITE PLAN — LEVEL 0 · KETTLE · LENS …") | 0 | The table has no drawing; the drawing lives only in the 2D window | Draw the plan to an Android `Bitmap` with the `PlanCanvas` drawing code, then `TextureResource.create(bitmap)` as the paper's texture; redraw on lens or level change |
| 3 | **Wing names on the table** in spaced capitals | 0 | Only one floating badge for the focused room | Drawn into the paper texture |
| 4 | **Rooms as translucent extrusions with glowing cyan edges** | 1 | Flat-shaded pale boxes that read as solid, with no edge line | Emissive edge bars per room, very faint transparent faces, a lit cap. Heights stay the trouble count |
| 5 | **Furniture inside the rooms**: each feature a tiny desk, table or shelf | 0 | No fixtures in 3D | A small kit of low-poly fixtures from Blender, instanced per feature; the kind is chosen by the bake |
| 6 | **The selected room lifted and brighter** | 1 | Accent tint only | Brighter edges and cap glow; the room's fixtures drawn larger on the paper |
| 7 | **Amber survey pins with paper tags** ("KF-034 · RISK 10") | 1 | Small pins with no stem and no tag | A pin model (stem plus emissive amber head), a halo sprite, and a paper-tag panel with the finding id and risk |
| 8 | **Cyan scan band sweeping the table** | 1 | A thin plain bar | A wide additive band with a soft gradient, with particles riding it |
| 9 | **Glim as a 3D lamp character**: white jointed arm, glowing amber head turning to the wing it speaks of | 0 | 2D glyph only | Blender model in parts (base cone, two arm segments, head shell, emissive bulb) driven by transforms: idle sway, head turn, glow by mood; a warm point light |
| 10 | **Floating paper decision card** near the lamp, with APPROVE and DECLINE | 1 | A flat UI panel under the table | A warm-paper card panel with dark ink and an amber Approve, floating beside the lamp at eye height |
| 11 | **Packs tray** with progress rings | 0 | None | A table-edge tray panel with the night's packs and their rings |
| 12 | **Hands** | engine | PICO draws the system hands | — |
| 13 | **Dark studio**: walls, shelves, desk lamp, mug, drawing tubes, pinned drawings | 0 | Black void | A scripted Blender kit, kept dim so it never competes with the table |
| 14 | **Night city through tall windows** | 0 | None | A script-generated night-skyline panorama as the stage skybox and IBL, with window frames |
| 15 | **Haze and glow on bright edges** | 0 | None | No bloom in PICO. Fake it with additive halo quads behind edges, pins and the lamp head, and a faint dust particle volume |

### The 2D sheet

| Element | DP 2026-11-24 | The gap |
|---|---|---|
| Drawing-set header ("PROJECT KETTLE · DRAWING SET · SHEET G-001 · GENERAL ARRANGEMENT") and a summary line | 1 | "KETTLE" and a breadcrumb only |
| Wing headers with per-wing counts | 1 | Wing name only |
| Features as rows with stage fills and markers | 2 | The markers could be denser and more varied |
| Decisions queue beside the plan | 1 | It lives in a separate window |
| Level strip (L0 site to L4 feature), key plan minimap, scale bar | 0 | A breadcrumb and an Up button |
| Timeline strip | 1 | The -4w to Now chips |

## What PICO gives us, and what it does not

**Checked in `core-6.2.8.aar`:**
- **Materials:** `PhysicallyBasedMaterial` with base colour, normal, roughness, metallic and AO textures, plus
  `setEmissiveColor`; `UnlitMaterial` with blending modes including `ADD`.
- **Textures:** `TextureResource.create(Bitmap)`, the route for the drawn paper.
- **Environment:** `StageEnvironmentLightingComponent` takes a custom IBL texture (stage only).
- **Lights:** point, spot and directional lights, with shadows; keep to three.
- **Other:** particles; glTF/GLB/USD loading; `DrawOrderGroupComponent` for transparent sorting.

**Not available:** bloom, volumetric fog and global illumination. These are faked with additive halos, emissive
materials and light baked into textures.

**Budget:** 90 fps on a standalone headset. A small, instanced kit and few transparent layers.

## The art

DP makes its own small kit:
- **Models:** scripted Blender 4.2 Python files under `tools/art/`, one per prop, exporting glTF into
  `app/src/main/assets/art/`. The scripts are the source, so every model can be rebuilt.
- **Textures:** paper, metal, the skyline panorama and the halo sprites, generated by scripts in `tools/art/`.
- **Style:**

  | Slot | Value |
  |---|---|
  | Ground | blueprint blue, from the sheet's paper tokens |
  | Linework and volumes | cyan-white |
  | Attention | amber for pins and the lamp head; red only for bad |
  | Decision card | warm paper |
  | Studio | near-black blue, kept dim |

## Plan: Phase 5, fidelity

| Wave | Contents | Size |
|---|---|---|
| F1 | **The table as an object.** Frame, legs, glass, emissive edge, the under-light; the drawn paper on the table (plan bitmap with title block, compass, scale bar, wing names); room volumes with glowing edges and faint faces | ~3 days |
| F2 | **Fixtures and pins.** The furniture kit instanced per feature; pins with stems, amber heads, halos and paper tags; the scan band with particles | ~2 days |
| F3 | **Glim in 3D.** The lamp model, mood glow, head turning to the focus, a warm point light; the paper decision card beside it; the packs tray | ~3 days |
| F4 | **The place.** The studio kit, the night skyline as skybox and IBL, window frames, dust and halos | ~2 days |
| F5 | **The sheet's chrome.** Drawing-set header and summary, wing count rows, key plan, scale bar, L0–L4 level strip, the decision queue in a side column | ~2 days |
| F6 | **The light table window** reuses F1 to F3 at desk scale | ~1 day |

**Gate.** From a fixed stand-up pose (standing, looking about 45° down at the table's near edge), score elements 1–15
from 0 to 3. Pass when nothing is below 2 and elements 1, 2, 4, 7, 9 and 10 are at 3. Captures go in `docs/gap/`
beside today's.

## Status 2026-12-03: Phase 5 built, gate scored

F1–F6 are built (`agent-log/2026-12-03-phase5.md`). Scored from the stand-up's forward pose on a decision
card, in the emulator at 1080p (`docs/gap/gate-2026-12-03.jpg`). Pitching the view 30° down shows mostly floor, and the
deck then covers the table's near half, so the forward pose is the one scored.

| # | Element | 11-24 | 12-03 | What carries it now |
|---|---|---|---|---|
| 1 | Backlit glass table | 1 | **3** | Lit white rim with a glow and a wider bloom, aluminium frame, steel stand, luminous paper, a cool pool of light on the floor |
| 2 | Blueprint paper | 0 | **3** | Drawn texture: grid, compass, scale bar, title block; follows lens, scan, compare and preview |
| 3 | Wing names on the table | 0 | 3 | In the paper, on each wing's near side so the rooms never hide them; the longest one is cut short |
| 4 | Translucent rooms, cyan edges | 1 | **3** | Faint glass faces, edge posts and roof rings with glow twins |
| 5 | Furniture in the rooms | 0 | 2 | Five scripted fixtures, one per feature, chosen by the bake; small at this distance |
| 6 | Selected room lifted, brighter | 1 | 3 | Floats 2.5% of the span off the paper with accent edges and glass; the lift is small |
| 7 | Amber pins with paper tags | 1 | **3** | Stem, amber head, halo; tagged pins taller; tags read code and risk (the feature name line is small at 1080p) |
| 8 | Scan band | 1 | 2 | Gradient light curtain, bright foot, floor glow, motes; the motes are not visible in a 1080p capture |
| 9 | Glim as a 3D lamp | 0 | **3** | Jointed white lamp; sways, turns its shade to the room it talks about, glows by mood with a warm light |
| 10 | Paper decision card by the lamp | 1 | **3** | Warm paper, dark ink, amber Approve, Decline free, Defer and Hold |
| 11 | Packs tray | 0 | 2 | Rings per pack from the bake, on a slim post by the table's left; still reads as a panel |
| 12 | Hands | engine | engine | — |
| 13 | Dark studio | 0 | 3 | Loft with three steel windows, shelving, pinboard, desk, lamp and mug |
| 14 | Night city | 0 | 3 | Seeded skyline on an arc behind the windows, horizon at eye height |
| 15 | Haze and glow | 0 | 2 | Additive twins on edges, pins and lamp, dust motes |

**Gate: met in the emulator.** Nothing is below 2, and 1, 2, 4, 7, 9 and 10 are at 3. Two things still need a person:
- the scan motes, the tag text and the table's hover, tap, drag and pinch need a look in the headset;
- the 2s left are 5 (fixtures read small), 8 (the motes), 11 (the tray is a panel on a post) and 15 (haze).

The sheet's chrome is built too (F5): the sheet number and title, a level strip, a key plan, wing counts, a scale bar
and the decision queue beside the plan.

## Phase 6, 2026-12-03: close to the concept

After the Phase 5 gate the owner judged the stand-up still far from the concept: you looked at a small table across a
room. Phase 6 changed four things (`agent-log/2026-12-03-phase6.md`):

1. **You stand at the table.** It is 1.8 m wide at waist height, its near edge 0.65 m ahead. The deck's controls and
   the packs lie on the near frame.
2. **The paper zooms with the conversation.** A card that names a room turns the table into that room's plan, from a
   baked layout with the bays side by side: feature names in large type, "N OPEN" counts, low lit walls, fixtures, amber
   orbs, the title block, the breadcrumb and the key plan.
3. **Glim floats above the far edge** beside its dark-glass card. It is a helmet-headed lamp creature with a glowing
   face that looks and points at what it talks about.
4. **The studio is lit** by a pendant over a bookcase and a desk lamp, with their bounce painted in.

Captures from the stand-up's lowered pose: `docs/gap/p6-1-at-the-table.jpg`, `p6-2-room-plan.jpg`,
`p6-3-glim-floats.jpg`, `p6-4-lit-studio.jpg`.

Still short of the concept:
- there is no bloom, so the glow is painted;
- the hands are the system's;
- the city through the windows stays flat;
- the card's text is small at 1080p.

## Phase 7, 2026-12-04: the table as a glass model you can walk round

The owner judged the table the main remaining gap: the concept's table has far more fidelity and appeal, and stays
practical, letting you move between the product's places. Phase 7 rebuilt the table and added navigation by hand
(`agent-log/2026-12-04-phase7.md`):

1. **Rooms at rest, in glass.**
   - Every room's walls stand low in thin lit glass, open at the top, with each bay walled off inside.
   - Every feature is a low open cell in its bay's grid. A cell lights red when its reading is bad and amber when it is
     watch. A previewed approval lights the cells it would clear in mint. The room-height bars, which covered their
     neighbours, are gone.
   - Each bay holds one white, self-lit fixture: the kind most of its features have, chosen in the bake.
   - Pins are warm beads; the waiting decisions stand a hairline stem up to a paper tag (code, and the risk in red).
   - Wing names stand upright over the far edge.
2. **A way round.**
   - Tap a room and its plan opens; tap a wing's name to light that wing and dim the rest; tap a feature on a room's
     plan to focus it.
   - A panel on the near frame carries the crumbs (site › wing › room › feature), the wing's rooms, and a key plan
     whose rooms open with a tap.
3. **Light.** A cool light rises off the light box onto Glim and the frame, and the pendant's spot falls on the books.
4. **The dive.** Opening a room from the site, the room first rises as a lit column; the plan follows, and its walls
   switch only when its paper lands. The feature in focus stands in a lit glass cell.

Captures: `docs/gap/p7-1-glass-model.jpg`, `p7-2-wing-in-focus.jpg`, `p7-3-room-lifts.jpg`, `p7-4-room-plan.jpg`,
`p7-5-way-round.jpg`.

Still to check on the headset:
- tapping a room or feature with the hand. In the emulator, the window table's rooms surface to accessibility and a
  click on one focused it everywhere, but the stand-up stage's tree shows only its panels, so there the crumbs, chips
  and key plan were driven instead;
- the panel's size at arm's length.
