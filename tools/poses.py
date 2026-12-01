"""
Funny cat silhouettes for locked GattoDex slots.

Each pose is drawn in a 100x100 box from simple shapes (ellipses, polygons, round-capped
strokes) that merge into one black silhouette. Hats are placed using each pose's head anchor.

  python3 tools/poses.py           -> writes app/.../ui/Poses.kt and tools/poses_preview.png
"""
import math
import os

OUT_KT = os.path.join(os.path.dirname(__file__), "..", "app/src/main/java/com/gattodex/app/ui/Poses.kt")
OUT_PNG = os.path.join(os.path.dirname(__file__), "poses_preview.png")


# ------------------------------------------------------------------ primitives
def f(d):
    return ("f", d, 0)


def s(d, w):
    return ("s", d, w)


def ell(cx, cy, rx, ry, rot=0):
    t = math.radians(rot)
    x1, y1 = cx - rx * math.cos(t), cy - rx * math.sin(t)
    x2, y2 = cx + rx * math.cos(t), cy + rx * math.sin(t)
    return f(f"M{x1:.2f},{y1:.2f} A{rx},{ry} {rot} 0,1 {x2:.2f},{y2:.2f} A{rx},{ry} {rot} 0,1 {x1:.2f},{y1:.2f} Z")


def circ(cx, cy, r):
    return ell(cx, cy, r, r)


def poly(*pts):
    return f("M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z")


def line(x1, y1, x2, y2, w):
    return s(f"M{x1},{y1} L{x2},{y2}", w)


def rot(px, py, cx, cy, deg):
    t = math.radians(deg)
    dx, dy = px - cx, py - cy
    return cx + dx * math.cos(t) - dy * math.sin(t), cy + dx * math.sin(t) + dy * math.cos(t)


def head(cx, cy, r, tilt=0, ear=1.0):
    """Round head with two pointy ears. tilt in degrees (clockwise). Returns (parts, anchor)."""
    def pt(a, d):
        x, y = cx + d * math.sin(math.radians(a)), cy - d * math.cos(math.radians(a))
        return rot(x, y, cx, cy, tilt)
    parts = [circ(cx, cy, r)]
    for side in (-1, 1):
        parts.append(poly(pt(side * 12, r * 0.9), pt(side * 66, r * 0.9), pt(side * 36, r * (1.0 + 0.62 * ear))))
    return parts, (cx, cy, r, tilt)


# ------------------------------------------------------------------ poses
POSES = []  # (name, parts, anchor)


def pose(name):
    def deco(fn):
        parts, anchor = fn()
        POSES.append((name, parts, anchor))
        return fn
    return deco


@pose("Loaf")
def _():
    h, a = head(30, 62, 12)
    return [ell(54, 74, 30, 15)] + h + [s("M82,78 Q88,90 70,89", 5)], a


@pose("Sploot")
def _():
    h, a = head(24, 66, 12)
    return [ell(48, 75, 25, 9)] + h + [
        line(68, 78, 93, 81, 6), line(66, 80, 91, 88, 6), line(30, 80, 12, 85, 5),
        s("M72,72 Q88,62 95,68", 5)], a


@pose("Belly up")
def _():
    h, a = head(22, 75, 12, tilt=-75)
    return [ell(52, 73, 26, 13)] + h + [
        s("M40,63 Q35,52 42,47", 6), s("M50,61 Q49,50 56,47", 6), s("M64,62 Q61,51 68,48", 6), s("M73,66 Q75,55 82,54", 6),
        s("M78,78 Q92,86 95,74", 5)], a


@pose("If I fits I sits")
def _():
    h, a = head(50, 45, 15)
    return h + [
        poly((16, 58), (84, 58), (82, 91), (18, 91)),
        poly((16, 58), (3, 47), (8, 43), (24, 58)), poly((84, 58), (97, 47), (92, 43), (76, 58)),
        ell(39, 58, 6, 4), ell(61, 58, 6, 4)], a


@pose("Big stretch")
def _():
    h, a = head(23, 74, 11)
    return [ell(54, 67, 26, 10, rot=-24)] + h + [
        line(32, 80, 10, 88, 5), line(36, 81, 17, 89, 5), line(72, 60, 79, 89, 6), line(65, 63, 69, 89, 6),
        s("M77,55 Q90,36 82,22", 5)], a


@pose("Meerkat")
def _():
    h, a = head(50, 29, 13)
    return [ell(50, 60, 13, 22)] + h + [
        line(42, 45, 36, 53, 5), line(58, 45, 64, 53, 5), ell(42, 84, 8, 4), ell(58, 84, 8, 4),
        s("M60,81 Q80,90 85,79", 5)], a


