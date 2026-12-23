#!/usr/bin/env python3
"""Makes every icon of an app from apps/<id>/icon.svg.

The drawing is 108 x 108, like an Android adaptive icon: one <rect> for the background, then plain
<path fill d> elements, kept inside the middle 66 x 66 (Android cuts the rest).

Usage: pip install cairosvg pillow ; python tools/icons.py [id ...]
"""
import io
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

import cairosvg
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SVG = "{http://www.w3.org/2000/svg}"


def vector(paths, mono):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- Made by tools/icons.py from icon.svg -->',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    for color, d in paths:
        out += ['    <path', f'        android:fillColor="{mono or color}"', f'        android:pathData="{d}" />']
    return "\n".join(out + ["</vector>", ""])


def luminance(c):
    r, g, b = (int(c[i:i + 2], 16) / 255 for i in (1, 3, 5))
    return 0.299 * r + 0.587 * g + 0.114 * b


def monochrome(paths):
    """Android tints this one with a single colour: light details drawn on a dark shape become holes in it."""
    if not any(luminance(c) > 0.6 for c, _ in paths):
        return vector(paths, "#FFFFFFFF")
    dark = [d for c, d in paths if luminance(c) <= 0.6]
    light = [d for c, d in paths if luminance(c) > 0.6]
    out = vector([("#FFFFFFFF", " ".join(dark + light))], None)
    return out.replace('        android:pathData=', '        android:fillType="evenOdd"\n        android:pathData=')


def build(app):
    root = ET.parse(app / "icon.svg").getroot()
    bg = root.find(SVG + "rect").get("fill")
    paths = [(p.get("fill"), p.get("d")) for p in root.findall(SVG + "path")]

    res = app / "android/src/main/res"
    for folder in ("drawable", "mipmap-anydpi", "values"):
        (res / folder).mkdir(parents=True, exist_ok=True)
    (res / "drawable/ic_launcher_foreground.xml").write_text(vector(paths, None))
    (res / "drawable/ic_launcher_monochrome.xml").write_text(monochrome(paths))
    (res / "values/ic_launcher.xml").write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">{bg}</color>\n</resources>\n')
    (res / "mipmap-anydpi/ic_launcher.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
        '</adaptive-icon>\n')

    # What a launcher shows is the middle 72 of 108: the other systems get the same framing
    full = Image.open(io.BytesIO(cairosvg.svg2png(url=str(app / "icon.svg"), output_width=1536, output_height=1536))).convert("RGB")
    square = full.crop((256, 256, 1280, 1280))

    ios = app / "ios/Assets.xcassets/AppIcon.appiconset"
    ios.mkdir(parents=True, exist_ok=True)
    square.save(ios / "icon-1024.png")
    (ios / "Contents.json").write_text(
        '{\n  "images" : [ { "filename" : "icon-1024.png", "idiom" : "universal", "platform" : "ios", "size" : "1024x1024" } ],\n'
        '  "info" : { "author" : "xcode", "version" : 1 }\n}\n')
    (app / "ios/Assets.xcassets/Contents.json").write_text('{\n  "info" : { "author" : "xcode", "version" : 1 }\n}\n')

    # Computers: rounded square with a small margin
    mask = Image.new("L", (2048, 2048), 0)
    ImageDraw.Draw(mask).rounded_rectangle((100, 100, 1947, 1947), 420, fill=255)
    round_icon = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    round_icon.paste(square, (0, 0), mask.resize((1024, 1024), Image.LANCZOS))
    icons = app / "desktop/icons"
    resources = app / "desktop/src/main/resources"
    icons.mkdir(parents=True, exist_ok=True)
    resources.mkdir(parents=True, exist_ok=True)
    round_icon.resize((512, 512), Image.LANCZOS).save(icons / "icon.png")
    round_icon.resize((256, 256), Image.LANCZOS).save(resources / "icon.png")
    round_icon.save(icons / "icon.ico", sizes=[(s, s) for s in (16, 24, 32, 48, 64, 128, 256)])
    round_icon.save(icons / "icon.icns")
    print("ok", app.name)


wanted = sys.argv[1:] or [p.parent.name for p in sorted(ROOT.glob("apps/*/icon.svg"))]
for name in wanted:
    build(ROOT / "apps" / name)
