# Blueprint for PICO

[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

**Your codebase, drawn like a building, on your desk. Watch an agent swarm build it and answer the one decision it needs from you.**

Blueprint is a PICO OS 6 Shared Space app, built with the PICO Spatial SDK (Kotlin). It shows a software product as a
building: wings for its areas, rooms for its domains, features as tiles. Pick a lens (security, development, design) and
the feature cells on the light table light red and amber wherever features are in trouble. An overnight agent swarm leaves findings as pins and
decisions in a queue, and you answer them one at a time.

It runs fully offline on the bundled **Kettle** sample (5 wings, 13 rooms, 29 bays, 133 features). It needs no PC,
server or account.

## Quick start: PICO

Requirements: JDK 17+ (21 tested) and the Android SDK with `platforms/android-35`. Node is **not** needed to build.
Setting up a new machine, emulator included: see [HANDOVER.md](HANDOVER.md).

```sh
./gradlew :app:assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest        # the bundled sample reads strictly through the contract
```

Install on the PICO Emulator (PICO OS 6) or a device:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

## What to try

1. Launch. The **site sheet** opens on Kettle as sheet G-001, the general arrangement, with the decisions waiting in a
   column beside the plan.
2. Switch lens in the lens row under the title (General, Business, Design, Development, Operations, Security, Quality,
   Performance, Cost). The marks, the wing counts and every room's trouble change.
3. Press **Table**. The light table opens beside the sheet: the product as a glass model on a backlit blueprint, rooms
   in thin lit walls, every feature a cell lit for its reading, a white fixture in every bay, and Glim floating over
   the paper, looking at the room you focus. Drag to rotate, pinch to scale, tap a room: the sheet zooms to it.
4. Press **Scan**. A curtain of light sweeps the sheet and the table, and survey pins rise behind it; the decisions
   waiting carry paper tags.
5. Press **Decisions** and **Show on plan**: the sheet draws the after-state and the table lights in mint the cells the
   approval would clear, before anything is decided. Approve: they go dark.
6. Press **Stand-up**. The windows step aside for a dark drafting studio with the night city through its windows. You
   stand at a 1.8 m light table; Glim floats above its far edge beside its card, where each decision is answered, and
   the table opens the room Glim talks about. Move round it yourself: tap a room to open its plan, a wing's name to
   light the wing, and use the crumbs and the key plan on the near frame. **Exit to desk** returns you to the same
   windows.
7. Press **Navy**, beside the key plan, to change the theme: white paper, gray vellum, warm white, then navy again. Every
   open window follows, and the choice is kept for the next launch. The stand-up's studio stays night.

## How it is built

```
contract/schema/*.schema.json   JSON Schemas: one contract (plan, scan wire, morning deck, decision brief, shared focus, bake)
tools/gen-kotlin.mjs            generates app/.../contract/** (kotlinx.serialization), committed; --check in CI
tools/bake.mjs                  works out every rule (trouble, clearances, stages, scan timing) into baked.json; --check in CI
tools/contract.mjs              validates plan, scan, morning and baked against their schema roots, every keyword; --check in CI
tools/bake-diff.mjs             compares two bakes (default HEAD -> working copy) and says what changes on screen
sample/kettle/                  hand-owned sample sources the bake reads besides the bundle: lens manifests, feature stages
app/src/main/assets/kettle/     the sample as JSON: plan, scan snapshot, morning deck, shots, and baked.json from tools/bake.mjs
app/src/main/java/.../
  data/     KettleBundle: reads the assets through the generated contract
  model/    Site: indexes and counts over the bundle; the app evaluates no health or layout rule
  state/    BlueprintStore: one focus, one lens, one decision queue, one playback clock, shared by every container
  ui/common Palette: every colour in the app, as complete themes; also the type, Glim's lamp and the drawing marks
  ui/sheet  Site sheet: planar window headed as a drawing-set sheet, the plan canvas at four levels, all the text
  ui/table  Light table: the drawn paper, glass rooms and lit feature cells, bay fixtures, beads with paper tags, wing
            names, the scan curtain, room plans and the way round (TableNav); shared by the window and the stage
  ui/card   Decision card: planar window, Glim, Approve / Decline / Defer / Hold, the queue behind it
  ui/standup Stand-up: Full Space stage in a studio, Glim floating (GlimRig), its card, the packs tray, the lights
tools/art/                      Blender and Pillow scripts that build every model and texture in app/src/main/assets/art
```

Design rules: selecting a room anywhere selects it everywhere. One lens drives every container. Text stays in
windows and on the paper, and the volume carries only shape, light and colour. A cell's light means one thing: the
feature's reading under the current lens (red bad, amber watch, mint what a previewed approval clears).

To try a new palette, add a `Theme` with its `Colors` in `ui/common/Palette.kt`: the compiler asks for every role, and
`PaletteTest` checks that its text reads and that no colour is written anywhere else.

After editing a schema, run `node tools/gen-kotlin.mjs` and commit the regenerated Kotlin. After editing any sample
source (the bundle JSON or `sample/kettle/`), run `node tools/bake.mjs` and commit `baked.json`. Before the commit,
`node tools/bake-diff.mjs` shows what the new bake changes on screen, with no build: room heights, the table's scale,
the tallest room, what each decision clears, Glim's and the tour's lines. It warns when demo beat 3 or 5 above breaks,
and says when the output moved under an unchanged rev (a rule in `tools/bake.mjs` changed, not a source).

## Built with agents

This project is built with a coding agent working in a closed loop: schema, generator, checks, build. Each session is
logged in [`agent-log/`](agent-log/): the task, what changed, and what the checks said.

## License

[Apache-2.0](LICENSE).
