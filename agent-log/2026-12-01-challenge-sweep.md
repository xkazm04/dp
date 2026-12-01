# 2026-12-01 · Challenge sweep: five structural and UX moves

**Task.** A proving-ground sweep: two hard candidates per area, graded by an independent critic, approved on one deck,
built in two waves. The repo has no context map, so the areas came from the source layout: the bake-and-contract
pipeline, the stage (light table and stand-up) and the sheet (site sheet, decision card, store).

**Approach.**
- 3 read-only scouts produced 6 cards.
- A separate critic re-checked every premise and found none false. It voided one card as a duplicate and tightened four
  with one added acceptance case each.
- The owner approved all five survivors.
- Each builder worked in its own worktree outside the repo: it wrote its acceptance cases as tests, watched them fail,
  then built.
- Each wave was merged and checked in an integration worktree, then `main` was fast-forwarded.

**What changed.**
- **pipeline-A · contract gate.** `tools/contract.mjs` checks plan, scan, morning and baked JSON against their
  schemas: the ranges, lengths, patterns and constants that the Kotlin decode does not check. It is the fifth check in
  `CLAUDE.md` and CI. CI also gains a node test step: `node --test "tools/**/*.test.mjs"`.
- **pipeline-B · `bake-diff`.** `tools/bake-diff.mjs` says what a sample or rule edit changes on screen, instead of a
  399-line JSON diff. It warns when a demo beat would break.
- **sheet-A · one session.** `state/Session.kt` is a pure, tested reducer under `BlueprintStore`.
  - Tour, night and scan are exclusive replay modes.
  - Past and compare are one time state.
  - A finished scan keeps its pins.
  - The Night-under-tour lockout and Glim reading today over a past snapshot are gone.
- **stage-A · one drafting kit.** `model/Marks.kt` and `ui/common/Drafting.kt` give the sheet and the table paper one
  model of a feature mark. The paper now draws flagged features by rollout and live features filled, as the sheet does.
- **sheet-B · verdict preview.** `Site.impact` re-counts the baked `clears` with `Site.trouble` before and after a
  candidate approval, with no double count. The decision card shows "What Approve changes" and a "Show on plan"
  toggle, and the plan draws the after-state. Decline is unchanged and free.

**Checks.**
- Baseline at 8334cde and both integrated waves: `gen-kotlin --check`, `bake --check`, `contract --check`, node tests,
  `testDebugUnitTest` (46 tests at the end) and `assembleRelease` all exit 0.
- 53 acceptance cases were written. 52 failed before the build; one in sheet-B passed against its stub by
  construction. All 53 pass after.
- The uncommitted F2 work (fixtures and pins) was overlaid on each integrated tree. The release Kotlin compile and the
  contract check passed both times.
- Not run in the emulator: the new card block, the plan preview and the session modes are verified by unit tests and
  the release build only.

**Follow-ups, blocked on F2 being committed** (`.claude/scan-sweep/challenge-2026-12-01-followups.jsonl`):
- `TableScene.kt:197` should pass `revealed` and `since` into `Paper.State`.
- The table and stand-up should show the verdict preview as a ghost cap.
