#!/usr/bin/env python3
"""Builds the dot font of the Nothing design: round dots on a 5 x 7 grid, the same in every app.

    pip install fonttools && python3 tools/dotfont.py

The digits must stay the same as in the clock, which also draws them dot by dot (DotDigits.kt).
"""
from pathlib import Path
import unicodedata

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

OUT = Path(__file__).resolve().parent.parent / "core/design/src/commonMain/composeResources/font/librairy_dot.ttf"

PITCH = 144     # from one dot to the next; seven rows are 0.72 em
RADIUS = 58     # 0.40 pitch: a fifth of the pitch stays empty between two dots
EM = 1400

# Rows from the top of a capital, "/" between rows. A letter with a tail has two more rows under the line.
G = {
    "0": "01110 10001 10001 10001 10001 10001 01110",
    "1": "00100 01100 00100 00100 00100 00100 01110",
    "2": "01110 10001 00001 00010 00100 01000 11111",
    "3": "11110 00001 00001 01110 00001 00001 11110",
    "4": "00010 00110 01010 10010 11111 00010 00010",
    "5": "11111 10000 11110 00001 00001 10001 01110",
    "6": "00110 01000 10000 11110 10001 10001 01110",
    "7": "11111 00001 00010 00100 01000 01000 01000",
    "8": "01110 10001 10001 01110 10001 10001 01110",
    "9": "01110 10001 10001 01111 00001 00010 01100",
    "A": "01110 10001 10001 11111 10001 10001 10001",
    "B": "11110 10001 10001 11110 10001 10001 11110",
    "C": "01110 10001 10000 10000 10000 10001 01110",
    "D": "11100 10010 10001 10001 10001 10010 11100",
    "E": "11111 10000 10000 11110 10000 10000 11111",
    "F": "11111 10000 10000 11110 10000 10000 10000",
    "G": "01110 10001 10000 10111 10001 10001 01111",
    "H": "10001 10001 10001 11111 10001 10001 10001",
    "I": "01110 00100 00100 00100 00100 00100 01110",
    "J": "00111 00010 00010 00010 00010 10010 01100",
    "K": "10001 10010 10100 11000 10100 10010 10001",
    "L": "10000 10000 10000 10000 10000 10000 11111",
    "M": "10001 11011 10101 10101 10001 10001 10001",
    "N": "10001 10001 11001 10101 10011 10001 10001",
    "O": "01110 10001 10001 10001 10001 10001 01110",
    "P": "11110 10001 10001 11110 10000 10000 10000",
    "Q": "01110 10001 10001 10001 10101 10010 01101",
    "R": "11110 10001 10001 11110 10100 10010 10001",
    "S": "01111 10000 10000 01110 00001 00001 11110",
    "T": "11111 00100 00100 00100 00100 00100 00100",
    "U": "10001 10001 10001 10001 10001 10001 01110",
    "V": "10001 10001 10001 10001 10001 01010 00100",
    "W": "10001 10001 10001 10101 10101 10101 01010",
    "X": "10001 10001 01010 00100 01010 10001 10001",
    "Y": "10001 10001 01010 00100 00100 00100 00100",
    "Z": "11111 00001 00010 00100 01000 10000 11111",
    "a": "00000 00000 01110 00001 01111 10001 01111",
    "b": "10000 10000 10110 11001 10001 10001 11110",
    "c": "00000 00000 01110 10000 10000 10001 01110",
    "d": "00001 00001 01101 10011 10001 10001 01111",
    "e": "00000 00000 01110 10001 11111 10000 01110",
    "f": "00110 01001 01000 11100 01000 01000 01000",
    "g": "00000 00000 01111 10001 10001 10001 01111 00001 01110",
    "h": "10000 10000 10110 11001 10001 10001 10001",
    "i": "00100 00000 01100 00100 00100 00100 01110",
    "j": "00010 00000 00110 00010 00010 00010 00010 10010 01100",
    "k": "10000 10000 10010 10100 11000 10100 10010",
    "l": "01100 00100 00100 00100 00100 00100 01110",
    "m": "00000 00000 11010 10101 10101 10101 10101",
    "n": "00000 00000 10110 11001 10001 10001 10001",
    "o": "00000 00000 01110 10001 10001 10001 01110",
    "p": "00000 00000 11110 10001 10001 10001 11110 10000 10000",
    "q": "00000 00000 01111 10001 10001 10001 01111 00001 00001",
    "r": "00000 00000 10110 11001 10000 10000 10000",
    "s": "00000 00000 01111 10000 01110 00001 11110",
    "t": "01000 01000 11100 01000 01000 01001 00110",
    "u": "00000 00000 10001 10001 10001 10011 01101",
    "v": "00000 00000 10001 10001 10001 01010 00100",
    "w": "00000 00000 10001 10001 10101 10101 01010",
    "x": "00000 00000 10001 01010 00100 01010 10001",
    "y": "00000 00000 10001 10001 10001 10001 01111 00001 01110",
    "z": "00000 00000 11111 00010 00100 01000 11111",
    "+": "00000 00100 00100 11111 00100 00100 00000",
    "-": "00000 00000 00000 01110 00000 00000 00000",
    "\u2212": "00000 00000 00000 01110 00000 00000 00000",
    "\u00d7": "00000 10001 01010 00100 01010 10001 00000",
    "\u00f7": "00000 00100 00000 11111 00000 00100 00000",
    "=": "00000 00000 11111 00000 11111 00000 00000",
    "%": "11000 11001 00010 00100 01000 10011 00011",
    "\u00b0": "01100 10010 01100 00000 00000 00000 00000",
    "/": "00000 00001 00010 00100 01000 10000 00000",
    "\\": "00000 10000 01000 00100 00010 00001 00000",
    "?": "01110 10001 00001 00010 00100 00000 00100",
    "#": "01010 01010 11111 01010 11111 01010 01010",
    "*": "00000 00100 10101 01110 10101 00100 00000",
    "&": "01100 10010 10100 01000 10101 10010 01101",
    "@": "01110 10001 00001 01101 10101 10101 01110",
    "$": "00100 01111 10100 01110 00101 11110 00100",
    "\u20ac": "00110 01001 11100 01000 11100 01001 00110",
    "\u00a3": "00110 01001 01000 11100 01000 01000 11111",
    "<": "00010 00100 01000 10000 01000 00100 00010",
    ">": "01000 00100 00010 00001 00010 00100 01000",
    "^": "00100 01010 10001 00000 00000 00000 00000",
    "~": "00000 00000 01000 10101 00010 00000 00000",
    "_": "00000 00000 00000 00000 00000 00000 11111",
    "\u221a": "00111 00100 00100 00100 10100 01100 00100",
    "\u03c0": "00000 00000 11111 01010 01010 01010 10011",
    "\u2190": "00000 00100 01000 11111 01000 00100 00000",
    "\u2192": "00000 00100 00010 11111 00010 00100 00000",
    "\u2191": "00100 01110 10101 00100 00100 00100 00100",
    "\u2193": "00100 00100 00100 00100 10101 01110 00100",
    # Narrow signs take only the columns they use
    ".": "0 0 0 0 0 0 1",
    ",": "00 00 00 00 00 01 01 10",
    ":": "0 0 1 0 0 1 0",
    ";": "00 00 01 00 00 01 01 10",
    "!": "1 1 1 1 1 0 1",
    "|": "1 1 1 1 1 1 1",
    "'": "1 1 0 0 0 0 0",
    "\u2019": "1 1 0 0 0 0 0",
    '"': "101 101 000 000 000 000 000",
    "`": "10 01 00 00 00 00 00",
    "(": "001 010 100 100 100 010 001",
    ")": "100 010 001 001 001 010 100",
    "[": "111 100 100 100 100 100 111",
    "]": "111 001 001 001 001 001 111",
    "{": "011 010 010 100 010 010 011",
    "}": "110 010 010 001 010 010 110",
    "\u00b7": "0 0 0 1 0 0 0",
    "\u2022": "00 00 11 11 00 00 00",
    "\u2026": "00000 00000 00000 00000 00000 00000 10101",
    "\u2013": "00000 00000 00000 11111 00000 00000 00000",
    "\u2014": "00000 00000 00000 11111 00000 00000 00000",
    "\u00b2": "110 001 010 111 000 000 000",
    "\u00b3": "111 011 001 111 000 000 000",
}
ACCENTS = {"\u0300": "01000 00100", "\u0301": "00010 00100", "\u0302": "00100 01010",
           "\u0303": "01001 10110", "\u0308": "00000 01010"}