@pose("Spooked")
def _():
    h, a = head(17, 57, 11, tilt=-10)
    return [s("M24,64 Q50,20 77,64", 17)] + h + [
        line(26, 64, 26, 89, 6), line(34, 66, 34, 89, 6), line(67, 66, 67, 89, 6), line(76, 64, 76, 89, 6),
        s("M79,56 Q93,40 87,17", 10)], a


@pose("Yoga groom")
def _():
    h, a = head(39, 50, 11, tilt=22)
    return [ell(50, 70, 18, 17)] + h + [
        line(58, 66, 72, 29, 8), ell(73, 27, 5, 4, rot=-20), line(60, 83, 80, 89, 7),
        s("M36,84 Q20,91 15,80", 5)], a


@pose("Couch potato")
def _():
    h, a = head(43, 38, 13, tilt=-12)
    return [ell(51, 65, 16, 21, rot=-14)] + h + [
        line(55, 82, 79, 85, 8), line(50, 85, 74, 91, 8), line(39, 58, 33, 72, 6), line(62, 56, 68, 68, 6),
        s("M62,86 Q82,94 92,86", 5)], a


@pose("Pounce")
def _():
    h, a = head(78, 39, 11, tilt=10)
    return [ell(50, 48, 26, 10, rot=-10)] + h + [
        line(68, 52, 92, 56, 5), line(66, 55, 89, 63, 5), line(32, 52, 11, 60, 6), line(34, 55, 15, 67, 6),
        s("M26,46 Q12,35 5,41", 5), ell(50, 92, 18, 2.5)], a


@pose("Donut nap")
def _():
    h, a = head(31, 70, 12, tilt=-62)
    return [ell(52, 72, 28, 16)] + h + [s("M79,73 Q80,90 52,90 Q32,90 26,82", 6)], a


@pose("Peekaboo")
def _():
    h, a = head(50, 57, 17)
    return h + [poly((0, 70), (100, 70), (100, 100), (0, 100)), ell(35, 70, 7, 4.5), ell(65, 70, 7, 4.5)], a


@pose("Hang in there")
def _():
    h, a = head(50, 36, 12)
    return [line(8, 14, 92, 14, 4), ell(50, 58, 12, 20)] + h + [
        line(42, 33, 39, 14, 6), line(58, 33, 61, 14, 6), line(44, 74, 42, 88, 6), line(56, 74, 58, 88, 6),
        s("M53,77 Q62,95 73,89", 5)], a


@pose("Cup knocker")
def _():
    h, a = head(29, 25, 11, tilt=14)
    return [poly((0, 59), (66, 59), (66, 67), (0, 67)), line(8, 67, 8, 98, 5),
            ell(29, 46, 12, 14)] + h + [
        line(37, 44, 60, 47, 5), s("M19,58 Q12,74 19,84", 5),
        poly((73, 66), (85, 62), (89, 76), (79, 80)), s("M86,64 Q94,66 92,72", 3)], a


@pose("Tail chaser")
def _():
    h, a = head(30, 61, 11, tilt=-35)
    return [ell(52, 70, 22, 13)] + h + [
        line(38, 78, 34, 89, 5), line(46, 80, 46, 89, 5), line(62, 80, 64, 89, 5), line(68, 78, 72, 89, 5),
        s("M73,66 Q92,48 70,44 Q54,42 43,52", 5), s("M82,28 Q92,36 90,48", 2), s("M74,24 Q82,26 84,32", 2)], a


@pose("Yarn wrestler")
def _():
    h, a = head(31, 69, 12, tilt=-20)
    return [ell(55, 74, 24, 12)] + h + [
        circ(16, 81, 9), s("M16,81 Q8,93 1,89", 2), line(26, 78, 18, 74, 5),
        line(72, 80, 87, 89, 6), s("M78,70 Q95,60 92,74", 5)], a


@pose("Butt wiggle")
def _():
    h, a = head(25, 76, 11)
    return [ell(52, 73, 24, 10, rot=-12)] + h + [
        line(71, 72, 75, 89, 6), line(64, 76, 66, 89, 6), line(34, 82, 30, 89, 5),
        s("M76,66 Q84,50 75,40 Q68,30 76,21", 5), s("M86,58 Q90,62 88,68", 2), s("M66,52 Q62,56 64,62", 2)], a


@pose("Pharaoh")
def _():
    h, a = head(50, 38, 13)
    return [ell(50, 68, 16, 21)] + h + [
        line(44, 62, 44, 89, 6), line(55, 62, 55, 89, 6), s("M62,86 Q80,92 75,74", 5)], a


@pose("Bag ninja")
def _():
    return [poly((30, 58), (90, 52), (93, 91), (27, 91)), poly((30, 58), (24, 52), (32, 50)),
            ell(29, 76, 10, 13), s("M21,71 Q5,60 12,46", 5), line(25, 86, 17, 91, 5)], (0, 0, 0, 999)


