"""Render the Karbyn OS wallpaper with Blender.

Usage:
    blender -b --factory-startup --python-exit-code 1 --python tools/render_wallpaper.py -- \
        OUTPUT [WIDTH] [SAMPLES]
"""

import math
import random
import sys

import bpy
from mathutils import Vector

ASPECT = 3120 / 1440
LIME = (0.56, 0.88, 0.035)
COOL = (0.80, 0.90, 1.0)


def material(name, color, metallic, roughness, emission=None, strength=0.0, coat=0.0):
    result = bpy.data.materials.new(name)
    result.use_nodes = True
    shader = next(n for n in result.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    shader.inputs["Base Color"].default_value = (*color, 1)
    shader.inputs["Metallic"].default_value = metallic
    shader.inputs["Roughness"].default_value = roughness
    shader.inputs["Coat Weight"].default_value = coat
    if emission:
        shader.inputs["Emission Color"].default_value = (*emission, 1)
        shader.inputs["Emission Strength"].default_value = strength
    return result


def look_at(item, target):
    item.rotation_euler = (Vector(target) - item.location).to_track_quat("-Z", "Y").to_euler()


def area_light(location, target, size, power, color):
    data = bpy.data.lights.new("light", "AREA")
    data.shape = "RECTANGLE"
    data.size, data.size_y = size
    data.energy = power
    data.color = color
    light = bpy.data.objects.new("light", data)
    light.location = location
    bpy.context.collection.objects.link(light)
    look_at(light, target)


def camera(location, target, lens, focus, stop):
    data = bpy.data.cameras.new("camera")
    data.lens = lens
    data.sensor_fit = "VERTICAL"
    data.dof.use_dof = True
    data.dof.focus_distance = (Vector(focus) - Vector(location)).length
    data.dof.aperture_fstop = stop
    result = bpy.data.objects.new("camera", data)
    result.location = location
    bpy.context.collection.objects.link(result)
    look_at(result, target)
    bpy.context.scene.camera = result


def strand(points, radius, surface):
    data = bpy.data.curves.new("strand", "CURVE")
    data.dimensions = "3D"
    data.bevel_depth = radius
    data.bevel_resolution = 2
    for line in points:
        spline = data.splines.new("POLY")
        spline.points.add(len(line) - 1)
        spline.points.foreach_set("co", [value for x, y, z in line for value in (x, y, z, 1)])
        spline.use_smooth = True
    data.materials.append(surface)
    bpy.context.collection.objects.link(bpy.data.objects.new("strand", data))


def fibers():
    """A twisted ribbon of carbon fibres, one of them glowing."""
    random.seed(11)
    steps = 320
    count = 760

    def point(side, t, phase):
        turn = -0.55 + 5.2 * smooth(t) + 0.25 * math.sin(4.0 * t)
        width = 1.75 - 0.95 * math.exp(-((t - 0.47) / 0.17) ** 2)
        center_x = 0.95 - 1.5 * math.exp(-((t - 0.30) / 0.30) ** 2) + 1.0 * t * t
        x = center_x + side * width * math.cos(turn)
        y = side * width * math.sin(turn)
        wave = 0.05 * math.sin(7 * t + 5 * side) + 0.012 * math.sin(23 * t + phase)
        return x + wave * math.sin(turn), y - wave * math.cos(turn), -5.6 + 11.2 * t

    def smooth(t):
        return t * t * (3 - 2 * t)

    dark, glow = [], []
    for i in range(count):
        side = 2 * i / (count - 1) - 1
        phase = random.uniform(0, 6.28)
        line = [point(side, k / (steps - 1), phase) for k in range(steps)]
        (glow if i == 588 else dark).append(line)
    strand(dark, 0.0047, material("fibre", (0.20, 0.215, 0.20), 0.9, 0.34))
    strand(glow, 0.0062, material("glow", (0, 0, 0), 0, 0.5, LIME, 1.6))

    area_light((-6.0, -6.5, 3.5), (0, 0, 0.6), (3.0, 8), 400, COOL)
    area_light((6.5, -2.5, -2.5), (0.3, 0, -1.5), (2.0, 6), 120, COOL)
    area_light((3.5, 5.5, 2.5), (0.4, 0, 0.5), (1.6, 8), 900, LIME)
    camera((0, -14, 0), (0, 0, 0), 52, (0.2, -0.9, 0), 0.7)


def render(output, width, samples):
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.render.resolution_x = width
    scene.render.resolution_y = round(width * ASPECT)
    scene.render.resolution_percentage = 100
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 6
    preferences = bpy.context.preferences.addons["cycles"].preferences
    for kind in ("OPTIX", "CUDA", "HIP"):
        try:
            preferences.compute_device_type = kind
        except TypeError:
            continue
        preferences.get_devices()
        if any(device.type == kind for device in preferences.devices):
            for device in preferences.devices:
                device.use = device.type == kind
            scene.cycles.device = "GPU"
            break
    world = scene.world or bpy.data.worlds.new("world")
    scene.world = world
    world.use_nodes = True
    background = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")
    background.inputs["Color"].default_value = (0.0040, 0.0046, 0.0038, 1)
    # AgX would wash the lime out.
    scene.view_settings.view_transform = "Standard"
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = output
    bpy.ops.render.render(write_still=True)


def main():
    arguments = sys.argv[sys.argv.index("--") + 1:]
    if not arguments:
        sys.exit(__doc__)
    for item in list(bpy.data.objects):
        bpy.data.objects.remove(item)
    fibers()
    render(arguments[0], int(arguments[1]) if len(arguments) > 1 else 1440,
           int(arguments[2]) if len(arguments) > 2 else 256)


main()
