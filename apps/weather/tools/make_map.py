#!/usr/bin/env python3
"""Makes the small world map drawn under the rain radar, from Natural Earth 1:10m (public domain).

The map is inside the app: no tile server to ask, and it takes the colours of the theme.

Usage: pip install pyshp ; python apps/weather/tools/make_map.py <folder with the unzipped shapefiles>
(ne_10m_admin_0_countries, ne_10m_admin_1_states_provinces_lines, ne_10m_lakes, ne_10m_populated_places_simple,
from https://www.naturalearthdata.com)

Format (files/map.bin), read by map/WorldMap.kt. Numbers are varints, signed ones in zigzag:
  6 path lists: countries, lakes, regions, each one fine then coarse
    count, then for each path: points, then x and y steps from the point before
  cities: count, then for each: rank, x, y, length of the name in bytes, name in UTF-8
Coordinates are web mercator, 0 to 2^18 on both axes, y going down.
"""
import math
import sys
from pathlib import Path

import shapefile

SIZE = 1 << 18
FINE, COARSE = 5.0, 60.0  # in units: about a pixel at zoom 7 and at zoom 3
OUT = Path(__file__).resolve().parent.parent / "src/commonMain/composeResources/files/map.bin"


def project(lon, lat):
    lat = max(-85.05, min(85.05, lat))
    x = (lon + 180) / 360
    y = (1 - math.log(math.tan(math.radians(lat)) + 1 / math.cos(math.radians(lat))) / math.pi) / 2
    return round(max(0.0, min(1.0, x)) * SIZE), round(max(0.0, min(1.0, y)) * SIZE)


def simplify(pts, tol):
    """Douglas-Peucker, without recursion."""
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    todo = [(0, len(pts) - 1)]
    while todo:
        a, b = todo.pop()
        ax, ay = pts[a]
        dx, dy = pts[b][0] - ax, pts[b][1] - ay
        n = math.hypot(dx, dy)
        best, at = tol, -1
        for i in range(a + 1, b):
            px, py = pts[i][0] - ax, pts[i][1] - ay
            d = abs(px * dy - py * dx) / n if n else math.hypot(px, py)
            if d > best:
                best, at = d, i
        if at >= 0:
            keep[at] = True
            todo += [(a, at), (at, b)]
    return [p for p, k in zip(pts, keep) if k]


def parts(shape):
    ends = list(shape.parts[1:]) + [len(shape.points)]
    for a, b in zip(shape.parts, ends):
        yield shape.points[a:b]


def varint(n):
    out = bytearray()
    while n > 127:
        out.append(n & 127 | 128)
        n >>= 7
    out.append(n)
    return bytes(out)


def signed(n):
    return varint(n * 2 if n >= 0 else -n * 2 - 1)


def paths(shapes, tol, smallest, ring):
    out, count = bytearray(), 0
    for shape in shapes:
        for raw in parts(shape):
            pts = [project(*p[:2]) for p in raw]
            w = max(p[0] for p in pts) - min(p[0] for p in pts)
            h = max(p[1] for p in pts) - min(p[1] for p in pts)
            if max(w, h) < smallest:
                continue
            if ring:  # A closed line has no direction: cut it in two halves first
                mid = len(pts) // 2
                pts = simplify(pts[:mid + 1], tol)[:-1] + simplify(pts[mid:], tol)
            else:
                pts = simplify(pts, tol)
            if len(pts) < (4 if ring else 2):
                continue
            count += 1
            out += varint(len(pts))
            x = y = 0
            for px, py in pts:
                out += signed(px - x) + signed(py - y)
                x, y = px, py
    return varint(count) + bytes(out)


def main():
    folder = Path(sys.argv[1])
    read = lambda name: shapefile.Reader(str(folder / name), encoding="utf-8")
    countries = [s for s in read("ne_10m_admin_0_countries").shapes()]
    lakes = [r.shape for r in read("ne_10m_lakes").shapeRecords() if r.record["scalerank"] <= 4]
    regions = [r.shape for r in read("ne_10m_admin_1_states_provinces_lines").shapeRecords() if len(r.shape.points) > 1]
    data = bytearray()
    for shapes, ring in ((countries, True), (lakes, True), (regions, False)):
        for tol, smallest in ((FINE, 12), (COARSE, 160)):
            block = paths(shapes, tol, smallest, ring)
            print(len(block))
            data += block
    cities = [r for r in read("ne_10m_populated_places_simple").records() if r["scalerank"] <= 7]
    cities.sort(key=lambda r: (r["scalerank"], -r["pop_max"]))
    data += varint(len(cities))
    for r in cities:
        x, y = project(r["longitude"], r["latitude"])
        name = r["name"].encode()
        data += varint(r["scalerank"]) + varint(x) + varint(y) + varint(len(name)) + name
    OUT.write_bytes(data)
    print(f"{OUT}: {len(data) // 1024} KB, {len(cities)} cities")


main()
