#!/usr/bin/env python3
"""Render the Karbyn OS logo and boot animation from one set of coordinates.

Usage:
    render_branding.py logo
    render_branding.py bootanimation [SIZE ...]
"""

import io
import math
import sys
import zipfile
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ART = ROOT / "art"
KARBYN = ROOT / "vendor/karbyn"
BOOTANIMATION = KARBYN / "branding/bootanimation"
SHARED_DRAWABLES = KARBYN / "ui/res/drawable"
VAULT_DRAWABLES = KARBYN / "apps/Vault/res/drawable"
SETUP_DRAWABLES = KARBYN / "overlay/packages/apps/SetupWizard2/res/drawable"

FOREGROUND = (238, 241, 236)
ACCENT = (198, 241, 53)
BACKGROUND = (0, 0, 0)

# Coordinates are in a 1080x1080 space and scaled on output.
CANVAS = 1080
SIZES = (1080, 1280, 1344, 1440, 1600)
FPS = 60
INTRO_FRAMES = 126
LOOP_FRAMES = 96
OUTRO_FRAMES = 18

ATOM = 25
BOND = 17
TRIPLE_GAP = 33

# The K: a triple bond as the stem, two single bonds as the arms.
MARK = {
    "stem_top": (420, 300),
    "stem_bottom": (420, 600),
    "arm_top": (668, 300),
    "arm_joint": (524, 450),
    "arm_bottom": (668, 600),
}
ARMS = ("arm_top", "arm_joint", "arm_bottom")
CHAIN_ORDER = ("stem_top", "stem_bottom", *ARMS)
CHAIN_STEP = 150
CHAIN_Y = 450
OUTER_ATOMS = 3

WORDMARK_TOP = 742
WORDMARK_HEIGHT = 58
WORDMARK_STROKE = 8
WORDMARK_SPACING = 30


def arc(cx, cy, rx, ry, start, end, steps=14):
    angles = np.linspace(math.radians(start), math.radians(end), steps)
    return [(cx + rx * math.cos(a), cy + ry * math.sin(a)) for a in angles]


# Each glyph is (width, strokes) in units of the cap height.
GLYPHS = {
    "K": (0.60, [[(0, 0), (0, 1)], [(0.60, 0), (0.16, 0.5), (0.60, 1)]]),
    "A": (0.76, [[(0, 1), (0.38, 0), (0.76, 1)]]),
    "R": (0.60, [[(0, 1), (0, 0), *arc(0.33, 0.27, 0.27, 0.27, -90, 90), (0, 0.54)],
                 [(0.33, 0.54), (0.60, 1)]]),
    "B": (0.62, [[(0, 0.48), (0, 0), *arc(0.32, 0.24, 0.24, 0.24, -90, 90), (0, 0.48)],
                 [(0, 0.48), (0, 1), *reversed(arc(0.36, 0.74, 0.26, 0.26, -90, 90)), (0, 0.48)]]),
    "Y": (0.72, [[(0, 0), (0.36, 0.52), (0.72, 0)], [(0.36, 0.52), (0.36, 1)]]),
    "N": (0.66, [[(0, 1), (0, 0), (0.66, 1), (0.66, 0)]]),
    "O": (0.88, [arc(0.44, 0.5, 0.44, 0.5, 0, 360, 40)]),
    "S": (0.56, [[*arc(0.28, 0.25, 0.27, 0.25, -25, -270, 18),
                  *arc(0.28, 0.75, 0.28, 0.25, -90, 155, 18)]]),
    " ": (0.30, []),
}


def wordmark_strokes(text="KARBYN OS"):
    widths = [GLYPHS[c][0] * WORDMARK_HEIGHT for c in text]
    x = (CANVAS - sum(widths) - WORDMARK_SPACING * (len(text) - 1)) / 2
    strokes = []
    for char, width in zip(text, widths):
        for stroke in GLYPHS[char][1]:
            strokes.append([(x + px * WORDMARK_HEIGHT, WORDMARK_TOP + py * WORDMARK_HEIGHT)
                            for px, py in stroke])
        x += width + WORDMARK_SPACING
    return strokes


