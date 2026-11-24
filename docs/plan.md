# Plan: Blueprint for PICO, from spike to submission

Agreed on 2026-11-23, after the go/no-go spike (`agent-log/2026-11-23-spike.md`). Feature freeze 2027-01-10, target
submit 2027-01-29, deadline 2027-02-01 21:00 Prague.

## Ground rules

- **DP stands alone.** The web blueprint (BP) is inspiration only: its look, its feature set and its VR concept docs.
  DP never imports, reads or copies BP code or data at build or run time. Every feature is a new implementation here.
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
| 4 | Stretch, after freeze only if time is left | Time travel and baseline compare from baked snapshots; agent-swarm replay; read-only findings ledger | — |
| — | Out | Repo onboarding, live products, desk-to-table crossing, LLM lens drafting, release dispatch, voice input: they need a server or network | — |

## Open bugs

Phase 0 fixed the spike's stage placement, window placement, title overlap, canvas clipping and hint size
(`agent-log/2026-11-23-phase0.md`). Still open:

1. Not yet checked by hand: table hover, tap, drag and pinch.
2. If the system closes the stage (not Exit to desk), the windows stay minimized until the app is opened again.
3. The light table is small at its default size next to the sheet; the glass reads best in the stand-up stage.

Phase 3 landed on 2026-11-24 (`agent-log/2026-11-24-phase3-features.md`). It added:

4. In the stand-up, the verdict row sits below the view at the default head pose; a 20° glance down shows it.
5. Wing zoom gains detail but not scale (tall wings in a wide sheet).
6. The feature sheet shows its reading even ahead of a running scan line.
