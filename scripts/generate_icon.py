#!/usr/bin/env python3
"""Generate every NimStream launcher and brand asset from the two masters in scripts/brand.

  brand/nimstream_mark.png   cyan N mark, transparent, no text
  brand/nimstream_logo.png   cyan N mark with the NIMSTREAM wordmark, transparent

Outputs:
  res/drawable/ic_launcher_background.xml
  res/mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml
  res/mipmap-*/ic_launcher_foreground.png, ic_launcher_monochrome.png  (adaptive layers, 108dp)
  res/mipmap-*/ic_launcher.png, ic_launcher_round.png                 (legacy, 48dp)
  res/drawable-nodpi/logo_nimstream.png                               (in-app logo with text)
  docs/brand/icon-512.png
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
RES = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "app/src/main/res")
BRAND = os.path.join(ROOT, "docs/brand")

BG = (35, 39, 46)
BG_HEX = "#23272E"
SS = 4

DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}


def tight(img):
    box = img.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox()
    return img.crop(box)


MARK = tight(Image.open(os.path.join(HERE, "brand/nimstream_mark.png")).convert("RGBA"))
LOGO = tight(Image.open(os.path.join(HERE, "brand/nimstream_logo.png")).convert("RGBA"))


def max_radius(img):
    ys, xs = np.where(np.asarray(img.getchannel("A")) > 128)
    cx, cy = (img.width - 1) / 2, (img.height - 1) / 2
    return float(np.max(np.hypot(xs - cx, ys - cy)))


MARK_R = max_radius(MARK)


def glyph(size, radius_frac, white=False):
    scale = (radius_frac * size) / MARK_R
    w, h = max(1, round(MARK.width * scale)), max(1, round(MARK.height * scale))
    g = MARK.resize((w, h), Image.LANCZOS)
    if white:
        solid = Image.new("RGBA", g.size, (255, 255, 255, 255))
        solid.putalpha(g.getchannel("A"))
        g = solid
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    layer.paste(g, ((size - w) // 2, (size - h) // 2), g)
    return layer


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)


def legacy(size, round_shape):
    big = size * SS
    base = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    if round_shape:
        d.ellipse((0, 0, big - 1, big - 1), fill=BG + (255,))
    else:
        d.rounded_rectangle((0, 0, big - 1, big - 1), radius=int(big * 0.22), fill=BG + (255,))
    base.alpha_composite(glyph(big, 0.37 if round_shape else 0.40))
    return base.resize((size, size), Image.LANCZOS)


for name, factor in DENSITIES.items():
    folder = os.path.join(RES, f"mipmap-{name}")
    canvas = round(108 * factor)
    fg = glyph(canvas * SS, 34 / 108).resize((canvas, canvas), Image.LANCZOS)
    mono = glyph(canvas * SS, 34 / 108, white=True).resize((canvas, canvas), Image.LANCZOS)
    save(fg, os.path.join(folder, "ic_launcher_foreground.png"))
    save(mono, os.path.join(folder, "ic_launcher_monochrome.png"))
    px = round(48 * factor)
    save(legacy(px, False), os.path.join(folder, "ic_launcher.png"))
    save(legacy(px, True), os.path.join(folder, "ic_launcher_round.png"))

with open(os.path.join(RES, "drawable/ic_launcher_background.xml"), "w", encoding="utf-8") as f:
    f.write(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<shape xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:shape="rectangle">\n'
        f'    <solid android:color="{BG_HEX}" />\n'
        "</shape>\n"
    )

ADAPTIVE = (
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@drawable/ic_launcher_background" />\n'
    '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
    '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
    "</adaptive-icon>\n"
)
for n in ("ic_launcher.xml", "ic_launcher_round.xml"):
    with open(os.path.join(RES, "mipmap-anydpi-v26", n), "w", encoding="utf-8") as f:
        f.write(ADAPTIVE)

logo_w = 720
logo = LOGO.resize((logo_w, round(LOGO.height * logo_w / LOGO.width)), Image.LANCZOS)
save(logo, os.path.join(RES, "drawable-nodpi/logo_nimstream.png"))

store = Image.new("RGBA", (512 * SS, 512 * SS), BG + (255,))
store.alpha_composite(glyph(512 * SS, 0.36))
save(store.resize((512, 512), Image.LANCZOS).convert("RGB"), os.path.join(BRAND, "icon-512.png"))
print("done; mark radius", round(MARK_R, 1))
