"""The drafting studio around the stand-up's table, in stage space (metres, the viewer on the floor at the origin
looking down -Z): studio.glb, placed by the app as it is.

A dark loft room kept dim so it never competes with the table: a floor, a back wall 4.2 m ahead with three tall
industrial windows (steel frames, a grid of panes) that the night city shows through, side walls and a ceiling; a
shelving unit on the left wall with drawing tubes, binders and rolled drawings in a bin; a pinboard on the right wall
with pinned drawings; a desk at the back right with a small lamp, a mug and a stack of paper.

Blender is Z up and the exporter turns it into Y up: Blender (x, y, z) becomes the app's (x, z, -y), so "4.2 m ahead"
is Blender y = 4.2.
"""
import math
import sys
import os
sys.path.insert(0, os.path.dirname(__file__))
from common import reset, material, box, cylinder, export, smooth, join_by_material  # noqa: E402
import bpy  # noqa: E402

reset()
floor_m = material("studio_floor", (0.06, 0.05, 0.045), roughness=0.4)
wall_m = material("studio_wall", (0.085, 0.085, 0.095), roughness=0.9)
steel = material("studio_steel", (0.05, 0.055, 0.06), metallic=0.8, roughness=0.4)
wood = material("studio_wood", (0.09, 0.06, 0.04), roughness=0.6)
board = material("studio_cork", (0.11, 0.08, 0.05), roughness=0.95)
paper = material("studio_paper", (0.55, 0.62, 0.72), roughness=0.9, emission=(0.35, 0.45, 0.6), strength=0.25)
tube = material("studio_tube", (0.16, 0.18, 0.22), roughness=0.5)
binder = material("studio_binder", (0.10, 0.12, 0.17), roughness=0.7)
ceramic = material("studio_mug", (0.75, 0.72, 0.66), roughness=0.35, emission=(0.3, 0.28, 0.24), strength=0.15)
warm = material("studio_lampglow", (1.0, 0.8, 0.5), emission=(1.0, 0.72, 0.4), strength=3.0)

X0, X1 = -4.5, 4.5          # side walls
NEAR, BACK = -1.6, 4.2       # the room's near end (behind the viewer) and the back wall's face
T = 0.15                     # wall thickness
TOP = 3.4                    # ceiling
SILL, HEAD = 0.45, 2.95      # window openings
WINDOWS = [(-3.15, -1.65), (-0.75, 0.75), (1.65, 3.15)]

box("floor", (X0, NEAR, -0.02), (X1, BACK + T, 0), floor_m)
box("ceiling", (X0, NEAR, TOP), (X1, BACK + T, TOP + 0.05), wall_m)
box("wall_left", (X0 - T, NEAR, 0), (X0, BACK + T, TOP), wall_m)
box("wall_right", (X1, NEAR, 0), (X1 + T, BACK + T, TOP), wall_m)
box("wall_near", (X0, NEAR - T, 0), (X1, NEAR, TOP), wall_m)

# The back wall, built round its window openings: piers between, a sill below and a header above each.
edges = [X0] + [x for w in WINDOWS for x in w] + [X1]
for i in range(0, len(edges), 2):
    box(f"pier_{i}", (edges[i], BACK, 0), (edges[i + 1], BACK + T, TOP), wall_m)
for i, (a, b) in enumerate(WINDOWS):
    box(f"sill_{i}", (a, BACK, 0), (b, BACK + T, SILL), wall_m)
    box(f"header_{i}", (a, BACK, HEAD), (b, BACK + T, TOP), wall_m)
    # Steel frame: the outer bars, one mullion and three transoms.
    f = 0.05
    y0, y1 = BACK + 0.04, BACK + 0.1
    box(f"frame_l_{i}", (a, y0, SILL), (a + f, y1, HEAD), steel)
    box(f"frame_r_{i}", (b - f, y0, SILL), (b, y1, HEAD), steel)
    box(f"frame_b_{i}", (a, y0, SILL), (b, y1, SILL + f), steel)
    box(f"frame_t_{i}", (a, y0, HEAD - f), (b, y1, HEAD), steel)
    m = (a + b) / 2
    box(f"mullion_{i}", (m - 0.015, y0, SILL), (m + 0.015, y1, HEAD), steel)
    for k in range(1, 4):
        z = SILL + (HEAD - SILL) * k / 4
        box(f"transom_{i}_{k}", (a, y0, z - 0.012), (b, y1, z + 0.012), steel)
    # A deep inner sill ledge.
    box(f"ledge_{i}", (a - 0.04, BACK - 0.18, SILL - 0.04), (b + 0.04, BACK, SILL), wood)

