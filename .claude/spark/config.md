---
product: "Blueprint for PICO"
stack: "Kotlin, Compose, PICO Spatial SDK"
base_branch: main
---
## Gates
always (from CLAUDE.md, Checks):
- node tools/gen-kotlin.mjs --check
- node tools/bake.mjs --check
- node tools/contract.mjs --check
- ./gradlew :app:testDebugUnitTest
- ./gradlew :app:assembleRelease

when the emulator crashes at GPU start: set the Vulkan variables described in agent-log/2026-11-23-x64-setup.md, then
`pico-cli emulator start`.

## Repo law
CLAUDE.md is the authority. Every session adds a file to agent-log/.

## Skill improvement log
- 2026-12-04 (color-tokens): the table's panels must outlive a scene rebuild. Remaking them loses one now and then, and
  one look does not show it: repeat the change about 24 times and count.