def smooth(t):
    t = min(max(t, 0.0), 1.0)
    return t * t * t * (t * (t * 6 - 15) + 10)


def lerp(a, b, t):
    return a + (b - a) * t


class Frame:
    """Additive canvas with analytically antialiased capsules."""

    def __init__(self, size):
        self.scale = size / CANVAS
        self.size = size
        self.pixels = np.zeros((size, size, 3), np.float32)

    def capsule(self, a, b, width, color, alpha=1.0, glow=0.0, glow_radius=34, cover_below=False):
        if alpha <= 0:
            return
        s = self.scale
        ax, ay, bx, by = a[0] * s, a[1] * s, b[0] * s, b[1] * s
        radius = width * s / 2
        reach = radius + 2 + (glow_radius * s * 3 if glow > 0 else 0)
        x0, x1 = max(int(min(ax, bx) - reach), 0), min(int(max(ax, bx) + reach) + 1, self.size)
        y0, y1 = max(int(min(ay, by) - reach), 0), min(int(max(ay, by) + reach) + 1, self.size)
        if x0 >= x1 or y0 >= y1:
            return
        ys, xs = np.mgrid[y0:y1, x0:x1].astype(np.float32) + 0.5
        dx, dy = bx - ax, by - ay
        length = dx * dx + dy * dy
        t = np.clip(((xs - ax) * dx + (ys - ay) * dy) / length, 0, 1) if length else 0
        distance = np.hypot(xs - ax - t * dx, ys - ay - t * dy) - radius
        cover = np.clip(0.5 - distance, 0, 1) * alpha
        color = np.array(color, np.float32)
        region = self.pixels[y0:y1, x0:x1]
        if glow > 0:
            halo = np.exp(-np.square(np.maximum(distance, 0) / (glow_radius * s))) * glow * alpha
            np.maximum(region, halo[..., None] * color, out=region)
        if cover_below:
            region *= 1 - cover[..., None]
            region += cover[..., None] * color
        else:
            np.maximum(region, cover[..., None] * color, out=region)

    def image(self):
        return Image.fromarray(np.clip(self.pixels + 0.5, 0, 255).astype(np.uint8), "RGB")


def triple_bond(a, b, spread=1.0):
    length = math.dist(a, b)
    nx, ny = -(b[1] - a[1]) / length, (b[0] - a[0]) / length
    for offset in (-TRIPLE_GAP * spread, 0, TRIPLE_GAP * spread):
        yield ((a[0] + nx * offset, a[1] + ny * offset), (b[0] + nx * offset, b[1] + ny * offset))


def draw_wordmark(frame, alpha):
    for stroke in wordmark_strokes():
        for a, b in zip(stroke, stroke[1:]):
            frame.capsule(a, b, WORDMARK_STROKE, FOREGROUND, alpha)


def draw_mark(frame, pulse=None, alpha=1.0):
    """Draw the K. `pulse` is the 0..1 phase of a glow that travels from the stem to the arms."""
    for index, (a, b) in enumerate(triple_bond(MARK["stem_top"], MARK["stem_bottom"])):
        level = 0.0
        if pulse is not None:
            level = 0.30 * max(0.0, math.cos(2 * math.pi * (pulse - index / 8))) ** 3
        frame.capsule(a, b, BOND, ACCENT, alpha, level)
    level = 0.0
    if pulse is not None:
        level = 0.22 * max(0.0, math.cos(2 * math.pi * (pulse - 0.42))) ** 3
    for start, end in zip(ARMS, ARMS[1:]):
        frame.capsule(MARK[start], MARK[end], BOND, FOREGROUND, alpha, level)


def chain_position(index, time):
    x = CANVAS / 2 + (index - 2) * CHAIN_STEP
    return x, CHAIN_Y + 20 * math.sin(index * 1.25 + time * 11)


