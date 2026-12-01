"""
Funny cat silhouettes for locked GattoDex slots.

Each pose is drawn in a 100x100 box from simple shapes (ellipses, polygons, round-capped
strokes) that merge into one black silhouette. Hats are placed using each pose's head anchor.

  python3 tools/poses.py           -> writes app/.../ui/Poses.kt and tools/poses_preview.png
"""
import math
import os

OUT_KT = os.path.join(os.path.dirname(__file__), "..", "app/src/main/java/com/gattodex/app/ui/Silhouettes.kt")
OUT_PNG = os.path.join(os.path.dirname(__file__), "poses_preview.png")


# ------------------------------------------------------------------ primitives
# A part is (kind, svg_path, stroke_width, bbox). kind "f" = filled, "s" = round-capped stroke.
import re as _re

T = {}  # traits of the entry currently being drawn (ears, tail, mane, legs)


def _bbox_pts(pts, pad=0.0):
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    return (min(xs) - pad, min(ys) - pad, max(xs) + pad, max(ys) + pad)


def _nums(d):
    v = [float(x) for x in _re.findall(r"-?\d+(?:\.\d+)?", d)]
    return list(zip(v[0::2], v[1::2]))


def f(d, bbox=None):
    return ("f", d, 0, bbox or _bbox_pts(_nums(d)))


def s(d, w, bbox=None):
    return ("s", d, w, bbox or _bbox_pts(_nums(d), w / 2))


def ell(cx, cy, rx, ry, rot=0):
    t = math.radians(rot)
    x1, y1 = cx - rx * math.cos(t), cy - rx * math.sin(t)
    x2, y2 = cx + rx * math.cos(t), cy + rx * math.sin(t)
    hw = math.sqrt((rx * math.cos(t)) ** 2 + (ry * math.sin(t)) ** 2)
    hh = math.sqrt((rx * math.sin(t)) ** 2 + (ry * math.cos(t)) ** 2)
    d = f"M{x1:.2f},{y1:.2f} A{rx:.2f},{ry:.2f} {rot} 0,1 {x2:.2f},{y2:.2f} A{rx:.2f},{ry:.2f} {rot} 0,1 {x1:.2f},{y1:.2f} Z"
    return f(d, (cx - hw, cy - hh, cx + hw, cy + hh))


def circ(cx, cy, r):
    return ell(cx, cy, r, r)


def poly(*pts):
    return f("M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z", _bbox_pts(pts))


def line(x1, y1, x2, y2, w):
    return s(f"M{x1:.2f},{y1:.2f} L{x2:.2f},{y2:.2f}", w)


def leg(x1, y1, x2, y2, w):
    """A leg. Munchkins get half-length, chunkier legs."""
    if T.get("legs") == "short":
        x2, y2 = x1 + (x2 - x1) * 0.5, y1 + (y2 - y1) * 0.5
        w *= 1.2
    return line(x1, y1, x2, y2, w)


def tail(d, w):
    """A tail, adjusted for the breed: none / stub (+pom) / fluffy."""
    kind = T.get("tail")
    if kind == "none":
        return []
    if kind in ("stub", "pom"):
        (x0, y0), (cx, cy) = _nums(d)[0], _nums(d)[1]
        ex, ey = x0 + (cx - x0) * 0.3, y0 + (cy - y0) * 0.3
        out = [line(x0, y0, ex, ey, w * 1.5)]
        if kind == "pom":
            out.append(circ(ex, ey, w * 1.05))
        return out
    if kind == "fluffy":
        return [s(d, w * 1.9)]
    return [s(d, w)]


def prop(*parts):
    """Scenery (boxes, tables, toys...): drawn black but never gets coat markings."""
    out = []
    for x in parts:
        for q in (x if isinstance(x, list) else [x]):
            out.append(("p" + q[0], q[1], q[2], q[3]))
    return out


def rot(px, py, cx, cy, deg):
    t = math.radians(deg)
    dx, dy = px - cx, py - cy
    return cx + dx * math.cos(t) - dy * math.sin(t), cy + dx * math.sin(t) + dy * math.cos(t)