# Shelving on the left wall: two uprights, five shelves, and what lives on them.
SX0, SX1 = X0 + 0.02, X0 + 0.42
SY0, SY1 = 1.2, 3.4
for y in (SY0, SY1):
    box(f"upright_{y}", (SX0, y - 0.02, 0), (SX1, y + 0.02, 2.2), steel)
for k, z in enumerate([0.12, 0.55, 1.0, 1.45, 1.9]):
    box(f"shelf_{k}", (SX0, SY0, z), (SX1, SY1, z + 0.025), wood)
for k in range(9):  # binders standing on the second shelf
    y = SY0 + 0.15 + k * 0.075
    box(f"binder_{k}", (SX0 + 0.05, y, 0.575), (SX0 + 0.33, y + 0.06, 0.575 + 0.3 - (k % 3) * 0.03), binder)
for k in range(6):  # drawing tubes lying on the third shelf, ends to the room
    o = cylinder(f"tube_{k}", 0.045, 0.38, (SX0 + 0.2, SY0 + 0.3 + k * 0.1, 1.07), tube, rotation=(0, math.pi / 2, 0), vertices=16)
    smooth(o)
for k in range(5):  # rolled drawings standing in a bin by the shelving
    a = k * 1.25
    o = cylinder(f"roll_{k}", 0.03, 0.9, (X0 + 0.32 + 0.06 * math.cos(a), 0.85 + 0.06 * math.sin(a), 0.62), paper, rotation=(0.08 * math.sin(a), 0.08 * math.cos(a), 0), vertices=12)
    smooth(o)
bin_ = cylinder("bin", 0.13, 0.4, (X0 + 0.32, 0.85, 0.2), steel, vertices=24)
smooth(bin_)

# The pinboard on the right wall and the drawings pinned to it.
box("pinboard", (X1 - 0.03, 1.0, 1.0), (X1, 3.2, 2.1), board)
for k, (y, z, w, h) in enumerate([(1.15, 1.15, 0.5, 0.36), (1.75, 1.2, 0.42, 0.3), (2.3, 1.1, 0.55, 0.4), (1.3, 1.6, 0.42, 0.32), (2.0, 1.62, 0.6, 0.38), (2.7, 1.6, 0.38, 0.42)]):
    box(f"drawing_{k}", (X1 - 0.035, y, z), (X1 - 0.031, y + w, z + h), paper)
    o = cylinder(f"pin_{k}", 0.008, 0.012, (X1 - 0.04, y + w / 2, z + h - 0.03), warm, rotation=(0, math.pi / 2, 0), vertices=8)

# The desk at the back right, with its own small lamp, a mug and paper.
DX0, DX1, DY0, DY1, DZ = 2.4, 3.9, 3.25, 3.95, 0.74
box("desk_top", (DX0, DY0, DZ - 0.03), (DX1, DY1, DZ), wood, bevel=0.005)
for x in (DX0 + 0.04, DX1 - 0.08):
    for y in (DY0 + 0.04, DY1 - 0.08):
        box(f"desk_leg_{x}_{y}", (x, y, 0), (x + 0.04, y + 0.04, DZ - 0.03), steel)