ACCENTED = "àâäáãéèêëíìîïóòôöõúùûüñÀÂÄÁÉÈÊËÍÎÏÓÔÖÚÙÛÜÑ"
CEDILLA = "00100 01000"
SPACES = {" ": 4, "\u00a0": 4, "\u2009": 2, "\u202f": 2}


def dots(pattern, top=0):
    """(column, row) of every lit dot; row 0 is the top of a capital."""
    return [(x, y + top) for y, row in enumerate(pattern.split()) for x, on in enumerate(row) if on == "1"]


def shapes():
    """character -> (dots, width in columns)"""
    out = {c: (dots(p), len(p.split()[0])) for c, p in G.items()}
    for c in ACCENTED:
        base, mark = unicodedata.normalize("NFD", c)
        lit = dots(G[base])
        if base == "i":
            lit = [d for d in lit if d[1] >= 2]  # the accent replaces the point
        out[c] = (lit + dots(ACCENTS[mark], 0 if base.islower() else -2), 5)
    for c, base in (("ç", "c"), ("Ç", "C")):
        out[c] = (dots(G[base]) + dots(CEDILLA, 7), 5)
    return out


def circle(pen, cx, cy, r):
    """Eight quadratic curves, turning clockwise."""
    from math import cos, pi, sin
    at = lambda a, d: (round(cx + d * cos(a)), round(cy + d * sin(a)))
    pen.moveTo(at(0, r))
    for i in range(8):
        a = -i * pi / 4
        pen.qCurveTo(at(a - pi / 8, r / cos(pi / 8)), at(a - pi / 4, r))
    pen.closePath()


