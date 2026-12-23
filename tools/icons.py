#!/usr/bin/env python3
"""Makes every icon of an app from apps/<id>/icon.svg.

The drawing is 108 x 108, like an Android adaptive icon, in the style of the LastStats logo: one <rect>
for the background, then <path> elements (fill, or a round stroke), kept inside the middle 66 x 66
(Android cuts the rest). A colour is #RRGGBB or url(#id) of a gradient in user space; the gradient
named "shine" is a highlight, left out of the single colour icon.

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


def vector(shapes, gradients, mono=False):
    """Android vector drawable. [mono]: one flat white shape, which the launcher tints."""
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- Made by tools/icons.py from icon.svg -->',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    xmlns:aapt="http://schemas.android.com/aapt"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    for s in shapes:
        stroke = s.get("stroke")
        paint = stroke or s.get("fill")
        attr = "strokeColor" if stroke else "fillColor"
        ref = paint.startswith("url(#")
        if mono and ref and paint[5:-1] == "shine":
            continue  # a highlight adds nothing to a single colour
        out += ['    <path', f'        android:pathData="{s.get("d")}"']
        if stroke:
            out += [f'        android:strokeWidth="{s.get("stroke-width")}"',
                    '        android:strokeLineCap="round"', '        android:strokeLineJoin="round"']
        if mono or not ref:
            out[-1] += ""
            out += [f'        android:{attr}="{"#FFFFFFFF" if mono else paint}" />']
        else:
            out[-1] += ">"
            out += [f'        <aapt:attr name="android:{attr}">', *gradients[paint[5:-1]], '        </aapt:attr>', '    </path>']
    return "\n".join(out + ["</vector>", ""])


def argb(color, opacity):
    return f"#{round(float(opacity) * 255):02X}{color[1:]}"


def read_gradients(root):
    """The <linearGradient> and <radialGradient> of <defs> (user space coordinates only), as Android XML."""
    found = {}
    for g in root.iter():
        kind = g.tag.removeprefix(SVG)
        if kind == "linearGradient":
            head = (f'android:type="linear" android:startX="{g.get("x1")}" android:startY="{g.get("y1")}" '
                    f'android:endX="{g.get("x2")}" android:endY="{g.get("y2")}"')
        elif kind == "radialGradient":
            head = (f'android:type="radial" android:centerX="{g.get("cx")}" android:centerY="{g.get("cy")}" '
                    f'android:gradientRadius="{g.get("r")}"')
        else:
            continue
        stops = [f'                <item android:offset="{s.get("offset")}" '
                 f'android:color="{argb(s.get("stop-color"), s.get("stop-opacity", "1"))}" />' for s in g]
        found[g.get("id")] = [f'            <gradient {head}>', *stops, '            </gradient>']
    return found


def build(app):
    root = ET.parse(app / "icon.svg").getroot()
    bg = root.find(SVG + "rect").get("fill")
    shapes = root.findall(SVG + "path")
    gradients = read_gradients(root)

    res = app / "android/src/main/res"
    for folder in ("drawable", "mipmap-anydpi", "values"):
        (res / folder).mkdir(parents=True, exist_ok=True)
    (res / "drawable/ic_launcher_foreground.xml").write_text(vector(shapes, gradients))
    (res / "drawable/ic_launcher_monochrome.xml").write_text(vector(shapes, gradients, mono=True))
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
