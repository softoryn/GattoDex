"""
Realistic black cat silhouettes for locked GattoDex slots.

Shapes are built from smooth Catmull-Rom outlines (bodies, heads, ears) and tapered
strokes (legs ending in paws, tails thinning to a tip) so they read as real cats.
Breed traits change ears, tails, build, leg length and fur.

  python3 tools/cats.py   -> app/.../ui/Silhouettes.kt + tools/cats_preview.png
"""
import math
import os
import sys

HERE = os.path.dirname(__file__)
OUT_KT = os.path.join(HERE, "..", "app/src/main/java/com/gattodex/app/ui/Silhouettes.kt")
OUT_PNG = os.path.join(HERE, "cats_preview.png")
sys.path.insert(0, os.path.join(HERE, "..", "ml"))
from catalog import DOMESTIC, WILD  # noqa: E402

T = {}  # traits of the cat being drawn


# =============================================================== geometry
def smooth_closed(pts, tension=1.0):
    n = len(pts)
    d = f"M{pts[0][0]:.2f},{pts[0][1]:.2f}"
    for i in range(n):
        p0, p1, p2, p3 = pts[(i - 1) % n], pts[i], pts[(i + 1) % n], pts[(i + 2) % n]
        c1 = (p1[0] + (p2[0] - p0[0]) / 6 * tension, p1[1] + (p2[1] - p0[1]) / 6 * tension)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6 * tension, p2[1] - (p3[1] - p1[1]) / 6 * tension)
        d += f" C{c1[0]:.2f},{c1[1]:.2f} {c2[0]:.2f},{c2[1]:.2f} {p2[0]:.2f},{p2[1]:.2f}"
    return d + " Z"


def bbox(pts, pad=1.5):
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    return (min(xs) - pad, min(ys) - pad, max(xs) + pad, max(ys) + pad)


def blob(pts, tension=1.0, kind="f"):
    return (kind, smooth_closed(pts, tension), 0, bbox(pts))


def prop_poly(pts):
    d = "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z"
    return ("pf", d, 0, bbox(pts, 0.5))


def ellipse_pts(cx, cy, rx, ry, rot=0, n=14):
    t = math.radians(rot)
    out = []
    for i in range(n):
        a = 2 * math.pi * i / n
        x, y = rx * math.cos(a), ry * math.sin(a)
        out.append((cx + x * math.cos(t) - y * math.sin(t), cy + x * math.sin(t) + y * math.cos(t)))
    return out


def oval(cx, cy, rx, ry, rot=0):
    return blob(ellipse_pts(cx, cy, rx, ry, rot))


def bez(p0, p1, p2, p3, t):
    u = 1 - t
    return (u ** 3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t ** 3 * p3[0],
            u ** 3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t ** 3 * p3[1])


def taper_pts(ctrl, w0, w1, n=12, ease=1.0):
    """Outline of a stroke along a cubic bezier whose width goes w0 -> w1, with a rounded tip."""
    pts = [bez(*ctrl, i / n) for i in range(n + 1)]
    left, right = [], []
    for i, p in enumerate(pts):
        a = pts[max(i - 1, 0)]
        b = pts[min(i + 1, n)]
        dx, dy = b[0] - a[0], b[1] - a[1]
        L = math.hypot(dx, dy) or 1
        nx, ny = -dy / L, dx / L
        t = (i / n) ** ease
        w = (w0 + (w1 - w0) * t) / 2
        left.append((p[0] + nx * w, p[1] + ny * w))
        right.append((p[0] - nx * w, p[1] - ny * w))
    # rounded tip
    a, b = pts[-2], pts[-1]
    dx, dy = b[0] - a[0], b[1] - a[1]
    L = math.hypot(dx, dy) or 1
    tip = (b[0] + dx / L * w1 * 0.45, b[1] + dy / L * w1 * 0.45)
    return left + [tip] + right[::-1]


def taper(ctrl, w0, w1, n=12, ease=1.0):
    return blob(taper_pts(ctrl, w0, w1, n, ease))


def furry(pts, amp):
    """Adds soft fur tufts to an outline (for long-haired cats)."""
    if amp <= 0:
        return pts
    cx = sum(p[0] for p in pts) / len(pts)
    cy = sum(p[1] for p in pts) / len(pts)
    out = []
    n = len(pts)
    for i in range(n):
        a, b = pts[i], pts[(i + 1) % n]
        out.append(a)
        mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
        dx, dy = mx - cx, my - cy
        L = math.hypot(dx, dy) or 1
        k = amp * (1.0 if i % 2 == 0 else 0.55)
        out.append((mx + dx / L * k, my + dy / L * k))
    return out


def xf(pts, cx, cy, s, flip=1, tilt=0):
    """Local head coords -> world: scale s, optional horizontal flip, rotate tilt (deg, clockwise)."""
    t = math.radians(tilt)
    out = []
    for x, y in pts:
        x *= flip
        x, y = x * s, y * s
        out.append((cx + x * math.cos(t) - y * math.sin(t), cy + x * math.sin(t) + y * math.cos(t)))
    return out