o = cylinder("desklamp_foot", 0.07, 0.02, (DX1 - 0.25, DY1 - 0.2, DZ + 0.01), steel, vertices=20); smooth(o)
o = cylinder("desklamp_stem", 0.008, 0.42, (DX1 - 0.25, DY1 - 0.2, DZ + 0.22), steel, vertices=10)
o = cylinder("desklamp_shade", 0.07, 0.09, (DX1 - 0.32, DY1 - 0.2, DZ + 0.43), steel, rotation=(0, 0.5, 0), vertices=20); smooth(o)
o = cylinder("desklamp_bulb", 0.05, 0.01, (DX1 - 0.34, DY1 - 0.2, DZ + 0.385), warm, rotation=(0, 0.5, 0), vertices=16)
o = cylinder("mug", 0.04, 0.1, (DX0 + 0.35, DY0 + 0.2, DZ + 0.05), ceramic, vertices=20); smooth(o)
bpy.ops.mesh.primitive_torus_add(major_radius=0.028, minor_radius=0.008, location=(DX0 + 0.39, DY0 + 0.2, DZ + 0.05), rotation=(math.pi / 2, 0, 0))
h = bpy.context.active_object; h.name = "mug_handle"; h.data.materials.append(ceramic)
for k in range(5):
    box(f"paper_{k}", (DX0 + 0.6 + k * 0.004, DY0 + 0.12 - k * 0.006, DZ + k * 0.003), (DX0 + 0.9 + k * 0.004, DY0 + 0.54 - k * 0.006, DZ + k * 0.003 + 0.002), paper)

# A bookcase standing behind the table's left, full of books and drawings, under a warm pendant lamp: the room's
# practical light, as a drafting studio at night has. Books are a few muted cloth colours, chosen from a fixed seed.
import random
rnd = random.Random(20261204)
cloth = [material(f"studio_book_{k}", c, roughness=0.8) for k, c in enumerate([
    (0.32, 0.10, 0.08), (0.10, 0.16, 0.26), (0.30, 0.24, 0.12), (0.14, 0.20, 0.14), (0.42, 0.38, 0.30)])]
BX0, BX1, BY0, BY1, BH = -2.7, -1.3, 2.62, 2.95, 2.1
box("bookcase_back", (BX0, BY1 - 0.02, 0), (BX1, BY1, BH), wood)
for x in (BX0, BX1 - 0.03):
    box(f"bookcase_side_{x}", (x, BY0, 0), (x + 0.03, BY1, BH), wood)
box("bookcase_top", (BX0, BY0, BH - 0.03), (BX1, BY1, BH), wood)
for k, z in enumerate([0.08, 0.5, 0.92, 1.34, 1.72]):
    box(f"bookcase_shelf_{k}", (BX0, BY0, z), (BX1, BY1, z + 0.025), wood)
    x = BX0 + 0.05
    while x < BX1 - 0.12:
        if rnd.random() < 0.12:  # a gap, or a few rolled drawings lying down
            if rnd.random() < 0.5:
                o = cylinder(f"roll_{k}_{x:.2f}", 0.035, 0.3, (x + 0.15, (BY0 + BY1) / 2, z + 0.06), paper, rotation=(0, math.pi / 2, 0), vertices=12)
                smooth(o)
                x += 0.32
            else:
                x += 0.1
            continue
        w = rnd.uniform(0.025, 0.06)
        h = rnd.uniform(0.22, 0.36)
        lean = 0.0
        box(f"book_{k}_{x:.3f}", (x, BY0 + 0.03 + rnd.uniform(0, 0.04), z + 0.025), (x + w, BY1 - 0.04, z + 0.025 + h), rnd.choice(cloth))
        x += w + 0.004
# The pendant lamp over the bookcase: a cord, a dark cone shade and its warm opening.
cylinder("pendant_cord", 0.004, 0.9, (-2.0, 2.3, TOP - 0.45), steel, vertices=8)
bpy.ops.mesh.primitive_cone_add(vertices=32, radius1=0.16, radius2=0.04, depth=0.18, end_fill_type="NOTHING", location=(-2.0, 2.3, TOP - 0.99))
shade = bpy.context.active_object; shade.name = "pendant_shade"; shade.data.materials.append(steel)
smooth(shade)
o = cylinder("pendant_glow", 0.15, 0.005, (-2.0, 2.3, TOP - 1.075), warm, vertices=32)

join_by_material()
export("studio")