def head(cx, cy, r, tilt=0, ear=1.0):
    """Round head with breed-specific ears. tilt in degrees (clockwise). Returns (parts, anchor)."""
    def pt(a, dist):
        x, y = cx + dist * math.sin(math.radians(a)), cy - dist * math.cos(math.radians(a))
        return rot(x, y, cx, cy, tilt)

    style = T.get("ears", "normal")
    parts = []
    if T.get("mane"):
        parts.append(circ(cx, cy + r * 0.1, r * 1.62))
    parts.append(circ(cx, cy, r))
    for side in (-1, 1):
        if style == "round":
            ex, ey = pt(side * 42, r * 0.98)
            parts.append(circ(ex, ey, r * 0.34))
        elif style == "small":
            parts.append(poly(pt(side * 20, r * 0.9), pt(side * 58, r * 0.9), pt(side * 40, r * 1.32)))
        elif style == "big":
            parts.append(poly(pt(side * 6, r * 0.9), pt(side * 74, r * 0.9), pt(side * 40, r * 2.0)))
        elif style == "fold":
            parts.append(poly(pt(side * 18, r * 0.92), pt(side * 56, r * 0.92), pt(side * 50, r * 1.2), pt(side * 30, r * 1.22)))
        else:  # normal / tuft / curl
            tip = pt(side * 36, r * (1.0 + 0.62 * ear))
            parts.append(poly(pt(side * 12, r * 0.9), pt(side * 66, r * 0.9), tip))
            if style == "tuft":
                t2 = pt(side * 34, r * (1.0 + 0.62 * ear) + r * 0.55)
                parts.append(line(tip[0], tip[1], t2[0], t2[1], max(1.4, r * 0.14)))
            elif style == "curl":
                back = pt(side * 58, r * 1.62)
                parts.append(s(f"M{tip[0]:.2f},{tip[1]:.2f} Q{back[0]:.2f},{back[1]:.2f} {pt(side * 62, r * 1.2)[0]:.2f},{pt(side * 62, r * 1.2)[1]:.2f}",
                               max(1.8, r * 0.2)))
    return parts, (cx, cy, r, tilt)


# ------------------------------------------------------------------ poses
POSES = []  # (name, parts, anchor)


def pose(name):
    def deco(fn):
        POSES.append((name, fn))
        return fn
    return deco


@pose("Loaf")
def _():
    h, a = head(30, 62, 12)
    return [ell(54, 74, 30, 15)] + h + [tail("M82,78 Q88,90 70,89", 5)], a


@pose("Sploot")
def _():
    h, a = head(24, 66, 12)
    return [ell(48, 75, 25, 9)] + h + [
        leg(68, 78, 93, 81, 6), leg(66, 80, 91, 88, 6), leg(30, 80, 12, 85, 5),
        tail("M72,72 Q88,62 95,68", 5)], a


@pose("Belly up")
def _():
    h, a = head(22, 75, 12, tilt=-75)
    return [ell(52, 73, 26, 13)] + h + [
        s("M40,63 Q35,52 42,47", 6), s("M50,61 Q49,50 56,47", 6), s("M64,62 Q61,51 68,48", 6), s("M73,66 Q75,55 82,54", 6),
        tail("M78,78 Q92,86 95,74", 5)], a


@pose("If I fits I sits")
def _():
    h, a = head(50, 45, 15)
    return h + [
        prop(poly((16, 58), (84, 58), (82, 91), (18, 91)),
             poly((16, 58), (3, 47), (8, 43), (24, 58)), poly((84, 58), (97, 47), (92, 43), (76, 58))),
        ell(39, 58, 6, 4), ell(61, 58, 6, 4)], a


@pose("Big stretch")
def _():
    h, a = head(23, 74, 11)
    return [ell(54, 67, 26, 10, rot=-24)] + h + [
        leg(32, 80, 10, 88, 5), leg(36, 81, 17, 89, 5), leg(72, 60, 79, 89, 6), leg(65, 63, 69, 89, 6),
        tail("M77,55 Q90,36 82,22", 5)], a


@pose("Meerkat")
def _():
    h, a = head(50, 29, 13)
    return [ell(50, 60, 13, 22)] + h + [
        leg(42, 45, 36, 53, 5), leg(58, 45, 64, 53, 5), ell(42, 84, 8, 4), ell(58, 84, 8, 4),
        tail("M60,81 Q80,90 85,79", 5)], a


@pose("Spooked")
def _():
    h, a = head(17, 57, 11, tilt=-10)
    return [s("M24,64 Q50,20 77,64", 17)] + h + [
        leg(26, 64, 26, 89, 6), leg(34, 66, 34, 89, 6), leg(67, 66, 67, 89, 6), leg(76, 64, 76, 89, 6),
        tail("M79,56 Q93,40 87,17", 10)], a