# =============================================================== breed-aware anatomy
def body(pts):
    """A torso outline. Build (slender/stocky) squashes it around its centre line; fluffy adds fur."""
    k = T.get("build", 1.0)
    cy = sum(p[1] for p in pts) / len(pts)
    pts = [(x, cy + (y - cy) * k) for x, y in pts]
    return blob(furry(pts, T.get("fur", 0)))


def leg(top, foot, w0=6.5, w1=3.0, bend=0.0, paw_dir=1, hind=False):
    """Tapered leg ending in a paw. Leg length follows the breed (long legs / Munchkin)."""
    k = T.get("leg", 1.0)
    foot = (top[0] + (foot[0] - top[0]) * k, top[1] + (foot[1] - top[1]) * k)
    dx, dy = foot[0] - top[0], foot[1] - top[1]
    L = math.hypot(dx, dy) or 1
    nx, ny = -dy / L, dx / L
    if hind:  # hock: knee forward, ankle back
        c1 = (top[0] + dx * 0.35 + nx * bend * 1.6, top[1] + dy * 0.35 + ny * bend * 1.6)
        c2 = (top[0] + dx * 0.6 - nx * bend * 1.2, top[1] + dy * 0.6 - ny * bend * 1.2)
    else:
        c1 = (top[0] + dx * 0.33 + nx * bend, top[1] + dy * 0.33 + ny * bend)
        c2 = (top[0] + dx * 0.66 + nx * bend * 0.5, top[1] + dy * 0.66 + ny * bend * 0.5)
    w0 *= T.get("legw", 1.0) * 1.18
    w1 *= T.get("legw", 1.0) * 1.12
    parts = [taper((top, c1, c2, foot), w0, w1, ease=0.65)]
    # muscle where the leg meets the body (haunch for hind legs, shoulder for front)
    ang_body = math.degrees(math.atan2(dy, dx))
    if hind:
        parts.append(oval(top[0], top[1] - w0 * 0.15, w0 * 0.95, w0 * 0.8, rot=ang_body))
    else:
        parts.append(oval(top[0], top[1] - w0 * 0.2, w0 * 0.7, w0 * 0.6, rot=ang_body))
    ang = math.degrees(math.atan2(dy, dx)) - 90
    parts.append(oval(foot[0] + paw_dir * w1 * 0.3, foot[1] - 0.3, w1 * 0.85, w1 * 0.5, rot=ang * 0.3))
    return parts


def neck(head_c, head_s, shoulder_l, shoulder_r):
    """Fills the gap between a head and the shoulders."""
    hx, hy = head_c
    return blob([(hx - head_s * 0.62, hy + head_s * 0.35), (hx + head_s * 0.62, hy + head_s * 0.35), shoulder_r,
                 ((shoulder_l[0] + shoulder_r[0]) / 2, max(shoulder_l[1], shoulder_r[1]) + 2), shoulder_l], tension=0.8)


def tail(ctrl, w0=5.2, w1=2.0):
    kind = T.get("tail", "normal")
    if kind == "none":
        return [oval(ctrl[0][0], ctrl[0][1], 2.6, 2.2)]
    if kind in ("stub", "pom"):
        p0 = ctrl[0]
        end = bez(*ctrl, 0.18)
        c = ((p0[0] * 2 + end[0]) / 3, (p0[1] * 2 + end[1]) / 3)
        parts = [taper((p0, c, c, end), w0 * 1.2, w0 * 1.0)]
        if kind == "pom":
            parts.append(blob(furry(ellipse_pts(end[0], end[1], w0 * 0.75, w0 * 0.7, n=8), 0.9)))
        return parts
    if kind == "fluffy":
        return [blob(furry(taper_pts(ctrl, w0 * 1.75, w1 * 2.2, n=14, ease=0.7), 0.9))]
    return [taper(ctrl, w0, w1, n=14, ease=0.9)]