def intro_frame(size, number):
    frame = Frame(size)
    time = number / FPS
    fold = smooth((time - 0.95) / 0.6)
    atoms = 1 - smooth((time - 1.3) / 0.35)
    count = len(CHAIN_ORDER)

    chain = {}
    grown = {}
    for index in range(-OUTER_ATOMS, count + OUTER_ATOMS):
        delay = 0.10 * abs(index - 2)
        grown[index] = smooth((time - delay) / 0.3)
        x, y = chain_position(index, time)
        settle = 1 - fold
        chain[index] = (x, lerp(CHAIN_Y, y, settle))

    points = {}
    for index, name in enumerate(CHAIN_ORDER):
        x, y = chain[index]
        tx, ty = MARK[name]
        points[name] = (lerp(x, tx, fold), lerp(y, ty, fold))
    for index, name in enumerate(CHAIN_ORDER):
        chain[index] = points[name]

    outer = 1 - smooth((time - 0.9) / 0.3)
    link = 1 - smooth((time - 0.95) / 0.25)
    for index in range(-OUTER_ATOMS, count + OUTER_ATOMS - 1):
        a, b = chain[index], chain[index + 1]
        inside = 0 <= index < count - 1
        shown = min(grown[index], grown[index + 1]) * (1.0 if inside else outer)
        if index == 1:
            shown *= link
        width = lerp(9, BOND, fold if inside else 0)
        if index % 2 == 0:
            spread = 0.62
            if index == 0:
                spread = lerp(0.62, 1, fold)
            elif index == 2:
                spread = lerp(0.62, 0, smooth((time - 0.8) / 0.3))
            color = ACCENT if index == 0 else FOREGROUND
            for start, end in triple_bond(a, b, spread):
                frame.capsule(start, end, width, color, shown)
        else:
            frame.capsule(a, b, width, FOREGROUND, shown)
    for index, point in chain.items():
        inside = 0 <= index < count
        color = ACCENT if index in (0, 1) else FOREGROUND
        shown = grown[index] * (atoms if inside else outer)
        frame.capsule(point, point, 2 * ATOM * grown[index], color, shown, cover_below=True)

    draw_wordmark(frame, smooth((time - 1.45) / 0.5))
    return frame.image()


def loop_frame(size, number):
    frame = Frame(size)
    # Offset so that the loop starts with every pulse at zero, matching the last intro frame.
    draw_mark(frame, pulse=(number / LOOP_FRAMES + 0.68) % 1)
    draw_wordmark(frame, 1.0)
    return frame.image()


def outro_frame(size, number):
    frame = Frame(size)
    alpha = 1 - smooth((number + 1) / OUTRO_FRAMES)
    draw_mark(frame, alpha=alpha)
    draw_wordmark(frame, alpha)
    return frame.image()


PARTS = (
    ("part0", INTRO_FRAMES, intro_frame, "c 1 0"),
    ("part1", LOOP_FRAMES, loop_frame, "p 0 0"),
    ("part2", OUTRO_FRAMES, outro_frame, "c 1 0"),
)


def encode(job):
    render, size, number = job
    image = render(size, number)
    box = image.getbbox() or (0, 0, 1, 1)
    buffer = io.BytesIO()
    image.crop(box).quantize(256, dither=Image.Dither.NONE).save(buffer, "PNG", optimize=True)
    return buffer.getvalue(), f"{box[2] - box[0]}x{box[3] - box[1]}+{box[0]}+{box[1]}"


def store(archive, name, data):
    # bootanimation maps the frames straight from the zip, so entries must not be compressed.
    archive.writestr(zipfile.ZipInfo(name, (2009, 1, 1, 0, 0, 0)), data, zipfile.ZIP_STORED)


def write_bootanimation(size, pool):
    BOOTANIMATION.mkdir(parents=True, exist_ok=True)
    path = BOOTANIMATION / f"{size}.zip"
    background = "#%02x%02x%02x" % BACKGROUND
    with zipfile.ZipFile(path, "w") as archive:
        lines = [f"{size} {size} {FPS}"]
        lines += [f"{mode} {name} {background}" for name, _, _, mode in PARTS]
        store(archive, "desc.txt", "\n".join(lines) + "\n\n")
        for name, count, render, _ in PARTS:
            frames = list(pool.map(encode, [(render, size, n) for n in range(count)], chunksize=4))
            for number, (data, _) in enumerate(frames):
                store(archive, f"{name}/{number:05d}.png", data)
            store(archive, f"{name}/trim.txt", "".join(f"{trim}\n" for _, trim in frames))
    print(f"{path.relative_to(ROOT).as_posix()}: {path.stat().st_size / 1e6:.1f} MB")