@pose("Yoga groom")
def _():
    h, a = head(39, 50, 11, tilt=22)
    return [ell(50, 70, 18, 17)] + h + [
        leg(58, 66, 72, 29, 8), ell(73, 27, 5, 4, rot=-20), leg(60, 83, 80, 89, 7),
        tail("M36,84 Q20,91 15,80", 5)], a


@pose("Couch potato")
def _():
    h, a = head(43, 38, 13, tilt=-12)
    return [ell(51, 65, 16, 21, rot=-14)] + h + [
        leg(55, 82, 79, 85, 8), leg(50, 85, 74, 91, 8), leg(39, 58, 33, 72, 6), leg(62, 56, 68, 68, 6),
        tail("M62,86 Q82,94 92,86", 5)], a


@pose("Pounce")
def _():
    h, a = head(78, 39, 11, tilt=10)
    return [ell(50, 48, 26, 10, rot=-10)] + h + [
        leg(68, 52, 92, 56, 5), leg(66, 55, 89, 63, 5), leg(32, 52, 11, 60, 6), leg(34, 55, 15, 67, 6),
        tail("M26,46 Q12,35 5,41", 5), prop(ell(50, 92, 18, 2.5))], a


@pose("Donut nap")
def _():
    h, a = head(31, 70, 12, tilt=-62)
    return [ell(52, 72, 28, 16)] + h + [tail("M79,73 Q80,90 52,90 Q32,90 26,82", 6)], a


@pose("Peekaboo")
def _():
    h, a = head(50, 57, 17)
    return h + [prop(poly((0, 70), (100, 70), (100, 100), (0, 100))), ell(35, 70, 7, 4.5), ell(65, 70, 7, 4.5)], a


@pose("Hang in there")
def _():
    h, a = head(50, 36, 12)
    return [prop(line(8, 14, 92, 14, 4)), ell(50, 58, 12, 20)] + h + [
        line(42, 33, 39, 14, 6), line(58, 33, 61, 14, 6), leg(44, 74, 42, 88, 6), leg(56, 74, 58, 88, 6),
        tail("M53,77 Q62,95 73,89", 5)], a


@pose("Cup knocker")
def _():
    h, a = head(29, 25, 11, tilt=14)
    return [prop(poly((0, 59), (66, 59), (66, 67), (0, 67)), line(8, 67, 8, 98, 5)),
            ell(29, 46, 12, 14)] + h + [
        leg(37, 44, 60, 47, 5), tail("M19,58 Q12,74 19,84", 5),
        prop(poly((73, 66), (85, 62), (89, 76), (79, 80)), s("M86,64 Q94,66 92,72", 3))], a


@pose("Tail chaser")
def _():
    h, a = head(30, 61, 11, tilt=-35)
    return [ell(52, 70, 22, 13)] + h + [
        leg(38, 78, 34, 89, 5), leg(46, 80, 46, 89, 5), leg(62, 80, 64, 89, 5), leg(68, 78, 72, 89, 5),
        tail("M73,66 Q92,48 70,44 Q54,42 43,52", 5), prop(s("M82,28 Q92,36 90,48", 2), s("M74,24 Q82,26 84,32", 2))], a


@pose("Yarn wrestler")
def _():
    h, a = head(31, 69, 12, tilt=-20)
    return [ell(55, 74, 24, 12)] + h + [
        prop(circ(16, 81, 9), s("M16,81 Q8,93 1,89", 2)), leg(26, 78, 18, 74, 5),
        leg(72, 80, 87, 89, 6), tail("M78,70 Q95,60 92,74", 5)], a


@pose("Butt wiggle")
def _():
    h, a = head(25, 76, 11)
    return [ell(52, 73, 24, 10, rot=-12)] + h + [
        leg(71, 72, 75, 89, 6), leg(64, 76, 66, 89, 6), leg(34, 82, 30, 89, 5),
        tail("M76,66 Q84,50 75,40 Q68,30 76,21", 5), prop(s("M86,58 Q90,62 88,68", 2), s("M66,52 Q62,56 64,62", 2))], a


@pose("Pharaoh")
def _():
    h, a = head(50, 38, 13)
    return [ell(50, 68, 16, 21)] + h + [
        leg(44, 62, 44, 89, 6), leg(55, 62, 55, 89, 6), tail("M62,86 Q80,92 75,74", 5)], a