# ---- ears (local head units; y up is negative). Each returns list of point-lists.
def _ear(base_a, base_b, tip, style, front_x):
    mx, my = (base_a[0] + base_b[0]) / 2, (base_a[1] + base_b[1]) / 2

    def scale(p, k, kw=1.0):
        return (mx + (p[0] - mx) * kw, my + (p[1] - my) * k)

    extras = []
    if style == "big":
        a, b = scale(base_a, 1.0, 1.25), scale(base_b, 1.0, 1.25)
        t = (mx + (tip[0] - mx) * 1.35, my + (tip[1] - my) * 1.5)
    elif style == "small":
        a, b = scale(base_a, 1, 0.8), scale(base_b, 1, 0.8)
        t = (mx + (tip[0] - mx) * 0.6, my + (tip[1] - my) * 0.55)
    elif style == "round":
        a, b = scale(base_a, 1, 0.75), scale(base_b, 1, 0.75)
        t = (mx + (tip[0] - mx) * 0.5, my + (tip[1] - my) * 0.55)
        # semicircle-ish ear
        r = math.hypot(b[0] - a[0], b[1] - a[1]) / 2
        cx, cy = mx, my - r * 0.2
        return [[a] + [(cx + r * math.cos(math.radians(180 + k * 30)), cy + r * 1.05 * math.sin(math.radians(180 + k * 30))) for k in range(1, 6)] + [b]]
    elif style == "fold":
        a, b = scale(base_a, 1, 0.85), scale(base_b, 1, 0.85)
        t = (mx + front_x * 0.38, my - 0.2)  # flap folded forward & down
        return [[a, (mx - front_x * 0.05, my - 0.3), t, (mx + front_x * 0.2, my - 0.02), b]]
    else:
        a, b, t = base_a, base_b, tip
    near_tip_l = (t[0] + (a[0] - t[0]) * 0.12, t[1] + (a[1] - t[1]) * 0.12)
    near_tip_r = (t[0] + (b[0] - t[0]) * 0.12, t[1] + (b[1] - t[1]) * 0.12)
    shape = [a, ((a[0] + t[0]) / 2 - 0.05, (a[1] + t[1]) / 2), near_tip_l, t, near_tip_r, ((b[0] + t[0]) / 2 + 0.04, (b[1] + t[1]) / 2), b]
    out = [shape]
    if style == "tuft":
        out.append(("taper", (t, (t[0], t[1] - 0.2), (t[0] - 0.02, t[1] - 0.38), (t[0] + 0.02, t[1] - 0.6)), 0.22, 0.04))
    if style == "curl":
        out.append(("taper", (t, (t[0] - front_x * 0.22, t[1] - 0.12), (t[0] - front_x * 0.48, t[1] + 0.02), (t[0] - front_x * 0.44, t[1] + 0.3)), 0.24, 0.1))
    return out


def _emit(shapes, cx, cy, s, flip, tilt):
    parts = []
    for sh in shapes:
        if isinstance(sh, tuple) and sh[0] == "taper":
            _, ctrl, w0, w1 = sh
            parts.append(taper(tuple(xf(ctrl, cx, cy, s, flip, tilt)), w0 * s, w1 * s, n=8))
        else:
            parts.append(blob(xf(sh, cx, cy, s, flip, tilt), tension=0.9))
    return parts


def mane(cx, cy, s, flip, tilt, local_c=(0.0, 0.15)):
    pts = []
    n = 26
    for i in range(n):
        a = 2 * math.pi * i / n
        r = 1.75 if i % 2 == 0 else 1.5
        pts.append((local_c[0] + r * math.cos(a) * 1.05, local_c[1] + 0.25 + r * math.sin(a)))
    return [blob(xf(pts, cx, cy, s, flip, tilt), tension=0.8)]


PROFILE = [(-0.9, 0.1), (-0.92, -0.38), (-0.62, -0.8), (-0.08, -0.98), (0.42, -0.86), (0.78, -0.55), (0.93, -0.22),
           (1.08, 0.04), (1.07, 0.27), (0.9, 0.46), (0.55, 0.62), (0.05, 0.7), (-0.45, 0.62), (-0.82, 0.42)]
FRONT = [(0, -0.86), (0.55, -0.8), (0.9, -0.4), (1.08, 0.08), (1.0, 0.42), (0.6, 0.72), (0, 0.84), (-0.6, 0.72),
         (-1.0, 0.42), (-1.08, 0.08), (-0.9, -0.4), (-0.55, -0.8)]


def head_profile(cx, cy, s, facing=1, tilt=0):
    """Side-view head with muzzle, facing right (facing=1) or left (-1)."""
    style = T.get("ears", "normal")
    parts = []
    if T.get("mane"):
        parts += mane(cx, cy, s, facing, tilt, (-0.15, 0.1))
    parts.append(blob(xf(PROFILE, cx, cy, s, facing, tilt)))
    if T.get("fur", 0) > 0:  # cheek ruff
        ruff = furry([(-0.6, 0.2), (-0.2, 0.55), (0.3, 0.75), (0.1, 1.05), (-0.5, 0.95), (-0.95, 0.55)], 0.18)
        parts.append(blob(xf(ruff, cx, cy, s, facing, tilt)))
    shapes = _ear((-0.82, -0.5), (-0.2, -0.92), (-0.66, -1.52), style, 1) + \
        _ear((-0.12, -0.95), (0.42, -0.78), (0.12, -1.5), style, 1)
    parts += _emit(shapes, cx, cy, s, facing, tilt)
    return parts


def head_front(cx, cy, s, tilt=0):
    """Face-on head with cheeks."""
    style = T.get("ears", "normal")
    parts = []
    if T.get("mane"):
        parts += mane(cx, cy, s, 1, tilt)
    pts = furry(FRONT, 0.12) if T.get("fur", 0) > 0 else FRONT
    parts.append(blob(xf(pts, cx, cy, s, 1, tilt)))
    shapes = _ear((-0.92, -0.32), (-0.3, -0.84), (-0.82, -1.5), style, -1) + \
        _ear((0.3, -0.84), (0.92, -0.32), (0.82, -1.5), style, 1)
    parts += _emit(shapes, cx, cy, s, 1, tilt)
    return parts


# =============================================================== poses
POSES = []  # (name, fn, tails) ; fn(tail_index) -> parts


def pose(name):
    def deco(fn):
        POSES.append((name, fn))
        return fn
    return deco


def pick(options, k):
    return options[k % len(options)]


