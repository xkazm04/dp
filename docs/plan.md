# Plan: Blueprint for PICO, from spike to submission

Agreed on 2026-11-23, after the go/no-go spike (`agent-log/2026-11-23-spike.md`). Feature freeze 2027-01-10, target
submit 2027-01-29, deadline 2027-02-01 21:00 Prague.

## Ground rules

- **Built from scratch.** Every feature, tool and asset is a new implementation in this repository. DP depends on no
  other codebase at build or run time.
- **Thin renderer.** Anything that is a rule (health, trouble counts, heights, what a decision changes, tour steps) is
  computed by DP's own bake tool before the build and shipped as JSON. Kotlin indexes, counts and draws.
- **Decisions keep a free Decline** on every card. Defer and Hold may be added next to Approve and Decline.

## Phases

| # | Phase | Contents | Size |
|---|---|---|---|
| 0 | Demo blockers | Stand-up content in front of the viewer, not around them; light table opens beside the sheet, not inside it; room title and counts laid out without overlap; zoomed canvas clipped | ~3 days |
| 1 | Bake tool and contract | `tools/bake.mjs`, new: reads DP-owned sample sources and writes `app/src/main/assets/kettle/`. Contract gains lens manifests (all lenses: name, short code, glyph, line type, accent), per-feature stage, per feature × lens reason and "what clears it", per-place counts per lens and after each decision, dependencies. `Site.trouble()` and `maxTrouble` move into the bake. | ~1 week |
| 2 | Visual language | Blueprint palette (navy paper, ink ramp, glow, amber for attention only); an OFL condensed sans + mono, licence shipped; walls as lines, stage as hatches, health as marks (clouds, ticks, flags), a lens glyph strip with a line pattern per lens; measured label layout; decision card restyle; light table as translucent glass rooms with lit edges and amber pins with tags | ~1.5 weeks |
| 3 | Demo features | Zoom site → wing → room → feature sheet; trouble flags and "next in trouble"; stand-up with Approve, Defer, Hold and Decline; per-lens scan replay; Glim as a lamp with states and captions; a first-launch tour, baked | ~2 weeks |
| 4 | Stretch (done 2026-11-24, `agent-log/2026-11-24-phase4.md`) | Time travel and baseline compare from baked snapshots; agent-swarm replay; read-only findings ledger | 1 day |
| 5 | Fidelity (built 2026-12-03, `docs/gap-analysis.md`) | F1 lit table and drawn paper; F2 fixtures, pins with tags, scan curtain; F3 Glim as a lamp, the paper decision card, the packs tray; F4 studio and night city; F5 the sheet as a drawing set; F6 the window table at desk scale. Gate met in the emulator | ~2 weeks |
| — | Out | Repo onboarding, live products, desk-to-table crossing, LLM lens drafting, release dispatch, voice input: they need a server or network | — |

## Open bugs

Phase 0 fixed the spike's stage placement, window placement, title overlap, canvas clipping and hint size
(`agent-log/2026-11-23-phase0.md`). The 2026-11-24 polish pass (`agent-log/2026-11-24-polish.md`) closed:

- **The system closing the stage.** The windows come back on the next open.
- **The small light table.** Its window is 1500 dp, and the table sits further forward in it.
- **The stand-up verdict row.** It now shows in the forward view.
- **Wing zoom.** It now enlarges the wing and scrolls by drag.
- **The feature sheet during a scan.** It no longer shows a reading ahead of the scan line.

Still open:

1. Not yet checked by hand: table hover, tap, drag and pinch. adb input does not reach the volumetric window in the
   emulator; it needs a mouse pass in the emulator or a headset.
2. The light table opens about 3 m away beside the sheet, where the system places it; its labels are small at that
   distance.
3. Compare chevrons are small at site zoom; they read best inside a room.