@pose("Keyboard warmer")
def _():
    h, a = head(71, 55, 12, tilt=8)
    return [poly((14, 83), (84, 83), (89, 90), (10, 90)), poly((17, 83), (24, 46), (29, 46), (23, 83)),
            ell(52, 72, 20, 12)] + h + [s("M34,74 Q22,66 30,58", 5)], a


@pose("Strut")
def _():
    h, a = head(76, 46, 11, tilt=8)
    return [ell(48, 58, 24, 11)] + h + [
        line(32, 62, 27, 89, 6), line(40, 64, 45, 89, 6), line(60, 64, 55, 89, 6), line(67, 62, 74, 89, 6),
        s("M26,54 Q15,30 26,17 Q31,12 35,17", 5)], a


@pose("Couch flop")
def _():
    h, a = head(71, 54, 11, tilt=180)
    return [poly((0, 32), (63, 32), (63, 46), (0, 46)), line(6, 46, 6, 60, 4),
            ell(36, 25, 23, 9)] + h + [line(60, 28, 64, 58, 5), line(56, 30, 54, 50, 5), s("M14,22 Q3,14 8,5", 5)], a


@pose("Fish thief")
def _():
    h, a = head(69, 50, 11, tilt=6)
    return [ell(43, 59, 22, 11)] + h + [
        ell(84, 57, 10, 4, rot=12), poly((93, 58), (99, 52), (99, 64)),
        line(28, 63, 24, 89, 6), line(36, 65, 40, 89, 6), line(53, 65, 50, 89, 6), line(60, 62, 66, 89, 6),
        s("M22,57 Q10,64 8,77", 5)], a


@pose("Liquid cat")
def _():
    h, a = head(29, 53, 11, tilt=-18)
    return [poly((16, 70), (84, 70), (75, 91), (25, 91)), ell(50, 66, 31, 11)] + h + [
        s("M78,64 Q94,70 91,88", 5)], a


# ------------------------------------------------------------------ hats / decorations
def hat_parts(kind, anchor):
    cx, cy, r, tilt = anchor
    if tilt == 999 or abs(tilt) > 50:
        return deco_parts(kind)
    top = (cx, cy - r * 1.05)

    def R(pts):
        return [rot(x, y, cx, cy, tilt) for x, y in pts]
    tx, ty = top
    if kind == "party":
        pts = R([(tx - r * 0.42, ty + r * 0.15), (tx + r * 0.42, ty + r * 0.15), (tx, ty - r * 1.35)])
        pom = rot(tx, ty - r * 1.4, cx, cy, tilt)
        return [poly(*pts), circ(pom[0], pom[1], r * 0.2)]
    if kind == "crown":
        w = r * 0.62
        pts = R([(tx - w, ty + r * 0.15), (tx + w, ty + r * 0.15), (tx + w, ty - r * 0.55), (tx + w * 0.5, ty - r * 0.2),
                 (tx, ty - r * 0.7), (tx - w * 0.5, ty - r * 0.2), (tx - w, ty - r * 0.55)])
        return [poly(*pts)]
    if kind == "tophat":
        brim = R([(tx - r * 0.75, ty + r * 0.1), (tx + r * 0.75, ty + r * 0.1), (tx + r * 0.75, ty - r * 0.08), (tx - r * 0.75, ty - r * 0.08)])
        tube = R([(tx - r * 0.45, ty), (tx + r * 0.45, ty), (tx + r * 0.45, ty - r * 0.95), (tx - r * 0.45, ty - r * 0.95)])
        return [poly(*brim), poly(*tube)]
    if kind == "halo":
        hx, hy = rot(tx, ty - r * 0.75, cx, cy, tilt)
        rx, ry = r * 0.75, r * 0.22
        t = tilt
        x1, y1 = hx - rx * math.cos(math.radians(t)), hy - rx * math.sin(math.radians(t))
        x2, y2 = hx + rx * math.cos(math.radians(t)), hy + rx * math.sin(math.radians(t))
        return [s(f"M{x1:.2f},{y1:.2f} A{rx:.2f},{ry:.2f} {t} 0,1 {x2:.2f},{y2:.2f} A{rx:.2f},{ry:.2f} {t} 0,1 {x1:.2f},{y1:.2f}", 2.6)]
    return []