@pose("Sitting pretty")
def _(k):
    tails = [((26, 86), (40, 97), (60, 96), (70, 89)), ((24, 84), (12, 88), (6, 80), (8, 70)),
             ((24, 78), (10, 70), (9, 50), (17, 41)), ((25, 86), (14, 90), (6, 91), (-1, 88))]
    return [body([(28, 89), (22, 80), (22, 68), (27, 57), (35, 48), (43, 41), (50, 36), (58, 37), (62, 46), (61, 58), (58, 70), (54, 82), (48, 89)]),
            oval(36, 88, 7, 2.6)] + \
        leg((58, 62), (58, 89), 6.8, 3.2) + leg((54, 64), (54, 89), 6.5, 3.1) + \
        head_profile(57, 31, 10.5, 1, -6) + tail(pick(tails, k))


@pose("On the prowl")
def _(k):
    tails = [((21, 52), (9, 42), (9, 28), (15, 21)), ((21, 54), (10, 60), (8, 70), (11, 79)),
             ((21, 52), (12, 49), (4, 50), (-3, 47)), ((21, 52), (12, 34), (24, 20), (29, 26))]
    return [body([(20, 56), (25, 49), (36, 46), (48, 48), (58, 46), (67, 45), (74, 51), (73, 60), (64, 65), (52, 64), (40, 65), (29, 65), (22, 61)]),
            blob([(62, 48), (71, 40), (79, 43), (77, 54), (67, 58)])] + \
        leg((68, 57), (71, 84), 6.6, 3.0, bend=1.2) + leg((62, 59), (60, 84), 6.2, 3.0, bend=-1) + \
        leg((29, 57), (25, 84), 8.5, 3.0, bend=3, hind=True) + leg((36, 59), (39, 84), 8, 3.0, bend=3, hind=True) + \
        head_profile(81, 44, 8.8, 1, 12) + tail(pick(tails, k))


@pose("Loaf")
def _(k):
    tails = [((74, 82), (84, 90), (70, 93), (54, 91)), ((76, 80), (88, 84), (94, 80), (97, 72)),
             ((76, 84), (86, 90), (92, 92), (99, 90)), ((74, 80), (86, 76), (90, 66), (86, 58))]
    return [body([(20, 90), (17, 80), (24, 68), (38, 62), (55, 61), (70, 64), (79, 72), (80, 84), (74, 90)]),
            oval(18, 89, 6, 2.4)] + head_profile(27, 60, 10, -1, 4) + tail(pick(tails, k))


@pose("Front and centre")
def _(k):
    tails = [((62, 86), (78, 92), (82, 80), (76, 72)), ((38, 86), (22, 92), (18, 80), (24, 72)),
             ((60, 84), (74, 80), (80, 66), (74, 54)), ((60, 87), (74, 92), (88, 92), (94, 86))]
    return [body([(34, 90), (30, 80), (31, 66), (36, 54), (42, 45), (50, 42), (58, 45), (64, 54), (69, 66), (70, 80), (66, 90)])] + \
        leg((45, 60), (44, 90), 6.5, 3.3) + leg((55, 60), (56, 90), 6.5, 3.3) + \
        [neck((50, 36), 12, (40, 50), (60, 50))] + head_front(50, 35, 12) + tail(pick(tails, k))


@pose("Sploot")
def _(k):
    tails = [((22, 78), (12, 74), (6, 66), (8, 56)), ((22, 80), (12, 80), (4, 76), (-3, 74)),
             ((24, 76), (20, 62), (28, 52), (34, 56)), ((22, 80), (14, 86), (10, 94), (16, 98))]
    return [body([(21, 81), (29, 73), (48, 70), (64, 71), (75, 76), (74, 85), (58, 88), (38, 88), (24, 86)])] + \
        leg((27, 81), (6, 84), 9.0, 3.4, paw_dir=-1) + leg((29, 84), (9, 90), 9.0, 3.4, paw_dir=-1) + \
        leg((70, 82), (88, 86), 7.0, 3.4) + leg((66, 84), (84, 90), 7.0, 3.4) + \
        head_profile(79, 70, 10, 1, 2) + tail(pick(tails, k))


@pose("Belly up")
def _(k):
    tails = [((75, 74), (87, 80), (93, 74), (95, 64)), ((75, 76), (87, 84), (96, 84), (102, 80)),
             ((74, 73), (85, 67), (90, 57), (86, 48)), ((73, 78), (83, 90), (71, 96), (61, 92))]
    paws_up = [taper(((57, 66), (55, 58), (53, 54), (57, 51)), 7.4, 3.6, ease=0.7), oval(58.5, 51, 3.4, 2.4, rot=20),
               taper(((64, 67), (65, 59), (66, 55), (70, 53)), 7.4, 3.6, ease=0.7), oval(71.5, 53.5, 3.4, 2.4, rot=30),
               taper(((36, 67), (31, 60), (28, 56), (30, 51)), 9.5, 3.8, ease=0.7), oval(31, 50.5, 3.6, 2.5, rot=-10),
               taper(((45, 65), (44, 57), (44, 53), (48, 50)), 9.5, 3.8, ease=0.7), oval(49.5, 50.5, 3.6, 2.5, rot=10)]
    return [body([(24, 74), (31, 65), (48, 62), (64, 64), (75, 71), (72, 80), (56, 83), (37, 82), (27, 79)])] + paws_up + \
        [blob([(26, 68), (20, 72), (22, 80), (30, 79)])] + head_profile(17, 75, 10, -1, -28) + tail(pick(tails, k))