@pose("Bag ninja")
def _():
    return [prop(poly((30, 58), (90, 52), (93, 91), (27, 91)), poly((30, 58), (24, 52), (32, 50))),
            ell(29, 76, 10, 13), tail("M21,71 Q5,60 12,46", 5), leg(25, 86, 17, 91, 5)], (0, 0, 0, 999)


@pose("Keyboard warmer")
def _():
    h, a = head(71, 55, 12, tilt=8)
    return [prop(poly((14, 83), (84, 83), (89, 90), (10, 90)), poly((17, 83), (24, 46), (29, 46), (23, 83))),
            ell(52, 72, 20, 12)] + h + [tail("M34,74 Q22,66 30,58", 5)], a


@pose("Strut")
def _():
    h, a = head(76, 46, 11, tilt=8)
    return [ell(48, 58, 24, 11)] + h + [
        leg(32, 62, 27, 89, 6), leg(40, 64, 45, 89, 6), leg(60, 64, 55, 89, 6), leg(67, 62, 74, 89, 6),
        tail("M26,54 Q15,30 26,17 Q31,12 35,17", 5)], a


@pose("Couch flop")
def _():
    h, a = head(71, 54, 11, tilt=180)
    return [prop(poly((0, 32), (63, 32), (63, 46), (0, 46)), line(6, 46, 6, 60, 4)),
            ell(36, 25, 23, 9)] + h + [leg(60, 28, 64, 58, 5), leg(56, 30, 54, 50, 5), tail("M14,22 Q3,14 8,5", 5)], a


@pose("Fish thief")
def _():
    h, a = head(69, 50, 11, tilt=6)
    return [ell(43, 59, 22, 11)] + h + [
        prop(ell(84, 57, 10, 4, rot=12), poly((93, 58), (99, 52), (99, 64))),
        leg(28, 63, 24, 89, 6), leg(36, 65, 40, 89, 6), leg(53, 65, 50, 89, 6), leg(60, 62, 66, 89, 6),
        tail("M22,57 Q10,64 8,77", 5)], a


@pose("Liquid cat")
def _():
    h, a = head(29, 53, 11, tilt=-18)
    return [prop(poly((16, 70), (84, 70), (75, 91), (25, 91))), ell(50, 66, 31, 11)] + h + [
        tail("M78,64 Q94,70 91,88", 5)], a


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
        return [s(f"M{x1:.2f},{y1:.2f} A{rx:.2f},{ry:.2f} {t} 0,1 {x2:.2f},{y2:.2f} A{rx:.2f},{ry:.2f} {t} 0,1 {x1:.2f},{y1:.2f}", 2.6,
                  (hx - rx - 2, hy - rx * 0.6 - 2, hx + rx + 2, hy + rx * 0.6 + 2))]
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


# ------------------------------------------------------------------ breed traits
import sys as _sys
_sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "ml"))
from catalog import DOMESTIC, WILD  # noqa: E402

def _ids(txt):
    return set(txt.split())

EARS = {
    "fold": _ids("scottish_fold"),
    "curl": _ids("american_curl"),
    "tuft": _ids("lynx canada_lynx iberian_lynx caracal bobcat maine_coon norwegian_forest pixiebob chausie jungle_cat siberian"),
    "big": _ids("sphynx devon_rex cornish_rex oriental_shorthair oriental_longhair peterbald donskoy serval savannah "
                "abyssinian somali singapura sand_cat"),
    "round": _ids("lion tiger leopard jaguar snow_leopard clouded_leopard sunda_clouded_leopard cheetah cougar pallas_cat "
                  "jaguarundi fishing_cat flat_headed_cat bay_cat asian_golden_cat african_golden_cat marbled_cat"),
    "small": _ids("persian himalayan exotic_shorthair british_shorthair british_longhair selkirk_rex"),
}
TAILS = {
    "none": _ids("manx cymric"),
    "pom": _ids("japanese_bobtail kurilian_bobtail american_bobtail"),
    "stub": _ids("pixiebob bobcat lynx canada_lynx iberian_lynx"),
    "fluffy": _ids("maine_coon norwegian_forest siberian persian himalayan ragdoll ragamuffin turkish_angora somali balinese "
                   "birman nebelung snow_leopard pallas_cat marbled_cat domestic_longhair british_longhair oriental_longhair "
                   "wildcat turkish_van"),
}
PATTERNS = {
    "spots": _ids("bengal egyptian_mau ocicat savannah serval cheetah leopard_cat sunda_leopard_cat fishing_cat geoffroys_cat "
                  "kodkod oncilla southern_tiger_cat margay pixiebob bobcat iberian_lynx rusty_spotted_cat black_footed_cat "
                  "ocelot pampas_cat"),
    "rosettes": _ids("leopard jaguar snow_leopard clouded_leopard sunda_clouded_leopard marbled_cat"),
    "stripes": _ids("tiger toyger mackerel tabby american_shorthair orange wildcat african_wildcat"),
    "patches": _ids("calico tortie bicolor tuxedo turkish_van japanese_bobtail"),
}


