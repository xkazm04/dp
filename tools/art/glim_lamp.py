"""Glim, the drafting lamp, in parts the app poses joint by joint (real size, metres):

    glim_base.glb   the weighted round foot and the shoulder knuckle; the shoulder pivot is at y = SHOULDER
    glim_arm.glb    one arm segment, ARM long, from its pivot at the origin up the +Y axis: twin rods, the spring and
                    the knuckle at the far end. The app uses it for both segments.
    glim_head.glb   the shade, pivoting at its back knuckle at the origin, its mouth facing -Y. The inner surface glows
                    warm; the bulb and its light are the app's, so their glow can follow Glim's mood.

White enamel with a warm inside, as in the light-table concept. Blender is Z up; the glTF exporter turns it into Y up,
so the arm and the shade's axis are built along Z here.
"""
import math
import sys
import os
sys.path.insert(0, os.path.dirname(__file__))
from common import reset, material, box, cylinder, export, smooth  # noqa: E402
import bpy  # noqa: E402

SHOULDER = 0.075
ARM = 0.30


def enamel():
    # A faint self-glow: the stage is dark and has one cool key light, and Glim must still read as white enamel.
    return material("glim_enamel", (0.93, 0.94, 0.95), metallic=0.0, roughness=0.28, emission=(0.80, 0.84, 0.90), strength=0.45)


def steel():
    return material("glim_steel", (0.62, 0.64, 0.67), metallic=0.8, roughness=0.3, emission=(0.45, 0.48, 0.52), strength=0.3)


def knuckle(name, z, m, axis_len=0.05):
    """A joint: a short horizontal barrel across the arm's plane (along Blender Y, the app's Z), at height z."""
    o = cylinder(name, 0.014, axis_len, (0, 0, z), m, rotation=(math.pi / 2, 0, 0), vertices=20)
    smooth(o)
    return o


# The foot: a heavy domed disc, a collar and the shoulder knuckle.
reset()
e, s = enamel(), steel()
foot = cylinder("foot", 0.085, 0.022, (0, 0, 0.011), e, vertices=48)
b = foot.modifiers.new("bevel", "BEVEL"); b.width = 0.008; b.segments = 4
smooth(foot)
dome = cylinder("dome", 0.05, 0.02, (0, 0, 0.03), e, vertices=40)
b = dome.modifiers.new("bevel", "BEVEL"); b.width = 0.008; b.segments = 3
smooth(dome)
cylinder("collar", 0.016, SHOULDER - 0.04, (0, 0, 0.04 + (SHOULDER - 0.04) / 2), s, vertices=20)
knuckle("shoulder", SHOULDER, s)
export("glim_base")

# One arm segment: two parallel rods either side of the arm's plane, a spring beside them and the far knuckle. The
# rods are a little stouter than a real lamp's, so the arm still reads at desk scale in the light-table window.
reset()
e, s = enamel(), steel()
for y in (-0.016, 0.016):
    rod = cylinder(f"rod_{y}", 0.0085, ARM, (0, y, ARM / 2), e, vertices=14)
    smooth(rod)
cylinder("spring", 0.0055, ARM * 0.62, (0.016, 0, ARM * 0.45), s, vertices=10)
box("spring_tab_lo", (-0.004, -0.018, ARM * 0.12), (0.02, 0.018, ARM * 0.14), s)
box("spring_tab_hi", (-0.004, -0.018, ARM * 0.76), (0.02, 0.018, ARM * 0.78), s)
knuckle("elbow", ARM, s)
export("glim_arm")

# The shade: a flared frustum with a rounded crown, mouth facing down (-Z here, -Y in the app), the crown's back
# knuckle at the origin. Its outside is enamel, thickened outward; a smaller inner frustum, faced inward and clear of
# the shell so the two never fight for depth, glows warm.
reset()
e, s = enamel(), steel()
warm = material("glim_inner", (1.0, 0.78, 0.45), roughness=0.6, emission=(1.0, 0.72, 0.38), strength=2.5)
DEPTH, TOP, MOUTH = 0.11, 0.032, 0.068
OFF = 0.045  # the shade hangs forward of its knuckle, along +X
bpy.ops.mesh.primitive_cone_add(vertices=40, radius1=MOUTH, radius2=TOP, depth=DEPTH, end_fill_type="NOTHING", location=(OFF, 0, -DEPTH / 2))
shell = bpy.context.active_object; shell.name = "shell"
sol = shell.modifiers.new("solid", "SOLIDIFY"); sol.thickness = 0.003; sol.offset = 1.0
shell.data.materials.append(e)
smooth(shell)
bpy.ops.mesh.primitive_uv_sphere_add(segments=32, ring_count=12, radius=TOP, location=(OFF, 0, 0))
crown = bpy.context.active_object; crown.name = "crown"
crown.scale = (1, 1, 0.55)
crown.data.materials.append(e)
smooth(crown)
bpy.ops.mesh.primitive_cone_add(vertices=40, radius1=MOUTH - 0.009, radius2=TOP - 0.008, depth=DEPTH - 0.01, end_fill_type="NOTHING", location=(OFF, 0, -DEPTH / 2 - 0.002))
inner = bpy.context.active_object; inner.name = "inner"
bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.flip_normals(); bpy.ops.object.mode_set(mode="OBJECT")
inner.data.materials.append(warm)
smooth(inner)
box("neck", (0, -0.008, -0.006), (OFF - 0.01, 0.008, 0.006), s, bevel=0.003)
knuckle("wrist", 0, s, axis_len=0.04)
# A small rim ring at the mouth, so the edge reads as turned metal.
bpy.ops.mesh.primitive_torus_add(major_radius=MOUTH + 0.001, minor_radius=0.0025, major_segments=48, minor_segments=8, location=(OFF, 0, -DEPTH))
rim = bpy.context.active_object; rim.name = "rim"; rim.data.materials.append(s)
smooth(rim)
export("glim_head")