@pose("Curled up asleep")
def _(k):
    tails = [((76, 82), (70, 95), (42, 95), (24, 87)), ((78, 78), (90, 84), (88, 94), (76, 96)),
             ((78, 76), (92, 72), (96, 82), (90, 90)), ((76, 84), (66, 96), (36, 96), (20, 90))]
    return [body([(20, 81), (24, 70), (36, 63), (52, 61), (68, 64), (78, 72), (79, 83), (67, 89), (46, 90), (28, 89)]),
            oval(22, 86, 6, 3)] + head_profile(27, 67, 10.5, -1, 10) + tail(pick(tails, k))


@pose("Bath time")
def _(k):
    tails = [((30, 87), (18, 92), (10, 88), (6, 80)), ((32, 88), (46, 96), (66, 96), (76, 90)),
             ((30, 85), (18, 80), (12, 70), (14, 60)), ((30, 88), (18, 91), (6, 92), (-2, 90))]
    return [body([(31, 89), (25, 79), (26, 65), (33, 55), (43, 50), (53, 52), (60, 60), (61, 74), (56, 86), (45, 90)])] + \
        leg((50, 72), (67, 31), 10, 3.8, bend=-6) + leg((42, 82), (66, 90), 7.6, 3.2) + leg((35, 66), (31, 89), 6.2, 3.1) + \
        head_profile(55, 47, 10, 1, 24) + tail(pick(tails, k))


@pose("Mid-leap")
def _(k):
    tails = [((22, 50), (12, 46), (4, 40), (-3, 38)), ((22, 52), (12, 56), (4, 52), (-2, 46)),
             ((22, 49), (14, 38), (6, 34), (0, 36)), ((22, 51), (10, 50), (2, 56), (-4, 62))]
    return [body([(20, 54), (27, 44), (44, 39), (60, 36), (74, 38), (81, 46), (75, 54), (58, 58), (42, 60), (27, 60)])] + \
        leg((74, 46), (95, 51), 7.0, 3.4) + leg((71, 49), (92, 58), 7.0, 3.4) + \
        leg((27, 52), (6, 63), 9.4, 3.4, paw_dir=-1) + leg((30, 55), (11, 70), 9.4, 3.4, paw_dir=-1) + \
        head_profile(85, 38, 8.6, 1, 2) + tail(pick(tails, k))


@pose("Stalking")
def _(k):
    tails = [((19, 75), (10, 76), (2, 74), (-5, 76)), ((20, 73), (10, 66), (6, 58), (10, 52)),
             ((19, 76), (12, 82), (6, 88), (0, 88)), ((20, 74), (14, 64), (22, 58), (18, 50))]
    return [body([(18, 75), (25, 68), (40, 66), (54, 67), (66, 71), (73, 77), (67, 84), (49, 85), (31, 84), (21, 81)])] + \
        leg((67, 79), (77, 87), 6.2, 3.0, bend=2) + leg((62, 81), (69, 88), 6.0, 3.0, bend=1) + \
        leg((27, 75), (30, 87), 9, 3.0, bend=3, hind=True) + \
        head_profile(80, 73, 9.2, 1, 8) + tail(pick(tails, k))


@pose("Spooked")
def _(k):
    tails = [((23, 56), (13, 42), (18, 28), (11, 16)), ((23, 58), (10, 52), (6, 40), (10, 30)),
             ((24, 56), (20, 40), (28, 28), (24, 18)), ((22, 60), (10, 62), (2, 54), (2, 44))]
    return [body(furry([(21, 66), (25, 50), (35, 38), (50, 34), (64, 38), (73, 50), (77, 64), (71, 62), (60, 52), (50, 50), (40, 52), (29, 62)], 0.9))] + \
        leg((26, 62), (24, 90), 6.0, 3.0) + leg((32, 58), (33, 90), 6.0, 3.0) + \
        leg((70, 58), (70, 90), 6.0, 3.0) + leg((75, 62), (78, 90), 6.0, 3.0) + \
        head_profile(82, 60, 9.2, 1, 6) + tail(pick(tails, k), 7, 3)


@pose("Reaching up")
def _(k):
    tails = [((44, 84), (30, 92), (20, 90), (14, 80)), ((52, 86), (66, 92), (76, 90), (80, 80)),
             ((44, 82), (32, 80), (26, 70), (30, 60)), ((46, 86), (34, 94), (22, 96), (12, 94))]
    return [body([(40, 88), (36, 76), (38, 60), (42, 47), (48, 39), (56, 39), (60, 49), (60, 64), (58, 78), (54, 88)])] + \
        leg((43, 80), (40, 93), 8.5, 3.4) + leg((54, 80), (58, 93), 8.5, 3.4) + \
        leg((50, 43), (45, 13), 5.6, 2.8, bend=-2) + leg((56, 43), (62, 15), 5.6, 2.8, bend=2) + \
        head_profile(55, 31, 9.5, 1, -28) + tail(pick(tails, k))