def build():
    order, cmap, glyphs, metrics = [".notdef"], {}, {".notdef": TTGlyphPen(None).glyph()}, {".notdef": (6 * PITCH, 0)}

    def add(char, lit, advance):
        name = f"u{ord(char):04X}"
        pen = TTGlyphPen(None)
        for x, y in lit:
            # One empty half step each side; narrow signs get a whole one
            circle(pen, x * PITCH + advance[1], (6 - y) * PITCH + PITCH // 2, RADIUS)
        glyph = pen.glyph()
        order.append(name)
        cmap[ord(char)] = name
        glyphs[name] = glyph
        metrics[name] = (advance[0], advance[1] - RADIUS if lit else 0)

    for char, (lit, width) in shapes().items():
        # Every digit, letter and operator has the same width, so numbers never shake
        side = 1 if width == 5 else 2
        advance = (width + side) * PITCH
        add(char, lit, (advance, side * PITCH // 2))
    for char, columns in SPACES.items():
        add(char, [], (columns * PITCH, 0))

    fb = FontBuilder(EM, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics(metrics)
    fb.setupHorizontalHeader(ascent=1330, descent=-350)
    fb.setupNameTable({"familyName": "Librairy Dot", "styleName": "Regular",
                       "copyright": "Part of the Librairy suite", "licenseDescription": "GPL-3.0-or-later, with the font exception"})
    fb.setupOS2(sTypoAscender=1330, sTypoDescender=-350, sTypoLineGap=0, usWinAscent=1330, usWinDescent=350,
                sCapHeight=7 * PITCH, sxHeight=5 * PITCH)
    fb.setupPost()
    fb.font["head"].created = fb.font["head"].modified = 0  # same file at every run
    fb.font.recalcTimestamp = False
    fb.save(OUT)
    print(f"{OUT.name}: {len(order) - 1} signs, {OUT.stat().st_size} bytes")


if __name__ == "__main__":
    build()