def traits_for(eid):
    t = {}
    for k, v in EARS.items():
        if eid in v:
            t["ears"] = k
    for k, v in TAILS.items():
        if eid in v:
            t["tail"] = k
    if eid == "lion":
        t["mane"] = True
    if eid == "munchkin":
        t["legs"] = "short"
    for k, v in PATTERNS.items():
        if eid in v:
            t["pattern"] = k
    return t


ENTRIES = [(e[0], e[1]) for e in DOMESTIC + WILD] + [("mystery", "Mystery Cat")]


def build(index, eid):
    """Silhouette parts for dex entry number index+1."""
    global T
    T = traits_for(eid)
    name, fn = POSES[index % len(POSES)]
    parts, anchor = fn()

    def flat(xs):
        for x in xs:
            if isinstance(x, list):
                yield from flat(x)
            else:
                yield x
    parts = list(flat(parts)) + prop(hat_parts(HATS[(index // len(POSES)) % len(HATS)], anchor))
    xs0 = min(p[3][0] for p in parts) - 2
    ys0 = min(p[3][1] for p in parts) - 2
    xs1 = max(p[3][2] for p in parts) + 2
    ys1 = max(p[3][3] for p in parts) + 2
    return name, parts, (xs0, ys0, xs1, ys1), T.get("pattern", "")


# ------------------------------------------------------------------ output
def to_svg(parts, color="#000"):
    out = []
    for kind, d, w, _ in parts:
        if kind.endswith("f"):
            out.append(f'<path d="{d}" fill="{color}"/>')
        else:
            out.append(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>')
    return "".join(out)


def pattern_svg(kind, bbox, seed, color):
    """Same procedural markings the app draws (see Silhouette.kt)."""
    x0, y0, x1, y1 = bbox
    out = []
    rnd = _Rnd(seed)
    if kind in ("spots", "rosettes"):
        step = 7.5 if kind == "spots" else 10.0
        y = y0
        row = 0
        while y < y1:
            x = x0 + (step / 2 if row % 2 else 0)
            while x < x1:
                jx, jy = (rnd.next() - 0.5) * step * 0.5, (rnd.next() - 0.5) * step * 0.5
                if kind == "spots":
                    out.append(f'<circle cx="{x + jx:.1f}" cy="{y + jy:.1f}" r="{1.6 + rnd.next() * 0.9:.2f}" fill="{color}"/>')
                else:
                    out.append(f'<circle cx="{x + jx:.1f}" cy="{y + jy:.1f}" r="2.8" fill="none" stroke="{color}" stroke-width="1.3"/>')
                x += step
            y += step * 0.85
            row += 1
    elif kind == "stripes":
        x = x0
        while x < x1:
            out.append(f'<path d="M{x:.1f},{y0:.1f} Q{x + 4:.1f},{(y0 + y1) / 2:.1f} {x - 1:.1f},{y1:.1f}" fill="none" stroke="{color}" stroke-width="2.2"/>')
            x += 8
    elif kind == "patches":
        for _ in range(5):
            cx, cy = x0 + rnd.next() * (x1 - x0), y0 + rnd.next() * (y1 - y0)
            out.append(f'<ellipse cx="{cx:.1f}" cy="{cy:.1f}" rx="{7 + rnd.next() * 6:.1f}" ry="{5 + rnd.next() * 4:.1f}" fill="{color}"/>')
    return "".join(out)


class _Rnd:
    """Tiny LCG shared (bit-for-bit) with the Kotlin renderer."""
    def __init__(self, seed):
        self.s = (seed * 2654435761) & 0xFFFFFFFF

    def next(self):
        self.s = (self.s * 1664525 + 1013904223) & 0xFFFFFFFF
        return (self.s >> 8) / float(1 << 24)


def tile(x, y, cell, label, parts, bbox, pattern, seed, tint):
    x0, y0, x1, y1 = bbox
    inner = cell - 20
    sc = min(inner / (x1 - x0), inner / (y1 - y0))
    tx = 4 + (inner - (x1 - x0) * sc) / 2 - x0 * sc
    ty = 4 + (inner - (y1 - y0) * sc) / 2 - y0 * sc
    glow = "".join(
        (f'<path d="{d}" fill="{tint}" stroke="{tint}" stroke-width="3" stroke-linejoin="round"/>' if k.endswith("f") else
         f'<path d="{d}" fill="none" stroke="{tint}" stroke-width="{w + 3}" stroke-linecap="round" stroke-linejoin="round"/>')
        for k, d, w, _ in parts)
    mid = f"m{seed}"
    cat_only = [p for p in parts if not p[0].startswith("p")]
    mask = f'<mask id="{mid}">{to_svg(cat_only, "#fff")}</mask>'
    pat = f'<g mask="url(#{mid})" opacity="0.38">{pattern_svg(pattern, bbox, seed, tint)}</g>' if pattern else ""
    return (f'<g transform="translate({x + 6},{y + 4})"><rect width="{cell - 12}" height="{cell - 12}" rx="12" fill="{tint}" fill-opacity="0.10"/>'
            f'<g transform="translate({tx:.2f},{ty:.2f}) scale({sc:.4f})">{mask}<g opacity="0.5">{glow}</g>{to_svg(parts, "#050506")}{pat}</g>'
            f'<text x="{(cell - 12) / 2}" y="{cell - 3}" font-size="8" fill="#8E8A84" text-anchor="middle" font-family="sans-serif">{label}</text></g>')


def preview():
    import cairosvg
    cols, cell = 12, 110
    rows = math.ceil(len(ENTRIES) / cols)
    tiles = []
    for i, (eid, name) in enumerate(ENTRIES):
        pname, parts, bbox, pattern = build(i, eid)
        tiles.append(tile((i % cols) * cell, (i // cols) * cell, cell, f"#{i + 1:03d} {name}"[:22], parts, bbox, pattern, i + 1,
                          "#6FE0B4" if i >= len(DOMESTIC) else "#FFB547"))
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{cols * cell * 2}" height="{rows * cell * 2}" '
           f'viewBox="0 0 {cols * cell} {rows * cell}"><rect width="100%" height="100%" fill="#0A0A0C"/>{"".join(tiles)}</svg>')
    cairosvg.svg2png(bytestring=svg.encode(), write_to=OUT_PNG)


def kotlin():
    def parts_kt(parts):
        return "listOf(" + ", ".join(f'P("{d}", {w}f{", true" if k.startswith("p") else ""})' for k, d, w, _ in parts) + ")"
    entries = [(eid,) + build(i, eid) for i, (eid, _) in enumerate(ENTRIES)]
    chunks = [entries[i:i + 15] for i in range(0, len(entries), 15)]
    funs = []
    for ci, chunk in enumerate(chunks):
        body = "\n".join(
            f'        m["{eid}"] = S("{pname}", {parts_kt(parts)}, floatArrayOf({b[0]:.2f}f, {b[1]:.2f}f, {b[2]:.2f}f, {b[3]:.2f}f), "{pat}")'
            for eid, pname, parts, b, pat in chunk)
        funs.append(f"    private fun c{ci}(m: HashMap<String, S>) {{\n{body}\n    }}")
    calls = " ".join(f"c{i}(m);" for i in range(len(chunks)))
    src = f'''// GENERATED by tools/poses.py — do not edit by hand.
package com.gattodex.app.ui

/**
 * One silhouette piece: SVG path data; [stroke] > 0 means a round-capped stroke of that width.
 * [prop] pieces are scenery/hats: black, but never get coat markings.
 */
class P(val d: String, val stroke: Float, val prop: Boolean = false)

/** A locked-slot silhouette: pose name, pieces, bounds (minX, minY, maxX, maxY) and coat pattern. */
class S(val pose: String, val parts: List<P>, val bounds: FloatArray, val pattern: String)

object Silhouettes {{
    private val all: Map<String, S> by lazy {{ HashMap<String, S>(128).also {{ m -> {calls} }} }}

    fun get(id: String): S = all[id] ?: all.getValue("mystery")

{chr(10).join(funs)}
}}
'''
    with open(OUT_KT, "w") as fh:
        fh.write(src)


if __name__ == "__main__":
    preview()
    kotlin()
    print(f"{len(ENTRIES)} entries, {len(POSES)} poses x {len(HATS)} hats")