@pose("If I fits, I sits")
def _(k):
    tails = [None, ((79, 63), (90, 56), (93, 44), (87, 34)), ((21, 63), (10, 58), (7, 46), (13, 36)),
             ((62, 57), (72, 42), (66, 28), (73, 20))]
    t = pick(tails, k)
    return [prop_poly([(16, 58), (84, 58), (81, 92), (19, 92)]), prop_poly([(16, 58), (4, 49), (9, 45), (25, 58)]),
            prop_poly([(84, 58), (96, 49), (91, 45), (75, 58)])] + \
        ([] if t is None else tail(t)) + [oval(50, 58, 15, 7)] + head_front(50, 45, 12) + \
        [oval(39, 58.5, 5.4, 3.3), oval(61, 58.5, 5.4, 3.3)]


@pose("Peekaboo")
def _(k):
    tails = [None, ((72, 66), (82, 52), (79, 38), (87, 31)), ((28, 66), (18, 52), (21, 38), (13, 31)),
             ((60, 66), (64, 48), (56, 40), (61, 29))]
    t = pick(tails, k)
    return ([] if t is None else tail(t)) + [oval(50, 67, 19, 8)] + head_front(50, 52, 15) + \
        [prop_poly([(0, 67), (100, 67), (100, 100), (0, 100)]), oval(34, 67, 6.5, 3.6), oval(66, 67, 6.5, 3.6)]


@pose("Over the shoulder")
def _(k):
    tails = [((21, 52), (9, 42), (9, 28), (15, 21)), ((21, 54), (10, 60), (8, 70), (11, 79)),
             ((21, 52), (12, 49), (4, 50), (-3, 47)), ((21, 52), (12, 34), (24, 20), (29, 26))]
    return [body([(20, 56), (25, 49), (36, 46), (48, 48), (58, 46), (67, 45), (74, 51), (73, 60), (64, 65), (52, 64), (40, 65), (29, 65), (22, 61)]),
            blob([(60, 50), (68, 40), (76, 42), (75, 54), (66, 58)])] + \
        leg((68, 57), (69, 84), 6.6, 3.0) + leg((62, 59), (61, 84), 6.2, 3.0) + \
        leg((29, 57), (25, 84), 8.5, 3.0, bend=3, hind=True) + leg((36, 59), (37, 84), 8, 3.0, bend=3, hind=True) + \
        head_profile(71, 38, 8.8, -1, -6) + tail(pick(tails, k))


@pose("Window watcher")
def _(k):
    tails = [((34, 88), (20, 92), (8, 90), (2, 84)), ((66, 88), (80, 92), (92, 90), (98, 84)),
             ((36, 88), (50, 96), (70, 96), (82, 90)), ((34, 86), (22, 82), (16, 72), (20, 62))]
    return [body([(32, 90), (28, 78), (30, 64), (36, 54), (44, 48), (52, 46), (60, 50), (66, 60), (70, 74), (68, 88), (50, 91)])] + \
        [blob([(40, 50), (46, 40), (56, 40), (62, 50), (56, 54), (46, 54)])] + head_profile(52, 33, 11, 1, -4) + tail(pick(tails, k))


@pose("Stretched out")
def _(k):
    tails = [((22, 72), (12, 68), (6, 60), (8, 50)), ((22, 74), (12, 76), (4, 72), (-3, 70)),
             ((23, 77), (14, 84), (8, 92), (14, 98)), ((22, 72), (16, 60), (24, 52), (20, 44))]
    return [body([(21, 74), (31, 64), (50, 61), (66, 63), (77, 69), (75, 79), (60, 84), (40, 84), (25, 81)])] + \
        leg((70, 76), (91, 84), 7.0, 3.4) + leg((66, 78), (86, 89), 7.0, 3.4) + \
        leg((30, 75), (17, 90), 9.4, 3.4, paw_dir=-1) + leg((35, 77), (27, 93), 9.4, 3.4, paw_dir=-1) + \
        head_profile(83, 71, 9.5, 1, 22) + tail(pick(tails, k))


@pose("Couch potato")
def _(k):
    tails = [((34, 86), (22, 92), (12, 90), (6, 82)), ((36, 88), (24, 96), (12, 98), (4, 94)),
             ((33, 84), (22, 80), (16, 70), (20, 60)), ((38, 89), (50, 97), (66, 98), (74, 94))]
    return [body([(36, 88), (30, 78), (30, 62), (34, 49), (42, 41), (52, 41), (58, 51), (60, 66), (58, 80), (52, 88)])] + \
        leg((50, 82), (80, 86), 8.4, 3.4) + leg((46, 85), (76, 92), 8.4, 3.4) + \
        leg((54, 56), (60, 72), 5.2, 2.7, bend=2) + leg((38, 56), (34, 72), 5.2, 2.7, bend=-2) + \
        [neck((44, 33), 11, (36, 48), (54, 46))] + head_front(44, 33, 11, -10) + tail(pick(tails, k))


