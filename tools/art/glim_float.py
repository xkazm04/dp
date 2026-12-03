"""Glim as it floats over the table: a small lamp creature in parts the app poses (real size, metres).

    glim_head.glb   a white helmet head round its pivot at the origin, its face to the front: a glowing amber disc in a
                    turned bezel, like a lamp's lens. The app turns it to look at the place Glim talks about.
    glim_body.glb   the body under the head: a short neck, a tapering white cone, shoulder knuckles either side and a
                    small warm light at its tip. Its top is at the origin.
    glim_arm.glb    one thin jointed arm hanging down from its shoulder pivot at the origin: an upper rod, an elbow, a
                    forearm and a two-fingered tip. The app uses it for both arms, the right one turned round.

White enamel with a faint self-glow, so Glim reads in the dark studio; the face's warm light is in the model, and the
app adds a halo and a light whose colour follows Glim's mood. Blender is Z up and the exporter turns it Y up; the face
looks along Blender -Y, which is the app's +Z, toward the viewer.
"""
import math
import sys
import os
sys.path.insert(0, os.path.dirname(__file__))
from common import reset, material, box, cylinder, export, smooth  # noqa: E402
import bpy  # noqa: E402


def enamel():
    return material("glim_enamel", (0.93, 0.94, 0.95), roughness=0.25, emission=(0.80, 0.84, 0.90), strength=0.45)


def steel():
    return material("glim_steel", (0.55, 0.57, 0.60), metallic=0.8, roughness=0.3, emission=(0.40, 0.42, 0.46), strength=0.3)


def warm(strength):
    return material("glim_face", (1.0, 0.68, 0.28), roughness=0.5, emission=(1.0, 0.58, 0.2), strength=strength)


def sphere(name, r, loc, m, scale=(1, 1, 1), segments=40, rings=24):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, radius=r, location=loc)
    o = bpy.context.active_object
    o.name = name
    o.scale = scale
    o.data.materials.append(m)
    smooth(o)
    return o


# The head: a helmet a little deeper than it is wide, the face disc set into its front under a bezel ring.
reset()
e, s = enamel(), steel()
sphere("helmet", 0.105, (0, 0.012, 0), e, scale=(1.0, 0.92, 1.0))
bpy.ops.mesh.primitive_torus_add(major_radius=0.074, minor_radius=0.011, major_segments=56, minor_segments=12, location=(0, -0.083, 0), rotation=(math.pi / 2, 0, 0))
bezel = bpy.context.active_object; bezel.name = "bezel"; bezel.data.materials.append(s); smooth(bezel)
face = cylinder("face", 0.068, 0.012, (0, -0.08, 0), warm(2.6), rotation=(math.pi / 2, 0, 0), vertices=48)
smooth(face)
# A brighter core in the face, as a lamp's filament reads through its lens.
cylinder("core", 0.03, 0.004, (0, -0.088, 0), material("glim_core", (1.0, 0.9, 0.7), emission=(1.0, 0.85, 0.6), strength=5.0), rotation=(math.pi / 2, 0, 0), vertices=32)
# Ear knuckles where the head turns on the neck.
for x in (-0.1, 0.1):
    o = cylinder(f"ear_{x}", 0.02, 0.02, (x, 0.01, 0), s, rotation=(0, math.pi / 2, 0), vertices=20)
    smooth(o)
export("glim_head")

# The body: a neck, a cone tapering down, shoulder knuckles, and a small warm tip.
reset()
e, s = enamel(), steel()
cylinder("neck", 0.022, 0.05, (0, 0, -0.025), s, vertices=20)
bpy.ops.mesh.primitive_cone_add(vertices=48, radius1=0.075, radius2=0.022, depth=0.2, location=(0, 0, -0.15))
cone = bpy.context.active_object; cone.name = "cone"; cone.data.materials.append(e); smooth(cone)
sphere("collar", 0.075, (0, 0, -0.052), e, scale=(1, 1, 0.32))
for x in (-0.078, 0.078):
    sphere(f"shoulder_{x}", 0.016, (x, 0, -0.07), s, segments=20, rings=12)
sphere("tip", 0.022, (0, 0, -0.255), warm(3.0), segments=24, rings=14)
export("glim_body")

# One arm, hanging from its shoulder: upper rod, elbow, forearm, two fingers.
reset()
e, s = enamel(), steel()
UP, FORE = 0.13, 0.12
o = cylinder("upper", 0.0075, UP, (0, 0, -UP / 2), e, vertices=14); smooth(o)
sphere("elbow", 0.012, (0, 0, -UP), s, segments=16, rings=10)
o = cylinder("fore", 0.0065, FORE, (0, 0, -UP - FORE / 2), e, vertices=14); smooth(o)
for x in (-0.007, 0.007):
    box(f"finger_{x}", (x - 0.003, -0.003, -UP - FORE - 0.028), (x + 0.003, 0.003, -UP - FORE), s, bevel=0.0015)
export("glim_arm")
