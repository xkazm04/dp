"""The light table's physical parts, for a sheet 1.0 wide (the app scales by the table's span).

- light_table_frame.glb: the brushed-aluminium frame round the glass, its top flush with the sheet at y = 0, with corner
  blocks; and the dark underbody that holds the light box.
- drafting_stand.glb: a dark steel stand for the stage: four legs, side stretchers and a cross bar, standing on the floor
  at y = 0, its top rail at y = 1 (the app scales it to the table's height).

Blender is Z up; the glTF exporter turns it into Y up, so here the sheet lies on X (width) and -Y (depth).
"""
import sys
import os
sys.path.insert(0, os.path.dirname(__file__))
from common import reset, material, box, export  # noqa: E402

DEPTH = 0.5103  # the sheet's depth for a width of 1.0: the paper layout's height over its width
W, D = 1.0, DEPTH
F = 0.032       # frame width
H = 0.028       # frame height

reset()
alu = material("brushed_aluminium", (0.80, 0.82, 0.85), metallic=1.0, roughness=0.32)
dark = material("underbody", (0.02, 0.03, 0.05), metallic=0.2, roughness=0.6)
cap = material("corner_cap", (0.12, 0.13, 0.15), metallic=0.6, roughness=0.4)

# Frame bars: their inner edge leaves a 6 mm lip for the lit rim between frame and sheet.
g = 0.006
x0, x1 = -W / 2 - g, W / 2 + g
y0, y1 = -D / 2 - g, D / 2 + g
box("frame_far", (x0 - F, y1, -H), (x1 + F, y1 + F, 0.004), alu, bevel=0.004)
box("frame_near", (x0 - F, y0 - F, -H), (x1 + F, y0, 0.004), alu, bevel=0.004)
box("frame_left", (x0 - F, y0, -H), (x0, y1, 0.004), alu, bevel=0.004)
box("frame_right", (x1, y0, -H), (x1 + F, y1, 0.004), alu, bevel=0.004)
for sx in (x0 - F, x1):
    for sy in (y0 - F, y1):
        box(f"corner_{sx:.2f}_{sy:.2f}", (sx - 0.002, sy - 0.002, -H - 0.002), (sx + F + 0.002, sy + F + 0.002, 0.007), cap, bevel=0.003)
# The light box under the glass.
box("underbody", (x0, y0, -0.075), (x1, y1, -H + 0.002), dark, bevel=0.006)
export("light_table_frame")

reset()
steel = material("dark_steel", (0.03, 0.035, 0.045), metallic=0.85, roughness=0.42)
foot = material("foot", (0.01, 0.01, 0.012), metallic=0.0, roughness=0.8)
t = 0.035
lx, ly = W / 2 - 0.04, D / 2 - 0.03
for sx in (-lx, lx):
    for sy in (-ly, ly):
        box(f"leg_{sx:+.2f}_{sy:+.2f}", (sx - t / 2, sy - t / 2, 0.02), (sx + t / 2, sy + t / 2, 1.0), steel, bevel=0.003)
        box(f"foot_{sx:+.2f}_{sy:+.2f}", (sx - t * 0.7, sy - t * 0.7, 0.0), (sx + t * 0.7, sy + t * 0.7, 0.02), foot, bevel=0.004)
    box(f"stretcher_{sx:+.2f}", (sx - t / 2, -ly, 0.16), (sx + t / 2, ly, 0.16 + t * 0.8), steel, bevel=0.003)
    box(f"rail_{sx:+.2f}", (sx - t / 2, -ly - t / 2, 1.0 - t), (sx + t / 2, ly + t / 2, 1.0), steel, bevel=0.003)
box("cross_bar", (-lx, -t / 2, 0.16), (lx, t / 2, 0.16 + t * 0.8), steel, bevel=0.003)
export("drafting_stand")