# =============================================================== breed traits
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
SLENDER = _ids("oriental_shorthair oriental_longhair siamese balinese thai abyssinian somali cornish_rex devon_rex peterbald "
               "savannah serval cheetah caracal egyptian_mau singapura chausie jungle_cat sphynx donskoy")
STOCKY = _ids("british_shorthair british_longhair persian exotic_shorthair himalayan chartreux manx cymric pallas_cat lion "
              "tiger jaguar selkirk_rex ragdoll ragamuffin scottish_fold munchkin")
LONG_LEGS = _ids("serval savannah cheetah caracal chausie jungle_cat oriental_shorthair")
SHORT_LEGS = {"munchkin": 0.55, "jaguarundi": 0.78, "pallas_cat": 0.85, "flat_headed_cat": 0.85}
FURRY = _ids("persian himalayan maine_coon norwegian_forest siberian ragdoll ragamuffin turkish_angora domestic_longhair "
             "british_longhair birman nebelung pallas_cat snow_leopard selkirk_rex laperm somali balinese oriental_longhair")


def traits_for(eid):
    t = {}
    for k, v in EARS.items():
        if eid in v:
            t["ears"] = k
    for k, v in TAILS.items():
        if eid in v:
            t["tail"] = k
    if eid in SLENDER:
        t["build"] = 0.84
    if eid in STOCKY:
        t["build"] = 1.16
        t["legw"] = 1.12
    if eid in LONG_LEGS:
        t["leg"] = 1.16
    if eid in SHORT_LEGS:
        t["leg"] = SHORT_LEGS[eid]
        t["legw"] = 1.2
    if eid in FURRY:
        t["fur"] = 1.4
    if eid == "lion":
        t["mane"] = True
    return t


# Poses that clearly show each kind of hint
SHOWS_HEAD = ["Front and centre", "Peekaboo", "If I fits, I sits", "Sitting pretty", "On the prowl", "Over the shoulder",
              "Couch potato", "Window watcher", "Stalking", "Reaching up"]
SHOWS_TAIL = ["On the prowl", "Over the shoulder", "Sitting pretty", "Mid-leap", "Stalking", "Spooked", "Sploot", "Stretched out",
              "Loaf", "Window watcher"]
SHOWS_LEGS = ["On the prowl", "Over the shoulder", "Spooked", "Front and centre", "Sitting pretty", "Stretched out", "Mid-leap"]
SHOWS_MANE = ["Front and centre", "Sitting pretty", "Peekaboo", "On the prowl", "Couch potato"]
SHOWS_BODY = ["On the prowl", "Over the shoulder", "Sitting pretty", "Loaf", "Spooked", "Stalking", "Mid-leap", "Stretched out",
              "Window watcher", "Sploot", "Couch potato", "Front and centre"]


def preferred_poses(t):
    prefs = None
    if t.get("mane"):
        prefs = SHOWS_MANE
    elif "tail" in t:
        prefs = SHOWS_TAIL
    elif t.get("leg", 1.0) != 1.0:
        prefs = SHOWS_LEGS
    elif "ears" in t:
        prefs = SHOWS_HEAD
    elif "fur" in t or "build" in t:
        prefs = SHOWS_BODY
    return prefs


ENTRIES = [(e[0], e[1]) for e in DOMESTIC + WILD] + [("mystery", "Mystery Cat")]


def assign():
    """Give every dex entry a unique (pose, tail variant, mirror), favouring poses that show its breed hint."""
    names = [n for n, _ in POSES]
    combos = [(p, v, m) for v in range(4) for m in (False, True) for p in range(len(POSES))]
    used = set()
    result = {}
    pose_count = {i: 0 for i in range(len(POSES))}
    # constrained entries first, spreading them over their preferred poses
    order = sorted(range(len(ENTRIES)), key=lambda i: (preferred_poses(traits_for(ENTRIES[i][0])) is None, i))
    for i in order:
        eid = ENTRIES[i][0]
        prefs = preferred_poses(traits_for(eid))
        allowed = [names.index(n) for n in prefs] if prefs else list(range(len(POSES)))
        best = None
        for c in combos:
            if c in used or c[0] not in allowed:
                continue
            key = (pose_count[c[0]], c[1], c[2], (c[0] - i) % len(POSES))
            if best is None or key < best[0]:
                best = (key, c)
        c = best[1]
        used.add(c)
        pose_count[c[0]] += 1
        result[eid] = c
    return result


def build(eid, combo):
    global T
    T = traits_for(eid)
    p, v, mirror = combo
    name, fn = POSES[p]
    parts = fn(v)
    return name, parts, mirror


# =============================================================== preview helpers
def to_svg(parts, color="#050506"):
    return "".join(f'<path d="{d}" fill="{color}"/>' for _, d, _, _ in parts)


def bounds_of(parts):
    return (min(p[3][0] for p in parts), min(p[3][1] for p in parts), max(p[3][2] for p in parts), max(p[3][3] for p in parts))