def svg_line(points, color, width):
    path = " ".join(f"{x:.1f},{y:.1f}" for x, y in points)
    return (f'<polyline points="{path}" fill="none" stroke="{color}" stroke-width="{width}" '
            'stroke-linecap="round" stroke-linejoin="round"/>')


def write_svg(path, view_box, with_wordmark, foreground, accent):
    body = [svg_line(pair, accent, BOND) for pair in triple_bond(MARK["stem_top"], MARK["stem_bottom"])]
    body.append(svg_line([MARK[name] for name in ARMS], foreground, BOND))
    if with_wordmark:
        body += [svg_line(stroke, foreground, WORDMARK_STROKE) for stroke in wordmark_strokes()]
    path.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view_box}">\n  '
                    + "\n  ".join(body) + "\n</svg>\n", encoding="utf-8", newline="\n")
    print(path.relative_to(ROOT).as_posix())


def write_vector(path, size_dp, viewport, foreground, accent, tint=None):
    """Write the K as an Android vector drawable, centred in a square viewport."""
    left = (MARK["stem_top"][0] - TRIPLE_GAP + MARK["arm_top"][0] - viewport) / 2
    top = (MARK["stem_top"][1] + MARK["stem_bottom"][1] - viewport) / 2
    strokes = [(pair, accent) for pair in triple_bond(MARK["stem_top"], MARK["stem_bottom"])]
    strokes.append(([MARK[name] for name in ARMS], foreground))
    lines = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             f'    android:width="{size_dp}dp"',
             f'    android:height="{size_dp}dp"']
    if tint:
        lines.append(f'    android:tint="{tint}"')
    lines += [f'    android:viewportWidth="{viewport}"', f'    android:viewportHeight="{viewport}">']
    for points, color in strokes:
        data = " L".join(f"{x - left:.1f},{y - top:.1f}" for x, y in points)
        lines += ["    <path",
                  f'        android:pathData="M{data}"',
                  '        android:strokeLineCap="round"',
                  '        android:strokeLineJoin="round"',
                  f'        android:strokeWidth="{BOND}"',
                  f'        android:strokeColor="{color}" />']
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n</vector>\n", encoding="utf-8", newline="\n")
    print(path.relative_to(ROOT).as_posix())


def write_logo():
    ART.mkdir(exist_ok=True)
    fg, accent = "#%02x%02x%02x" % FOREGROUND, "#%02x%02x%02x" % ACCENT
    square = "310 230 440 440"
    full = "240 240 600 620"
    write_svg(ART / "mark-dark.svg", square, False, fg, accent)
    write_svg(ART / "mark-light.svg", square, False, "#10120e", "#5f8a00")
    write_svg(ART / "logo-dark.svg", full, True, fg, accent)
    write_svg(ART / "logo-light.svg", full, True, "#10120e", "#5f8a00")
    write_vector(SHARED_DRAWABLES / "mark.xml", 72, 340, fg, accent)
    write_vector(VAULT_DRAWABLES / "launcher_foreground.xml", 108, 760, fg, accent)
    write_vector(SETUP_DRAWABLES / "grapheneos_icon.xml", 64, 340, "#000000", "#000000",
                 tint="?android:attr/textColorPrimary")
    frame = Frame(1600)
    draw_mark(frame)
    draw_wordmark(frame, 1.0)
    frame.image().save(ART / "logo.png")
    print("art/logo.png")


def main(argv):
    if argv[:1] == ["logo"] and len(argv) == 1:
        write_logo()
    elif argv[:1] == ["bootanimation"]:
        sizes = [int(size) for size in argv[1:]] or SIZES
        with ProcessPoolExecutor() as pool:
            for size in sizes:
                write_bootanimation(size, pool)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
