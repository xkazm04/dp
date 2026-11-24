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
