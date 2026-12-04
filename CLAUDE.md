# Project guidance

Blueprint for PICO: a PICO OS 6 Shared Space app (PICO Spatial SDK, Kotlin) entered in the PICO Space Program hackathon
(Best Android Track; Best Use of Agentic Workflow). Deadline 2027-02-01 21:00 Prague, aim to submit 2027-01-29.

## Rules

- The app is a thin renderer. Health, layout and plan are computed before the build and shipped as JSON in
  `app/src/main/assets/kettle/`. Kotlin indexes and counts. It never evaluates a rule: rules live in `tools/bake.mjs`,
  and after any sample change run `node tools/bake.mjs` and commit `baked.json`.
- `contract/schema/` is the one contract. After a schema change, run `node tools/gen-kotlin.mjs` and commit the output.
  Never edit `app/src/main/java/io/github/xkazm04/dp/contract/**` by hand.
- Every colour is a role in `ui/common/Palette.kt`. No other file writes one down, and no code asks which theme is on.
- Everything judges see must run from the release APK in the PICO Emulator, offline, with no PC, server or key.
- No third-party branding in the app, the sample data or the video.
- Every agent session adds a short file to `agent-log/` (`YYYY-MM-DD-topic.md`): the task, what changed, what the checks said.

## Checks (all must pass before a push)

```sh
node tools/gen-kotlin.mjs --check
node tools/bake.mjs --check
node tools/contract.mjs --check
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

## Git

Small atomic commits on `main`. Never force-push, rewrite pushed history or skip hooks.

<!-- pico-cli:plugin-context:pico-spatial-agentic-tools:start -->
@./PICO-SPATIAL-AGENTIC-TOOLS.AGENTS.md
<!-- pico-cli:plugin-context:pico-spatial-agentic-tools:end -->
