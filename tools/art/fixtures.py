"""The fixture kit: the tiny furniture that stands on each feature's footprint on the light table.

Five kinds, each made for a unit footprint (1.0 wide, 0.5 deep, centred on the origin) and up to about 0.32 high; the
app scales each to its feature's footprint. White and self-lit with a cool glow, so they read as a lit architectural model over the backlit paper.
The kind a feature gets is decided by the bake.

    fixture_desk.glb    a bench of desks with screens and chairs
    fixture_round.glb   a round meeting table with chairs
    fixture_shelf.glb   two shelving units
    fixture_sofa.glb    a sofa and a low table
    fixture_plant.glb   three planters
"""
import math
import sys
import os
sys.path.insert(0, os.path.dirname(__file__))
from common import reset, material, box, cylinder, export, smooth  # noqa: E402
import bpy  # noqa: E402


def white():
    return material("model_white", (0.92, 0.96, 1.0), metallic=0.0, roughness=0.55, emission=(0.8, 0.9, 1.0), strength=3.2)


def chair(x, y, facing, m):
    """A chair seen from above: a seat and a back on the side away from [facing] (radians, 0 = facing +Y)."""
    s = 0.075
    box(f"seat_{x:.2f}_{y:.2f}", (x - s, y - s, 0.07), (x + s, y + s, 0.10), m, bevel=0.01)
    bx, by = x - math.sin(facing) * s, y - math.cos(facing) * s
    w = (s, 0.012) if abs(math.cos(facing)) > 0.5 else (0.012, s)
    box(f"back_{x:.2f}_{y:.2f}", (bx - w[0], by - w[1], 0.10), (bx + w[0], by + w[1], 0.2), m, bevel=0.006)
    cylinder(f"stem_{x:.2f}_{y:.2f}", 0.012, 0.07, (x, y, 0.035), m, vertices=8)


reset()
m = white()
box("desk_top", (-0.42, -0.10, 0.15), (0.42, 0.10, 0.17), m, bevel=0.01)
for x in (-0.38, 0.38):
    box(f"desk_leg_{x}", (x - 0.012, -0.09, 0.0), (x + 0.012, 0.09, 0.15), m)
for x in (-0.2, 0.2):
    box(f"screen_{x}", (x - 0.11, 0.02, 0.18), (x + 0.11, 0.035, 0.30), m, bevel=0.006)
    box(f"screen_foot_{x}", (x - 0.03, 0.0, 0.17), (x + 0.03, 0.05, 0.18), m)
    chair(x, -0.2, 0.0, m)
export("fixture_desk")

reset()
m = white()
cylinder("round_top", 0.17, 0.02, (0, 0, 0.16), m, vertices=40)
cylinder("round_stem", 0.03, 0.15, (0, 0, 0.075), m, vertices=16)
cylinder("round_foot", 0.08, 0.012, (0, 0, 0.006), m, vertices=24)
for k in range(4):
    a = k * math.pi / 2 + math.pi / 4
    chair(math.cos(a) * 0.28, math.sin(a) * 0.19, math.atan2(-math.cos(a), -math.sin(a)), m)
export("fixture_round")

reset()
m = white()
for x in (-0.24, 0.24):
    box(f"shelf_side_l_{x}", (x - 0.2, -0.08, 0.0), (x - 0.185, 0.08, 0.32), m)
    box(f"shelf_side_r_{x}", (x + 0.185, -0.08, 0.0), (x + 0.2, 0.08, 0.32), m)
    box(f"shelf_back_{x}", (x - 0.2, 0.065, 0.0), (x + 0.2, 0.08, 0.32), m)
    for k, z in enumerate((0.0, 0.08, 0.16, 0.24, 0.31)):
        box(f"shelf_board_{x}_{k}", (x - 0.2, -0.08, z), (x + 0.2, 0.08, z + 0.012), m)
    for k, z in enumerate((0.09, 0.17, 0.25)):
        for j in range(5):
            bx = x - 0.16 + j * 0.065 + (k * 0.01)
            box(f"book_{x}_{k}_{j}", (bx, -0.05, z + 0.012), (bx + 0.04, 0.05, z + 0.012 + 0.045 + 0.012 * ((j + k) % 3)), m)
export("fixture_shelf")

reset()
m = white()
box("sofa_seat", (-0.36, -0.02, 0.05), (0.36, 0.18, 0.11), m, bevel=0.025, segments=3)
box("sofa_back", (-0.36, 0.14, 0.11), (0.36, 0.2, 0.22), m, bevel=0.02, segments=3)
for x in (-0.36, 0.36):
    box(f"sofa_arm_{x}", (x - 0.03, -0.02, 0.05), (x + 0.03, 0.2, 0.16), m, bevel=0.02, segments=3)
box("sofa_base", (-0.36, -0.02, 0.0), (0.36, 0.2, 0.05), m)
box("low_table", (-0.2, -0.2, 0.06), (0.2, -0.08, 0.08), m, bevel=0.008)
for x in (-0.18, 0.18):
    for y in (-0.19, -0.09):
        box(f"low_leg_{x}_{y}", (x - 0.008, y - 0.008, 0.0), (x + 0.008, y + 0.008, 0.06), m)
export("fixture_sofa")

reset()
m = white()
for k, (x, r, h) in enumerate(((-0.28, 0.08, 0.10), (0.0, 0.1, 0.13), (0.28, 0.07, 0.09))):
    pot = cylinder(f"pot_{k}", r, h, (x, 0, h / 2), m, vertices=20)
    for j in range(7):
        a = j * 2 * math.pi / 7
        bpy.ops.mesh.primitive_cone_add(radius1=0.02, radius2=0.0, depth=0.16 + 0.04 * (j % 3),
                                        location=(x + math.cos(a) * r * 0.45, math.sin(a) * r * 0.45, h + 0.08),
                                        rotation=(math.sin(a) * 0.45, -math.cos(a) * 0.45, 0), vertices=6)
        leaf = bpy.context.active_object
        leaf.name = f"leaf_{k}_{j}"
        leaf.data.materials.append(m)
export("fixture_plant")
