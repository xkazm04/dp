# 2026-11-24 · Fidelity target for the light table

**Task.** The owner judged that DP's scenes lack the detail and fidelity the light-table concept needs, and asked for a
gap analysis and a way to reach that level.

**What I did.**
- Captured DP's stand-up, sheet and light table from the emulator into `docs/gap/`.
- Took the concept apart element by element.
- Checked the PICO SDK 6.2.8 binary for what the work needs:
  - PBR textures and emissive colour;
  - `TextureResource.create(Bitmap)`;
  - stage IBL;
  - point, spot and directional lights;
  - particles;
  - no bloom.
- Checked the local tools: Blender 4.2 and an RTX 4090.

**What came out.** `docs/gap-analysis.md`:
- the 15 light-table elements scored 0–3 for DP today (mostly 0 or 1);
- a sheet chrome table;
- what PICO can and cannot render;
- DP's own asset route: scripted Blender models and scripted textures under `tools/art/`;
- Phase 5 in waves F1–F6 with a fidelity gate.

**Checks.** Documentation only; no code changed.
