# 2026-12-04 · Every colour from one file, and three light themes

**Task.** The owner asked for all colours to come from one source, so palettes can be tried quickly, and for a light
theme that inverts the blueprint: white or gray paper, blue ink. They chose three light palettes, a button on the sheet,
and a stand-up studio that stays night.

## What changed

- **Palette** (`ui/common/Palette.kt`): each colour is a role, and each theme (Navy, White, Vellum, Warm) fills every
  role or the build fails. `Fixed` holds the colours no theme changes.
- **Button.** Beside the key plan on the sheet. Every open window follows, and the choice is kept for the next launch.
  The first launch is navy.
- **Table.** 3D materials keep the colour they were made with, so a theme change builds a new scene. Glows that add light
  vanish on light paper, so the light themes use a see-through tint.
- **`PaletteTest`** fails on a colour written outside the palette, and on text that does not read in any theme.
- Left as they were: the system buttons (`PicoTheme`), and the colours inside the models and the skyline picture.

## What the checks said

All five checks in `CLAUDE.md` pass.

In the emulator, with the release build: the sheet in all four themes, the decision card in a light one, the table and a
scan in vellum, the stand-up in white, and the choice after a restart.

**A panel went missing after a theme change.** The first version rebuilt the table's panels with its scene, and the
system then failed to show one of them in 11 of 24 changes. Keeping the panels and swapping only the scene: 0 of 24. Why
the system drops a panel was not found.

**Memory.** After well over 100 theme changes and many restarts, the emulator ran low on memory and the app was killed
once, on a theme change. After a reboot, 24 changes were stable. The cause was not found, and the headset is untested.

Not tested: a theme change on a table that has been dragged or scaled.
