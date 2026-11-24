"""Shared helpers for DP's scripted art. Run through Blender 4.2 in background mode, never by hand:

    "C:/Program Files/Blender Foundation/Blender 4.2/blender.exe" --background --factory-startup \
        --python tools/art/<prop>.py -- <out dir>

Every prop is built from primitives and modifiers in code, so the scripts are the source and every model can be rebuilt.
"""
import sys
import bpy
import bmesh
from mathutils import Vector


def out_dir() -> str:
    argv = sys.argv
    return argv[argv.index("--") + 1] if "--" in argv else "app/src/main/assets/art"


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def material(name, color, metallic=0.0, roughness=0.5, emission=None, strength=1.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    p = m.node_tree.nodes["Principled BSDF"]
    p.inputs["Base Color"].default_value = (*color, 1.0)
    p.inputs["Metallic"].default_value = metallic
    p.inputs["Roughness"].default_value = roughness
    if emission is not None:
        p.inputs["Emission Color"].default_value = (*emission, 1.0)
        p.inputs["Emission Strength"].default_value = strength
    return m


def box(name, lo, hi, mat, bevel=0.0, segments=2):
    """An axis-aligned box from corner lo to corner hi, optionally with bevelled edges."""
    lo, hi = Vector(lo), Vector(hi)
    bpy.ops.mesh.primitive_cube_add(size=1, location=(lo + hi) / 2)
    o = bpy.context.active_object
    o.name = name
    o.scale = hi - lo
    bpy.ops.object.transform_apply(scale=True)
    if bevel > 0:
        b = o.modifiers.new("bevel", "BEVEL")
        b.width = bevel
        b.segments = segments
        b.limit_method = "ANGLE"
    o.data.materials.append(mat)
    return o


def cylinder(name, radius, depth, location, mat, rotation=(0, 0, 0), vertices=24):
    bpy.ops.mesh.primitive_cylinder_add(radius=radius, depth=depth, location=location, rotation=rotation, vertices=vertices)
    o = bpy.context.active_object
    o.name = name
    o.data.materials.append(mat)
    return o


def smooth(o, angle=0.6):
    for p in o.data.polygons:
        p.use_smooth = True
    try:
        o.data.set_sharp_from_angle(angle=angle)
    except AttributeError:
        pass


def export(name):
    """Joins nothing; exports every object in the scene as one glTF binary, Y up, modifiers applied."""
    path = f"{out_dir()}/{name}.glb"
    bpy.ops.export_scene.gltf(filepath=path, export_format="GLB", export_apply=True, export_yup=True)
    print(f"wrote {path}")
