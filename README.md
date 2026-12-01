# Blueprint for PICO

[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

**Your codebase, drawn like a building, on your desk. Watch an agent swarm build it and answer the one decision it needs from you.**

Blueprint is a PICO OS 6 Shared Space app, built with the PICO Spatial SDK (Kotlin). It shows a software product as a
building: wings for its areas, rooms for its domains, features as tiles. Pick a lens (security, development, design) and
the rooms on the light table rise wherever features are in trouble. An overnight agent swarm leaves findings as pins and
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

1. Launch. The **site sheet** opens on Kettle.
2. Switch lens in the tab bar on the sheet's left edge (General, Security, Development, Design). The sheet's marks change.
3. Press **Light table**. Drag to rotate, pinch to scale, tap the tallest room. The sheet zooms to that room.
4. Press **Run scan**. A scan line sweeps the sheet and the table, and pins rise over findings.
5. Press **Decisions**. Glim's card shows the one decision it needs. Approve it: the pin drops and the room lowers.
6. Press **Stand-up**. The room goes dark, the table grows to room scale, and Glim walks the morning deck. **Exit to desk** returns you to the same windows.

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
  ui/sheet  Site sheet: planar window, Compose canvas, two zoom levels, all the text
  ui/table  Light table: volumetric window, one ECS box per room, a RiseSystem easing heights, pins, the scan line
  ui/card   Decision card: planar window, Glim, Approve / Decline, the queue behind it
  ui/standup Stand-up: Full Space stage, the table at room scale, the morning deck card by card
```

Design rules: selecting a room anywhere selects it everywhere. One lens drives every container. Text stays in
windows, and the volume carries only shape, height and colour. Room height means one thing: the number of features in
trouble under the current lens.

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
