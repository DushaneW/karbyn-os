#!/usr/bin/env python3
"""Write the icons and clock digits from icons.py as Android vector drawables."""

import re
from pathlib import Path

from icons import DIGIT_STROKE, DIGITS, ICONS, STROKE

KARBYN = Path(__file__).resolve().parent.parent / "vendor/karbyn"
ICON_DRAWABLES = KARBYN / "icons/res/drawable"
DIGIT_DRAWABLES = KARBYN / "apps/Home/res/drawable"
DIGIT_HEIGHT = 96


def vector(target, width, height, viewport, paths, stroke, shift=0.0):
    lines = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             f'    android:width="{width:g}dp"', f'    android:height="{height:g}dp"',
             f'    android:viewportWidth="{viewport[0]:g}"',
             f'    android:viewportHeight="{viewport[1]:g}">']
    indent = "    "
    if shift:
        lines.append(f'    <group android:translateX="{shift:g}" android:translateY="{shift:g}">')
        indent *= 2
    for path, color in paths:
        # Trailing zeros only pad the source for reading.
        path = re.sub(r"(\.\d*?)0+(?=\D|$)", r"\1", path)
        path = re.sub(r"\.(?=\D|$)", "", path)
        lines += [f"{indent}<path",
                  f'{indent}    android:pathData="{path}"',
                  f'{indent}    android:strokeColor="{color}"',
                  f'{indent}    android:strokeLineCap="round"',
                  f'{indent}    android:strokeLineJoin="round"',
                  f'{indent}    android:strokeWidth="{stroke:g}" />']
    if shift:
        lines.append("    </group>")
    target.write_text("\n".join(lines) + "\n</vector>\n", encoding="utf-8", newline="\n")


def main():
    for name, paths in ICONS.items():
        vector(ICON_DRAWABLES / f"icon_{name}.xml", 24, 24, (24, 24),
               [(path, "?attr/accent" if accent else "@color/text") for path, accent in paths],
               STROKE)
    for digit, (width, path) in DIGITS.items():
        full = (width + DIGIT_STROKE, 1 + DIGIT_STROKE)
        vector(DIGIT_DRAWABLES / f"digit_{digit}.xml", full[0] * DIGIT_HEIGHT, full[1] * DIGIT_HEIGHT, full,
               [(path, "#ffffff")], DIGIT_STROKE, DIGIT_STROKE / 2)
    print(f"{len(ICONS)} icons and {len(DIGITS)} digits")


if __name__ == "__main__":
    main()