def tile_svg(x, y, cell, label, parts, mirror, tint="#FFB547"):  # noqa: C901
    x0, y0, x1, y1 = bounds_of(parts)
    inner = cell - 22
    sc = min(inner / (x1 - x0), inner / (y1 - y0))
    w, h = (x1 - x0) * sc, (y1 - y0) * sc
    tx = 5 + (inner - w) / 2 - x0 * sc
    ty = 5 + (inner - h) / 2 - y0 * sc
    m = f"translate({5 + inner / 2 + 0:.2f},0) scale(-1,1) translate({-(5 + inner / 2):.2f},0)" if mirror else ""
    gid = f"g{abs(hash((x, y))) % 100000}"
    return (f'<g transform="translate({x + 6},{y + 4})">'
            f'<defs><radialGradient id="{gid}" cx="50%" cy="55%" r="60%"><stop offset="0" stop-color="{tint}" stop-opacity="0.22"/>'
            f'<stop offset="1" stop-color="{tint}" stop-opacity="0.03"/></radialGradient></defs>'
            f'<rect width="{cell - 12}" height="{cell - 12}" rx="12" fill="#17171B"/><rect width="{cell - 12}" height="{cell - 12}" rx="12" fill="url(#{gid})"/>'
            f'<g transform="{m}"><g transform="translate({tx:.2f},{ty:.2f}) scale({sc:.4f})">{to_svg(parts)}</g></g>'
            f'<text x="{(cell - 12) / 2}" y="{cell - 3}" font-size="8" fill="#8E8A84" text-anchor="middle" font-family="sans-serif">{label}</text></g>')


def render_sheet(tiles, cols, cell, path):
    import cairosvg
    rows = math.ceil(len(tiles) / cols)
    body_svg = "".join(tile_svg((i % cols) * cell, (i // cols) * cell, cell, *t) for i, t in enumerate(tiles))
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{cols * cell * 2}" height="{rows * cell * 2}" '
           f'viewBox="0 0 {cols * cell} {rows * cell}"><rect width="100%" height="100%" fill="#0A0A0C"/>{body_svg}</svg>')
    cairosvg.svg2png(bytestring=svg.encode(), write_to=path)


def test_sheet(path="/home/claude/cats_test.png"):
    global T
    tiles = []
    variants = [("plain", {}), ("big ears", {"ears": "big", "build": 0.85, "leg": 1.12}), ("fold+stocky", {"ears": "fold", "build": 1.15}),
                ("lion", {"ears": "round", "mane": True, "build": 1.1, "tail": "normal"}), ("fluffy+tuft", {"ears": "tuft", "fur": 1.6, "tail": "fluffy"}),
                ("manx/curl", {"ears": "curl", "tail": "none"}), ("bob pom", {"tail": "pom"}), ("munchkin", {"leg": 0.55})]
    for name, fn in POSES:
        for j, (vname, tr) in enumerate(variants[:4]):
            T = dict(tr)
            tiles.append((f"{name[:14]} {vname}", fn(j), False))
    render_sheet(tiles, 8, 110, path)


def full_sheet():
    combos = assign()
    tiles = []
    for i, (eid, label) in enumerate(ENTRIES):
        name, parts, mirror = build(eid, combos[eid])
        tiles.append((f"#{i + 1:03d} {label}"[:22], parts, mirror, "#6FE0B4" if i >= len(DOMESTIC) else "#FFB547"))
    render_sheet(tiles, 12, 110, OUT_PNG)


def kotlin():
    combos = assign()
    rows = []
    for eid, _ in ENTRIES:
        name, parts, mirror = build(eid, combos[eid])
        b = bounds_of(parts)
        ps = ", ".join(f'P("{d}"{", true" if k.startswith("p") else ""})' for k, d, _, _ in parts)
        rows.append(f'        m["{eid}"] = S("{name}", listOf({ps}), floatArrayOf({b[0]:.2f}f, {b[1]:.2f}f, {b[2]:.2f}f, {b[3]:.2f}f), {str(mirror).lower()})')
    chunks = [rows[i:i + 12] for i in range(0, len(rows), 12)]
    funs = "\n".join(f"    private fun c{i}(m: HashMap<String, S>) {{\n" + "\n".join(c) + "\n    }" for i, c in enumerate(chunks))
    calls = " ".join(f"c{i}(m);" for i in range(len(chunks)))
    src = f'''// GENERATED by tools/cats.py — do not edit by hand.
package com.gattodex.app.ui

/** One filled silhouette piece (SVG path data). [prop] = scenery such as a box or ledge. */
class P(val d: String, val prop: Boolean = false)

/** A locked-slot silhouette: pose name, pieces, bounds (minX, minY, maxX, maxY), mirrored? */
class S(val pose: String, val parts: List<P>, val bounds: FloatArray, val mirror: Boolean)

object Silhouettes {{
    private val all: Map<String, S> by lazy {{ HashMap<String, S>(128).also {{ m -> {calls} }} }}

    fun get(id: String): S = all[id] ?: all.getValue("mystery")

{funs}
}}
'''
    with open(OUT_KT, "w") as fh:
        fh.write(src)


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "test":
        test_sheet()
    else:
        full_sheet()
        kotlin()
        print("wrote", OUT_KT, "and", OUT_PNG)