def deco_parts(kind):
    """Floating extras for poses where a hat can't sit on the head."""
    if kind == "party":  # Zzz
        return [s("M62,10 L72,10 L62,20 L72,20", 2.4), s("M77,4 L84,4 L77,11 L84,11", 2)]
    if kind == "crown":  # heart
        return [f("M80,22 C72,15 70,7 75,5 C78,4 80,6 80,8 C80,6 82,4 85,5 C90,7 88,15 80,22 Z")]
    if kind == "tophat":  # music note
        return [ell(74, 20, 4, 3, rot=-20), line(77.5, 19, 77.5, 4, 2), s("M77.5,4 Q84,6 85,12", 2)]
    if kind == "halo":  # sparkle
        return [f("M80,2 L82.5,10 L90,12 L82.5,14 L80,22 L77.5,14 L70,12 L77.5,10 Z")]
    return []


HATS = ["none", "party", "crown", "tophat", "halo"]


# ------------------------------------------------------------------ output
def to_svg(parts, color="#000"):
    out = []
    for kind, d, w in parts:
        if kind == "f":
            out.append(f'<path d="{d}" fill="{color}"/>')
        else:
            out.append(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>')
    return "".join(out)


def preview():
    import cairosvg
    cols = 6
    cell = 120
    rows = math.ceil(len(POSES) / cols) + 1
    tiles = []
    for i, (name, parts, anchor) in enumerate(POSES):
        x, y = (i % cols) * cell, (i // cols) * cell
        tiles.append(tile(x, y, cell, name, parts, "#B57B3A"))
    # hat showcase on the "Pharaoh" and a no-hat pose
    ph = next(p for p in POSES if p[0] == "Pharaoh")
    bag = next(p for p in POSES if p[0] == "Couch flop")
    y = (rows - 1) * cell
    for j, k in enumerate(HATS[1:]):
        tiles.append(tile(j * cell, y, cell, k, ph[1] + hat_parts(k, ph[2]), "#6FE0B4"))
    tiles.append(tile(4 * cell, y, cell, "deco: Zzz", bag[1] + hat_parts("party", bag[2]), "#6FE0B4"))
    tiles.append(tile(5 * cell, y, cell, "deco: heart", bag[1] + hat_parts("crown", bag[2]), "#6FE0B4"))
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{cols * cell * 2}" height="{rows * cell * 2}" '
           f'viewBox="0 0 {cols * cell} {rows * cell}"><rect width="100%" height="100%" fill="#0A0A0C"/>{"".join(tiles)}</svg>')
    cairosvg.svg2png(bytestring=svg.encode(), write_to=OUT_PNG)


def tile(x, y, cell, name, parts, tint):
    glow = "".join(
        (f'<path d="{d}" fill="{tint}" stroke="{tint}" stroke-width="3" stroke-linejoin="round"/>' if k == "f" else
         f'<path d="{d}" fill="none" stroke="{tint}" stroke-width="{w + 3}" stroke-linecap="round" stroke-linejoin="round"/>')
        for k, d, w in parts)
    return (f'<g transform="translate({x + 6},{y + 4})"><rect width="{cell - 12}" height="{cell - 12}" rx="12" fill="{tint}" fill-opacity="0.12"/>'
            f'<g transform="translate(4,4) scale({(cell - 20) / 100})"><g opacity="0.35">{glow}</g>{to_svg(parts, "#050506")}</g>'
            f'<text x="{(cell - 12) / 2}" y="{cell - 4}" font-size="9" fill="#8E8A84" text-anchor="middle" font-family="sans-serif">{name}</text></g>')


def kotlin():
    def parts_kt(parts):
        return "listOf(" + ", ".join(f'P("{d}", {w}f)' for _, d, w in parts) + ")"
    poses = ",\n".join(f"        // {name}\n        {parts_kt(parts)}" for name, parts, _ in POSES)
    hats = ",\n".join(
        "        listOf(" + ", ".join(parts_kt(hat_parts(k, anchor)) for k in HATS) + ")"
        for _, _, anchor in POSES)
    src = f'''// GENERATED by tools/poses.py — do not edit by hand.
package com.gattodex.app.ui

/** One silhouette piece: SVG path data; [stroke] > 0 means a round-capped stroke of that width. */
class P(val d: String, val stroke: Float)

object Poses {{
    const val COUNT = {len(POSES)}
    const val HAT_VARIANTS = {len(HATS)}

    val names = listOf({", ".join(f'"{n}"' for n, _, _ in POSES)})

    /** Body silhouettes in a 100x100 box. */
    val bodies: List<List<P>> = listOf(
{poses}
    )

    /** hats[pose][variant]: extra pieces for each hat variant (0 = none). */
    val hats: List<List<List<P>>> = listOf(
{hats}
    )
}}
'''
    with open(OUT_KT, "w") as fh:
        fh.write(src)


if __name__ == "__main__":
    preview()
    kotlin()
    print(f"{len(POSES)} poses x {len(HATS)} hat variants -> {len(POSES) * len(HATS)} unique silhouettes")
