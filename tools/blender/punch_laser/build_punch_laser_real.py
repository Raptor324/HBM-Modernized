"""PL-5000 originalgetreu - Kombi-Stanz-Laser-Maschine nach dem Foto (realistische Proportionen und Lackierung).

Aufruf:  G:\\blender.exe --background --factory-startup --python build_punch_laser_real.py
Erzeugt neben diesem Skript: punch_laser_real.blend/.obj/.mtl/.png und preview_real_*.png

Anders als die HBM-Version (build_punch_laser.py): kein Pixelkorn, kein Sockel, 32 px je Block, glatter Lack.
Vorbild, Erkennungsmerkmale:
  - weisser geschlossener O-Rahmen, Oberteil mit abgeschraegter Front, blaues Schriftband laengs am Oberteil
  - blauer Sockelstreifen unten am Rahmen und an den Schraenken
  - Werkzeugkopf vorn unter dem Oberteil, grau, schraege Abdeckung
  - sehr breiter flacher Tisch (Buerstenflaeche hellgrau) mit Fluegeln links und rechts, blaue Tischkante
  - blaue Koordinatenfuehrung mit Spannpratzen an der Tischvorderkante
  - Schaltschrank hinten rechts, Werkzeugmagazin hinten links
  - freistehendes Bedienpult vorn rechts auf schlanker weisser Saeule mit Bildschirm
Komplette Anlage: Belader mit Sauggreifer links, Entladung mit Greifarm und Scherenhubtisch rechts,
Schrottkisten vorn. Grundflaeche 15 x 5, Hoehe ~4.2. 1 Block ~ 0,75 m. Front = +Z.
Gruppen: Body, Carriage, Clamps, Sheet, Ram, Laser, Glow, Loader, Unloader.
"""
import math
import os
import random
import sys

import bpy
import bmesh

HERE = os.path.dirname(os.path.abspath(__file__))
NAME = 'punch_laser_real'
PX = 32
ATLAS_W = 1024

RAM_AXIS = (-0.25, 0.25)
LOADER_X = -5.55      # Sauggreifer auf dem linken Laufbalken (faehrt in X, Mast in Y)
UNLOADER_X = 5.75     # Greifarm auf dem rechten Laufbalken
LASER_AXIS = (0.35, 0.3)


def cl(v): return max(0, min(255, int(round(v))))
def sh(c, f): return tuple(cl(x * f) for x in c[:3])
def add(c, d): return tuple(cl(x + d) for x in c[:3])


WHITE = (228, 230, 230)
LGREY = (192, 196, 200)
GREY = (146, 150, 156)
DGREY = (62, 64, 68)
BLUE = (20, 66, 140)
BLACK = (30, 30, 32)
CHROME = (180, 184, 190)


def clean(base, doors=0, vseams=0):
    """Glatter Industrielack: kaum Rauschen, angedeutete Fase (Kante dunkler, Oberkante heller),
    optional Tuerfugen (doors = Anzahl Tueren) oder senkrechte Blechfugen alle vseams px."""
    def f(isl, x, y, rng):
        w, h = isl.w, isl.h
        n = rng.randint(-1, 1)
        if isl.kind == 'mantle':
            k = 0.78 + 0.26 * math.sin(math.pi * (x + 0.5) / w)
            return add(sh(base, k), n)
        if isl.kind == 'cap':
            cx, cy = (w - 1) / 2, (h - 1) / 2
            if (x - cx) ** 2 + (y - cy) ** 2 > (w / 2 - 1) ** 2:
                return sh(base, 0.85)
            return add(sh(base, 0.95), n)
        if x == 0 or y == 0 or x == w - 1 or y == h - 1:
            return sh(base, 0.86)
        if isl.kind == 'side' and y == 1:
            return add(base, 6)
        shade = 1.0 - (0.05 * y / h if isl.kind == 'side' else 0)
        if doors and isl.kind == 'side' and w > 40:
            dw = w / doors
            if int(x % dw) == 0 and x > 2:
                return sh(base, 0.72)
            if int(x % dw) in (int(dw) - 6, int(dw) - 5) and h * 0.42 < y < h * 0.58:
                return GREY
        if vseams and isl.kind == 'side' and x % vseams == 0:
            return sh(base, 0.8)
        return add(sh(base, shade), n)
    return f


def table(isl, x, y, rng):
    """Buerstentisch von oben: hellgrau, feine Buerstenreihen, Segmentfugen."""
    if isl.kind != 'top':
        return clean(BLUE)(isl, x, y, rng)
    w, h = isl.w, isl.h
    if x < 2 or y < 2 or x >= w - 2 or y >= h - 2:
        return BLUE
    if x % 32 == 0: return (150, 154, 158)
    if y % 4 == 2 and (x + (y // 4) % 2 * 2) % 4 == 0:
        return (164, 168, 172)
    return add((200, 203, 206), rng.randint(-1, 1))


def sheet(isl, x, y, rng):
    """Blechtafel: glanzgrau, Stanzloecher links, Laserkontur rechts."""
    c = (176, 180, 186)
    if isl.kind != 'top':
        return sh(c, 0.8)
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.82)
    if 6 <= x < w * 0.4 and 6 <= y < h - 6:
        if (x - 6) % 9 in (2, 3, 4) and (y - 6) % 9 in (2, 3, 4): return (40, 40, 44)
    x0, x1, y0, y1 = int(w * 0.5), w - 10, 8, h - 10
    if (x in (x0, x1) and y0 <= y <= y1) or (y in (y0, y1) and x0 <= x <= x1): return (50, 48, 46)
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, min(x1 - x0, y1 - y0) / 4
    if abs(math.hypot(x - cx, y - cy) - r) < 0.6: return (50, 48, 46)
    k = 1.0 + 0.06 * math.sin((x + y) * 0.05)
    return add(sh(c, k), rng.randint(-1, 1))


def screen(isl, x, y, rng):
    """Bedienpult-Front: Touchscreen mit Oberflaeche, Tasten rechts."""
    w, h = isl.w, isl.h
    if isl.kind != 'side' or w < 12:
        return clean(LGREY)(isl, x, y, rng)
    if x < 2 or y < 2 or x >= w - 2 or y >= h - 2: return sh(LGREY, 0.9)
    if x < w * 0.74:
        if x < 4 or y < 4 or y >= h - 4: return (24, 26, 30)
        if y < 7: return (30, 80, 150)
        if y < h * 0.5 and 6 <= x < w * 0.35: return (220, 226, 232) if (y // 3) % 2 else (190, 200, 210)
        if y >= h * 0.5 and (x // 6 + y // 5) % 2 == 0: return (60, 110, 170)
        return (40, 48, 60)
    if (x - int(w * 0.74)) % 5 in (2, 3) and y % 5 in (2, 3): return (70, 72, 78)
    if int(w * 0.8) <= x <= int(w * 0.92) and h - 9 <= y <= h - 5: return (210, 30, 26)
    return LGREY


def keys(isl, x, y, rng):
    if isl.kind != 'top': return clean(LGREY)(isl, x, y, rng)
    if x < 2 or y < 2 or x >= isl.w - 2 or y >= isl.h - 2: return LGREY
    return (60, 62, 68) if (x % 3 != 0 and y % 3 != 0) else (110, 112, 118)


def bellows(isl, x, y, rng):
    """Faltenbalg: schwarz mit hellen Falten."""
    if isl.kind == 'top' or isl.kind == 'side':
        return (70, 70, 74) if x % 4 == 0 else BLACK
    return BLACK


def glow(isl, x, y, rng):
    return (255, 236, 180)


def lamp(col):
    def f(isl, x, y, rng):
        return sh(col, 0.85 + 0.2 * math.sin(math.pi * (x + 0.5) / max(1, isl.w)))
    return f


FONT5x7 = {
    'P': ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."],
    'L': ["X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"],
    '-': [".....", ".....", ".....", ".XXX.", ".....", ".....", "....."],
    '5': ["XXXXX", "X....", "XXXX.", "....X", "....X", "X...X", ".XXX."],
    '0': [".XXX.", "X...X", "X..XX", "X.X.X", "XX..X", "X...X", ".XXX."],
    'N': ["X...X", "XX..X", "X.X.X", "X..XX", "X...X", "X...X", "X...X"],
    '2': [".XXX.", "X...X", "....X", "...X.", "..X..", ".X...", "XXXXX"],
    'C': [".XXXX", "X....", "X....", "X....", "X....", "X....", ".XXXX"],
    'O': [".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."],
}


def label(text, base, ink, scale=2):
    def f(isl, x, y, rng):
        tw = (len(text) * 6 - 1) * scale
        ox, oy = int(isl.w * 0.42) - tw // 2, (isl.h - 7 * scale) // 2
        cx, cy = (x - ox) // scale, (y - oy) // scale
        if isl.kind == 'side' and 0 <= cy < 7 and 0 <= x - ox < tw and cx % 6 != 5:
            if FONT5x7[text[cx // 6]][cy][cx % 6] == 'X': return ink
        return base(isl, x, y, rng)
    return f


def wood(isl, x, y, rng):
    """Europalette: Bretter, dunkle Fugen."""
    c = (176, 140, 96)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.7)
    if isl.kind == 'top' and y % 10 == 9: return sh(c, 0.6)
    if isl.kind == 'side' and x % 16 in (6, 7, 8, 9): return sh(c, 0.55)
    return add(sh(c, 0.95 + 0.05 * math.sin(x * 0.7 + y * 0.1)), rng.randint(-3, 3))


def stack(isl, x, y, rng):
    """Blechstapel: Seiten mit feinen Lagen, oben glatte Tafel."""
    c = (178, 182, 188)
    if isl.kind == 'side':
        if x == 0 or x == isl.w - 1: return sh(c, 0.8)
        return sh(c, 0.72) if y % 3 == 0 else add(c, rng.randint(-2, 2))
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.8)
    return add(sh(c, 1.0 + 0.05 * math.sin((x + y) * 0.04)), rng.randint(-1, 1))


def parts(isl, x, y, rng):
    """Gestapelte Fertigteile: Lagen mit Fugen, oben Teilekonturen und Loecher."""
    c = (170, 174, 180)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.7)
    if isl.kind == 'side':
        return sh(c, 0.7) if y % 4 == 0 else add(c, rng.randint(-2, 2))
    if x % 14 == 0 or y % 12 == 0: return sh(c, 0.62)
    if (x % 14 - 7) ** 2 + (y % 12 - 6) ** 2 < 5: return (60, 60, 64)
    return add(c, rng.randint(-2, 2))


def bin_top(isl, x, y, rng):
    """Schrottkiste von oben: blauer Rand, Stanzbutzen innen."""
    w, h = isl.w, isl.h
    if x < 3 or y < 3 or x >= w - 3 or y >= h - 3:
        return sh(BLUE, 0.8) if (x in (0, w - 1) or y in (0, h - 1)) else BLUE
    if rng.random() < 0.2: return (186, 190, 196) if rng.random() > 0.4 else (130, 134, 140)
    return (36, 38, 44)


def chain(isl, x, y, rng):
    """Energiekette: schwarze Glieder mit Laschen."""
    if x == 0 or x == isl.w - 1 or y == 0 or y == isl.h - 1: return (18, 18, 20)
    if isl.kind == 'side' and x % 8 == 0: return (16, 16, 18)
    if isl.kind == 'side' and x % 8 == 4 and y == isl.h // 2: return (110, 112, 118)
    return add(BLACK, rng.randint(-2, 2))


PAINTERS = {
    'white': clean(WHITE), 'white_d': clean(WHITE, doors=2), 'white_s': clean(WHITE, vseams=48),
    'lgrey': clean(LGREY), 'grey': clean(GREY), 'dgrey': clean(DGREY), 'blue': clean(BLUE), 'black': clean(BLACK),
    'chrome': clean(CHROME), 'steel': clean(GREY),
    'table': table, 'sheet': sheet, 'screen': screen, 'keys': keys, 'bellows': bellows, 'glow': glow,
    'wood': wood, 'stack': stack, 'parts': parts, 'bin_top': bin_top, 'chain': chain,
    'band': label('PL-5000', clean(BLUE), (236, 238, 240)),
    'n2': clean((38, 98, 62)), 'co2': clean((118, 122, 128)),
    'sign_n2': label('N2', clean(WHITE), BLACK, scale=1), 'sign_co2': label('CO2', clean(WHITE), BLACK, scale=1),
    'hose': clean((24, 24, 26)),
    'lamp_g': lamp((60, 200, 80)), 'lamp_o': lamp((236, 150, 30)),
}

# ───────────────────────────── Geometrie ─────────────────────────────

class Island:
    def __init__(self, mat, w, h, kind, seed):
        self.mat, self.kind, self.seed = mat, kind, seed
        self.w, self.h = max(1, int(round(w))), max(1, int(round(h)))
        self.x = self.y = 0


def rotator(rot):
    """rot = (Achse 'x'|'y'|'z', Grad, Drehpunkt (x,y,z)) -> Funktion auf Punkte."""
    if not rot:
        return lambda p: p
    ax, deg, piv = rot
    a = math.radians(deg)
    ca, sa = math.cos(a), math.sin(a)

    def T(p):
        x, y, z = p[0] - piv[0], p[1] - piv[1], p[2] - piv[2]
        if ax == 'x': y, z = y * ca - z * sa, y * sa + z * ca
        elif ax == 'y': z, x = z * ca - x * sa, z * sa + x * ca
        else: x, y = x * ca - y * sa, x * sa + y * ca
        return (x + piv[0], y + piv[1], z + piv[2])
    return T


class Model:
    def __init__(self):
        self.parts = {}
        self.islands = []
        self.hidden = {}

    def isl(self, mat, w, h, kind):
        i = Island(mat, w, h, kind, len(self.islands) + 1)
        self.islands.append(i)
        return i

    def face(self, part, verts, uv, isl, hint):
        self.parts.setdefault(part, []).append((verts, uv, isl, hint))

    def quad(self, part, verts, size, mat, kind, hint):
        i = self.isl(mat, size[0], size[1], kind)
        self.face(part, verts, [(0, 0), (i.w, 0), (i.w, i.h), (0, i.h)], i, hint)

    def hidden_isl(self, mat):
        if mat not in self.hidden:
            self.hidden[mat] = self.isl(mat, 4, 4, 'hidden')
        return self.hidden[mat]

    def box(self, part, x0, y0, z0, x1, y1, z1, mat, top=None, bottom=None, faces=None, rot=None, show_bottom=False):
        f = dict(faces or {})
        X, Y, Z = (x1 - x0) * PX, (y1 - y0) * PX, (z1 - z0) * PX
        T = rotator(rot)
        c = T(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2))
        P = lambda x, y, z: T((x, y, z))
        self.quad(part, [P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1)], (X, Y), f.get('+z', mat), 'side', c)
        self.quad(part, [P(x1, y0, z0), P(x0, y0, z0), P(x0, y1, z0), P(x1, y1, z0)], (X, Y), f.get('-z', mat), 'side', c)
        self.quad(part, [P(x1, y0, z1), P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1)], (Z, Y), f.get('+x', mat), 'side', c)
        self.quad(part, [P(x0, y0, z0), P(x0, y0, z1), P(x0, y1, z1), P(x0, y1, z0)], (Z, Y), f.get('-x', mat), 'side', c)
        self.quad(part, [P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0), P(x0, y1, z0)], (X, Z), top or mat, 'top', c)
        bv = [P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1), P(x0, y0, z1)]
        if show_bottom or rot:
            self.quad(part, bv, (X, Z), bottom or mat, 'bottom', c)
        else:
            hi = self.hidden_isl(bottom or mat)
            self.face(part, bv, [(0, 0), (4, 0), (4, 4), (0, 4)], hi, c)

    def prism(self, part, profile, axis, t0, t1, mat, caps=None, sides=None):
        """Gerades Prisma: konvexes Profil (Liste von 2D-Punkten) entlang einer Achse extrudiert.
        axis 'x': Profil = (z, y); axis 'z': Profil = (x, y). caps = Material der Stirnflaechen,
        sides = {Kantenindex: Material}."""
        def P(a, b, t):
            return (t, b, a) if axis == 'x' else (a, b, t)
        n = len(profile)
        ca = sum(p[0] for p in profile) / n
        cb = sum(p[1] for p in profile) / n
        hint = P(ca, cb, (t0 + t1) / 2)
        L = abs(t1 - t0) * PX
        for i in range(n):
            a0, b0 = profile[i]
            a1, b1 = profile[(i + 1) % n]
            e = math.hypot(a1 - a0, b1 - b0) * PX
            verts = [P(a0, b0, t0), P(a1, b1, t0), P(a1, b1, t1), P(a0, b0, t1)]
            m = (sides or {}).get(i, mat)
            kind = 'top' if abs(b1 - b0) < 1e-6 and b0 >= cb else 'side'
            i_ = self.isl(m, e, L, kind)
            self.face(part, verts, [(0, 0), (i_.w, 0), (i_.w, i_.h), (0, i_.h)], i_, hint)
        amin, amax = min(p[0] for p in profile), max(p[0] for p in profile)
        bmin, bmax = min(p[1] for p in profile), max(p[1] for p in profile)
        cm = caps if isinstance(caps, tuple) else (caps, caps)
        for t, cmat in ((t0, cm[0]), (t1, cm[1])):
            ci = self.isl(cmat or mat, (amax - amin) * PX, (bmax - bmin) * PX, 'side')
            ring = [P(a, b, t) for a, b in profile]
            uv = [((a - amin) / (amax - amin) * ci.w, (b - bmin) / (bmax - bmin) * ci.h) for a, b in profile]
            self.face(part, ring, uv, ci, hint)

    def cyl(self, part, center, radius, length, axis, mat, sides=8, cap=None, caps=True, rot=0.0):
        cx, cy, cz = center

        def P(a, t):
            u, v = math.cos(a) * radius, math.sin(a) * radius
            if axis == 'y': return (cx + u, cy + t, cz + v)
            if axis == 'x': return (cx + t, cy + u, cz + v)
            return (cx + u, cy + v, cz + t)
        h = length / 2
        ang = [rot + 2 * math.pi * i / sides for i in range(sides + 1)]
        side_w = 2 * radius * math.sin(math.pi / sides)
        i = self.isl(mat, side_w * sides * PX, length * PX, 'mantle')
        seg = i.w / sides
        for k in range(sides):
            a0, a1 = ang[k], ang[k + 1]
            self.face(part, [P(a0, -h), P(a1, -h), P(a1, h), P(a0, h)],
                      [(k * seg, 0), ((k + 1) * seg, 0), ((k + 1) * seg, i.h), (k * seg, i.h)], i, center)
        if not caps:
            return
        d = 2 * radius * PX
        for t in (h, -h):
            ring = [P(a, t) for a in ang[:-1]]
            ci = self.isl(cap or mat, d, d, 'cap')
            uv = [((math.cos(a) * 0.5 + 0.5) * ci.w, (math.sin(a) * 0.5 + 0.5) * ci.h) for a in ang[:-1]]
            self.face(part, ring, uv, ci, center)

    # ── HBM-Bauteile ──

    def ibeam_v(self, part, x, z, y0, y1, s=0.2, mat='frame', along='z'):
        """Senkrechter Doppel-T-Traeger; Flansche quer zu 'along'."""
        t = 0.045
        if along == 'z':
            self.box(part, x - s / 2, y0, z - s / 2, x + s / 2, y1, z - s / 2 + t, mat)
            self.box(part, x - s / 2, y0, z + s / 2 - t, x + s / 2, y1, z + s / 2, mat)
            self.box(part, x - 0.025, y0, z - s / 2 + t, x + 0.025, y1, z + s / 2 - t, mat)
        else:
            self.box(part, x - s / 2, y0, z - s / 2, x - s / 2 + t, y1, z + s / 2, mat)
            self.box(part, x + s / 2 - t, y0, z - s / 2, x + s / 2, y1, z + s / 2, mat)
            self.box(part, x - s / 2 + t, y0, z - 0.025, x + s / 2 - t, y1, z + 0.025, mat)

    def ibeam_h(self, part, axis, a0, a1, y, c, s=0.2, mat='frame'):
        """Liegender Doppel-T-Traeger entlang 'x' (c = z) oder 'z' (c = x)."""
        t = 0.045
        if axis == 'x':
            self.box(part, a0, y + s / 2 - t, c - s / 2, a1, y + s / 2, c + s / 2, mat)
            self.box(part, a0, y - s / 2, c - s / 2, a1, y - s / 2 + t, c + s / 2, mat)
            self.box(part, a0, y - s / 2 + t, c - 0.025, a1, y + s / 2 - t, c + 0.025, mat)
        else:
            self.box(part, c - s / 2, y + s / 2 - t, a0, c + s / 2, y + s / 2, a1, mat)
            self.box(part, c - s / 2, y - s / 2, a0, c + s / 2, y - s / 2 + t, a1, mat)
            self.box(part, c - 0.025, y - s / 2 + t, a0, c + 0.025, y + s / 2 - t, a1, mat)

    def pipe(self, part, a, b, r, mat='steel_lp', flanges=True):
        """Gerades Rohr zwischen zwei achsparallelen Punkten, mit Flanschen an beiden Enden."""
        axis = 'x' if a[0] != b[0] else ('y' if a[1] != b[1] else 'z')
        k = 'xyz'.index(axis)
        L = abs(b[k] - a[k])
        c = tuple((a[j] + b[j]) / 2 for j in range(3))
        self.cyl(part, c, r, L, axis, mat, sides=8)
        if flanges:
            d = 1 if b[k] > a[k] else -1
            for p, sgn in ((a, d), (b, -d)):
                q = list(p)
                q[k] += sgn * 0.03
                self.cyl(part, tuple(q), r * 1.55, 0.06, axis, 'steel_d', sides=8, cap='flange')

    def handwheel(self, part, center, r, axis='y'):
        self.cyl(part, center, r, 0.03, axis, 'wheel', sides=12, cap='wheel')

    def pack(self, width, pad=1):
        isl = sorted(self.islands, key=lambda i: (-i.h, -i.w))
        x = y = row = 0
        for i in isl:
            if x + i.w + pad > width:
                x, y, row = 0, y + row + pad, 0
            i.x, i.y = x, y
            x += i.w + pad
            row = max(row, i.h)
        return y + row




def build():
    m = Model()
    B = 'Body'

    # ── O-Rahmen ──
    m.box(B, -1.4, 0, -2.5, 1.4, 0.2, 0.55, 'blue')                                             # blauer Sockelstreifen
    m.box(B, -1.35, 0.2, -2.45, 1.35, 0.93, 0.5, 'white', faces={'+z': 'white_s'})              # Unterteil
    m.box(B, -1.35, 0.93, -2.45, 1.35, 2.05, -1.55, 'white')                                     # Rueckenstaender
    upper = [(-2.45, 2.0), (1.0, 2.0), (1.0, 2.5), (0.62, 2.95), (-2.45, 2.95)]
    m.prism(B, upper, 'x', -1.35, 1.35, 'white', caps='white_s')                                 # Oberteil
    for x0, x1 in ((-1.37, -1.35), (1.35, 1.37)):
        m.box(B, x0, 2.1, -2.35, x1, 2.62, 0.98, 'band')                                        # blaues Schriftband
    m.box(B, -1.355, 2.0, -2.45, 1.355, 2.04, 1.0, 'lgrey')                                      # Unterkante
    # Abdeckungen oben (Antriebe), leicht abgesetzt
    m.box(B, -1.0, 2.95, -2.2, 1.0, 3.05, -0.4, 'lgrey')
    m.box(B, -0.4, 3.05, -1.9, 0.4, 3.12, -1.2, 'grey')

    # ── Werkzeugkopf unter dem Oberteil ──
    m.box(B, -0.8, 1.48, -0.7, 0.8, 2.0, 0.85, 'lgrey')
    m.prism(B, [(0.85, 1.48), (1.05, 1.48), (1.05, 1.62), (0.85, 1.95)], 'x', -0.8, 0.8, 'grey')  # schraege Abdeckung
    m.box(B, -0.78, 1.42, -0.68, 0.78, 1.48, 0.83, 'dgrey')
    rx, rz = RAM_AXIS
    m.cyl('Ram', (rx, 1.3, rz), 0.13, 0.24, 'y', 'chrome', sides=16, cap='dgrey')
    m.cyl('Ram', (rx, 1.14, rz), 0.06, 0.08, 'y', 'dgrey', sides=12, cap='dgrey')
    lx, lz = LASER_AXIS
    m.box('Laser', lx - 0.1, 1.28, lz - 0.1, lx + 0.1, 1.42, lz + 0.1, 'dgrey')
    m.cyl('Laser', (lx, 1.18, lz), 0.05, 0.12, 'y', 'chrome', sides=12, cap='dgrey')
    m.cyl('Glow', (lx, 1.115, lz), 0.02, 0.01, 'y', 'glow', sides=8)

    # ── Tisch mit Fluegeln ──
    m.box(B, -4.45, 0.9, -1.4, 4.45, 1.08, 1.45, 'table', faces={'+z': 'blue', '-z': 'blue', '+x': 'blue', '-x': 'blue'})
    for sx in (-1, 1):
        a0, a1 = sorted((sx * 1.4, sx * 4.35))
        m.box(B, a0, 0.84, -1.3, a1, 0.9, 1.35, 'dgrey')                                        # Tischunterbau
        m.box(B, a0, 0.7, -0.15, a1, 0.86, 0.15, 'blue')                                         # Laengstraeger
        for x in (sx * 2.2, sx * 4.15):
            for z in (-1.15, 1.2):
                m.box(B, x - 0.07, 0.04, z - 0.07, x + 0.07, 0.86, z + 0.07, 'white')            # Tischbeine
                m.box(B, x - 0.12, 0, z - 0.12, x + 0.12, 0.04, z + 0.12, 'dgrey')               # Stellfuss

    # ── Koordinatenfuehrung vorn (faehrt in Z) ──
    C = 'Carriage'
    m.box(C, -3.95, 0.9, 1.45, 3.95, 1.14, 1.72, 'blue')
    m.box(C, -3.95, 0.86, 1.43, 3.95, 0.9, 1.7, 'bellows')
    m.box(C, -3.95, 1.14, 1.47, 3.95, 1.16, 1.7, 'lgrey')
    for sx in (-1, 1):
        m.box(C, sx * 4.05 - 0.12, 0.84, 1.4, sx * 4.05 + 0.12, 1.2, 1.76, 'blue')
    for x in (-0.9, 0.3, 1.5):
        m.box('Clamps', x - 0.12, 1.08, 1.25, x + 0.12, 1.2, 1.47, 'dgrey')
        m.box('Clamps', x - 0.1, 1.2, 1.3, x + 0.1, 1.24, 1.47, 'lgrey')
    m.box('Sheet', -2.6, 1.08, -1.05, 1.9, 1.095, 1.25, 'sheet')

    # ── Schaltschrank hinten rechts, Werkzeugmagazin hinten links ──
    m.box(B, 1.45, 0, -2.5, 4.45, 0.18, -1.55, 'blue')
    m.box(B, 1.5, 0.18, -2.45, 4.4, 2.2, -1.6, 'white', faces={'+z': 'white_d', '+x': 'white_s'})
    m.box(B, 4.25, 0.18, -2.45, 4.4, 2.2, -1.6, 'grey')                                          # graue Stirnseite
    m.box(B, 1.5, 2.2, -2.45, 4.4, 2.26, -1.6, 'lgrey')
    m.cyl(B, (4.1, 2.32, -1.8), 0.05, 0.12, 'y', 'lamp_o', sides=10, cap='lgrey')
    m.cyl('Glow', (4.1, 2.44, -1.8), 0.05, 0.12, 'y', 'lamp_g', sides=10, cap='lgrey')
    m.box(B, -4.45, 0, -2.5, -1.45, 0.18, -1.55, 'blue')
    m.box(B, -4.4, 0.18, -2.45, -1.5, 1.35, -1.6, 'white', faces={'+z': 'white_d'})
    m.box(B, -4.4, 1.35, -2.45, -1.5, 1.4, -1.6, 'lgrey')

    # ── Bedienpult vorn rechts ──
    m.box(B, 3.9, 0, 1.95, 4.4, 0.04, 2.4, 'dgrey')
    m.box(B, 4.08, 0.04, 2.1, 4.22, 1.15, 2.24, 'white')
    m.box(B, 3.85, 1.12, 2.0, 4.45, 1.16, 2.45, 'lgrey', top='keys')
    m.box(B, 3.85, 1.16, 2.06, 4.45, 1.85, 2.2, 'white', faces={'+z': 'screen'}, rot=('x', -12, (4.15, 1.16, 2.13)))

    # ═════════ Belader links: Portal, Laufbalken, Pfeilgehaeuse, Energiekette, Sauggreifer ═════════
    m.box(B, -7.35, 0, -2.35, -6.7, 0.06, -1.7, 'dgrey')
    m.box(B, -7.3, 0.06, -2.3, -6.75, 3.3, -1.75, 'blue', faces={'+z': 'blue'})                 # blaue Saeule hinten
    for y in (1.0, 2.0):
        m.box(B, -7.32, y, -2.32, -6.73, y + 0.04, -1.73, 'lgrey')                               # Fugen/Bleche
    m.box(B, -7.25, 0, 1.55, -6.8, 0.06, 2.05, 'dgrey')
    m.box(B, -7.18, 0.06, 1.62, -6.87, 3.3, 1.95, 'lgrey')                                        # graues Fahrbein vorn
    m.box(B, -7.3, 0.06, 1.5, -6.75, 0.35, 2.1, 'lgrey')                                          # Fahrschuh
    for x in (-7.15, -6.9):
        m.box(B, x - 0.04, 0, -2.4, x + 0.04, 0.05, 2.4, 'chrome')                               # Bodenschienen
    m.box(B, -7.32, 3.3, -2.32, -6.73, 3.55, 2.0, 'blue')                                         # Portalbalken
    m.box(B, -7.4, 3.35, -0.32, -1.35, 3.68, 0.06, 'lgrey')                                       # Laufbalken
    m.box(B, -7.4, 3.4, 0.06, -1.35, 3.46, 0.08, 'dgrey')                                         # Zahnstange
    m.box(B, -1.62, 2.55, -0.36, -1.35, 3.35, 0.1, 'lgrey')                                       # Konsole am Oberteil
    arrow = [(-7.45, 3.68), (-6.15, 3.68), (-5.75, 3.9), (-6.15, 4.12), (-7.45, 4.12)]
    m.prism(B, arrow, 'z', -0.55, 0.3, 'blue')                                                    # Pfeilgehaeuse
    cz, cy, R = -1.35, 3.62, 0.5
    for k in range(13):
        a = math.pi * k / 12
        z, y = cz + R * math.cos(a), cy + R * math.sin(a)
        m.box(B, -7.15, y - 0.07, z - 0.08, -6.9, y + 0.07, z + 0.08, 'chain', rot=('x', math.degrees(a), (-7.0, y, z)))
    # Blechstapel auf Hubtisch und Palette
    m.box(B, -6.45, 0, -1.25, -4.65, 0.28, 1.25, 'dgrey', top='lgrey')
    m.box(B, -6.4, 0.28, -1.2, -4.7, 0.42, 1.2, 'wood')
    m.box(B, -6.3, 0.42, -1.1, -4.8, 0.78, 1.1, 'stack')
    L = 'Loader'
    lx = LOADER_X
    m.box(L, lx - 0.32, 3.12, -0.5, lx + 0.32, 3.35, 0.24, 'blue')                               # Laufwagen
    m.box(L, lx - 0.08, 1.35, -0.2, lx + 0.08, 3.12, -0.04, 'lgrey')                              # Hubmast
    m.box(L, lx - 0.14, 2.7, -0.26, lx + 0.14, 3.12, 0.02, 'grey')                                # Mastfuehrung
    m.box(L, lx - 0.85, 1.22, -0.18, lx + 0.85, 1.35, -0.06, 'lgrey')                             # Saugtraverse X
    m.box(L, lx - 0.07, 1.22, -1.0, lx + 0.07, 1.35, 0.85, 'lgrey')                               # Saugtraverse Z
    for dx, z in ((-0.75, -0.12), (0.75, -0.12), (0, -0.9), (0, 0.75), (-0.4, -0.12), (0.4, -0.12)):
        m.cyl(L, (lx + dx, 1.17, z), 0.07, 0.1, 'y', 'black', sides=12, cap='black')
        m.cyl(L, (lx + dx, 1.22, z), 0.03, 0.06, 'y', 'chrome', sides=8, caps=False)

    # ═════════ Entladung rechts: Portal, Laufbalken, Greifarm, Scherenhubtisch ═════════
    m.box(B, 6.75, 0, -2.35, 7.4, 0.06, -1.7, 'dgrey')
    m.box(B, 6.8, 0.06, -2.3, 7.35, 3.3, -1.75, 'blue')
    for y in (1.0, 2.0):
        m.box(B, 6.78, y, -2.32, 7.37, y + 0.04, -1.73, 'lgrey')
    m.box(B, 6.85, 0, 1.55, 7.3, 0.06, 2.05, 'dgrey')
    m.box(B, 6.92, 0.06, 1.62, 7.23, 3.3, 1.95, 'lgrey')
    m.box(B, 6.78, 3.3, -2.32, 7.37, 3.55, 2.0, 'blue')
    m.box(B, 1.35, 3.35, -0.32, 7.45, 3.68, 0.06, 'lgrey')
    m.box(B, 1.35, 3.4, 0.06, 7.45, 3.46, 0.08, 'dgrey')
    m.box(B, 1.35, 2.55, -0.36, 1.62, 3.35, 0.1, 'lgrey')
    m.box(B, 6.6, 3.68, -0.45, 7.45, 4.0, 0.2, 'blue')                                            # Antriebsgehaeuse
    m.cyl(B, (7.0, 3.84, -0.62), 0.14, 0.34, 'z', 'dgrey', sides=12, cap='grey')                 # Motor
    # Energiekette laengs auf dem Balken
    m.box(B, 2.2, 3.68, -0.3, 5.75, 3.78, -0.08, 'chain')
    m.box(B, 2.2, 4.12, -0.3, 4.4, 4.22, -0.08, 'chain')
    for k in range(1, 8):
        a = -math.pi / 2 - math.pi * k / 8
        x, y = 2.2 + 0.22 * math.cos(a), 3.95 + 0.22 * math.sin(a)
        m.box(B, x - 0.06, y - 0.05, -0.3, x + 0.06, y + 0.05, -0.08, 'chain', rot=('z', math.degrees(a) + 90, (x, y, 0)))
    # Scherenhubtisch mit Palette und Fertigteilen
    m.box(B, 4.85, 0, -1.25, 6.6, 0.08, 1.25, 'dgrey')
    ang = math.degrees(math.atan2(0.42, 1.5))
    for z in (-1.15, 1.15):
        for s in (1, -1):
            m.box(B, 4.95, 0.25, z - 0.035, 6.5, 0.33, z + 0.035, 'blue', rot=('z', s * ang, (5.72, 0.29, z)))
        m.cyl(B, (5.72, 0.29, z), 0.05, 0.1, 'z', 'chrome', sides=10, cap='dgrey')
    m.box(B, 4.85, 0.5, -1.25, 6.6, 0.58, 1.25, 'blue', top='lgrey')
    m.box(B, 4.9, 0.58, -1.2, 6.55, 0.72, 1.2, 'wood')
    m.box(B, 5.0, 0.72, -1.1, 5.7, 1.0, -0.1, 'parts')
    m.box(B, 5.0, 0.72, 0.05, 5.7, 0.92, 1.05, 'parts')
    m.box(B, 5.85, 0.72, -1.1, 6.45, 0.86, 1.05, 'parts')
    # Greifarm (faehrt am Laufbalken, Teleskopmast, Drehkopf, Greiferfinger + Sauger)
    U = 'Unloader'
    ux = UNLOADER_X
    m.box(U, ux - 0.32, 3.12, -0.5, ux + 0.32, 3.35, 0.24, 'blue')
    m.box(U, ux - 0.12, 2.1, -0.25, ux + 0.12, 3.12, 0.01, 'lgrey')                               # Mast aussen
    m.box(U, ux - 0.08, 1.6, -0.21, ux + 0.08, 2.1, -0.03, 'chrome')                              # Mast innen
    m.cyl(U, (ux, 1.52, -0.12), 0.16, 0.16, 'y', 'dgrey', sides=16, cap='grey')                  # Drehkopf
    m.box(U, ux - 0.1, 1.36, -0.9, ux + 0.1, 1.44, 0.66, 'lgrey')                                 # Greiferbalken
    for z in (-0.82, 0.58):
        for dx in (-0.09, 0.09):
            m.box(U, ux + dx - 0.025, 1.12, z - 0.05, ux + dx + 0.025, 1.36, z + 0.05, 'dgrey')   # Greiferfinger
        m.box(U, ux - 0.13, 1.3, z - 0.07, ux + 0.13, 1.36, z + 0.07, 'grey')
    for z in (-0.4, 0.15):
        m.cyl(U, (ux, 1.31, z), 0.06, 0.1, 'y', 'black', sides=12, cap='black')

    # ═════════ Gasversorgung: Stickstoff-Buendel hinten rechts, CO2 hinten links ═════════
    def gas_rack(centers, body, shoulder, sign, hose_to):
        x0, x1 = min(centers) - 0.25, max(centers) + 0.25
        m.box(B, x0, 0, -2.45, x1, 0.08, -1.6, 'dgrey', top='grey')                              # Bodenplatte
        for x in (x0 + 0.04, x1 - 0.04):
            m.box(B, x - 0.04, 0.08, -2.42, x + 0.04, 1.85, -2.34, 'grey')                        # Pfosten
        m.box(B, x0, 1.85, -2.42, x1, 1.92, -2.34, 'grey')                                       # Querholm oben
        m.box(B, x0, 1.05, -1.8, x1, 1.1, -1.74, 'dgrey')                                        # Sicherungskette
        for x in centers:
            m.cyl(B, (x, 0.78, -2.05), 0.17, 1.4, 'y', body, sides=16, cap=shoulder)              # Flaschenkoerper
            m.cyl(B, (x, 1.55, -2.05), 0.13, 0.14, 'y', shoulder, sides=16, cap=shoulder)         # Schulter
            m.cyl(B, (x, 1.66, -2.05), 0.05, 0.08, 'y', 'chrome', sides=8, cap='chrome')          # Hals
            m.box(B, x - 0.06, 1.7, -2.11, x + 0.06, 1.78, -1.99, 'chrome')                       # Ventil
        m.cyl(B, ((x0 + x1) / 2, 1.84, -2.05), 0.035, x1 - x0 - 0.2, 'x', 'chrome', sides=8, cap='chrome')  # Sammelleitung
        rx = x1 - 0.18 if hose_to > x1 else x0 + 0.18
        m.box(B, rx - 0.08, 1.45, -1.98, rx + 0.08, 1.65, -1.86, 'dgrey')                         # Druckminderer
        m.cyl(B, (rx, 1.55, -1.83), 0.07, 0.04, 'z', 'lgrey', sides=12, cap='white')             # Manometer
        m.box(B, (x0 + x1) / 2 - 0.3, 1.1, -1.74, (x0 + x1) / 2 + 0.3, 1.38, -1.71, 'white', faces={'+z': sign})  # Schild an der Kette
        # Schlauch: am Pfosten herunter, dann am Boden zur Maschine
        m.box(B, rx - 0.025, 0.04, -1.86, rx + 0.025, 1.45, -1.81, 'hose')
        a, b = sorted((rx, hose_to))
        m.box(B, a, 0.0, -1.5, b, 0.05, -1.45, 'hose')
        m.box(B, rx - 0.025, 0.0, -1.86, rx + 0.025, 0.05, -1.45, 'hose')
    gas_rack([4.85, 5.25, 5.65, 6.05, 6.45], 'n2', 'black', 'sign_n2', 1.4)
    gas_rack([-6.45, -6.05, -5.65, -5.25], 'co2', 'grey', 'sign_co2', -1.4)

    # ═════════ Schrottkisten vorn unter dem Tisch ═════════
    for x0, x1 in ((-1.1, 0.05), (0.2, 1.35)):
        m.box(B, x0, 0, 1.85, x1, 0.55, 2.45, 'blue', top='bin_top')
        m.box(B, x0 - 0.03, 0.52, 1.82, x1 + 0.03, 0.57, 2.48, 'blue', top='bin_top')
    return m

# ───────────────────────────── Blender-Aufbau ─────────────────────────────


def to_blender(p):
    """Modell (Y oben, Front +Z) -> Blender (Z oben, Front -Y)."""
    return (p[0], -p[2], p[1])


def normal(v):
    (ax, ay, az), (bx, by, bz), (cx, cy, cz) = v[0], v[1], v[2]
    ux, uy, uz, wx, wy, wz = bx - ax, by - ay, bz - az, cx - ax, cy - ay, cz - az
    return (uy * wz - uz * wy, uz * wx - ux * wz, ux * wy - uy * wx)


def paint_atlas(model, width, height):
    import numpy as np
    img = np.zeros((height, width, 4), dtype=np.float32)
    for i in model.islands:
        rng = random.Random(i.seed * 7919)
        fn = PAINTERS.get(i.mat)
        if fn is None:
            print('!! kein Maler fuer', i.mat)
            fn = PAINTERS['steel']
        for y in range(i.h):
            for x in range(i.w):
                c = fn(i, x, y, rng)
                a = c[3] / 255 if len(c) == 4 else 1.0
                img[i.y + y, i.x + x] = (c[0] / 255, c[1] / 255, c[2] / 255, a)
    return img


def make_material(name, img, emissive=False):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get('Principled BSDF')
    tex = nt.nodes.new('ShaderNodeTexImage')
    tex.image = img
    tex.interpolation = 'Closest'
    nt.links.new(tex.outputs['Color'], bsdf.inputs['Base Color'])
    nt.links.new(tex.outputs['Alpha'], bsdf.inputs['Alpha'])
    bsdf.inputs['Roughness'].default_value = 0.85
    if 'Specular IOR Level' in bsdf.inputs:
        bsdf.inputs['Specular IOR Level'].default_value = 0.15
    if emissive:
        nt.links.new(tex.outputs['Color'], bsdf.inputs['Emission Color'])
        bsdf.inputs['Emission Strength'].default_value = 3.0
    if hasattr(mat, 'surface_render_method'):
        mat.surface_render_method = 'DITHERED'
    if hasattr(mat, 'blend_method'):
        try:
            mat.blend_method = 'CLIP'
        except Exception:
            pass
    return mat


def main():
    model = build()
    height = model.pack(ATLAS_W)
    height += (-height) % 4
    W, H = ATLAS_W, height
    print('Atlas %dx%d, %d Inseln' % (W, H, len(model.islands)))

    import numpy as np
    arr = paint_atlas(model, W, H)
    png = os.path.join(HERE, NAME + '.png')
    img = bpy.data.images.new(NAME, W, H, alpha=True)
    img.pixels.foreach_set(np.flipud(arr).ravel())
    img.filepath_raw = png
    img.file_format = 'PNG'
    img.save()

    bpy.ops.wm.read_factory_settings(use_empty=True)
    img = bpy.data.images.load(png)
    img.name = NAME
    mat = make_material('default', img)
    glow_mat = make_material('glow', img, emissive=True)

    col = bpy.data.collections.new(NAME)
    bpy.context.scene.collection.children.link(col)
    objs = []
    for part, faces in model.parts.items():
        me = bpy.data.meshes.new(part)
        bm = bmesh.new()
        uvl = bm.loops.layers.uv.new('UVMap')
        for verts, uv, isl, hint in faces:
            n = normal(verts)
            mid = [sum(v[k] for v in verts) / len(verts) for k in range(3)]
            if sum(n[k] * (mid[k] - hint[k]) for k in range(3)) < 0:
                verts, uv = verts[::-1], uv[::-1]
            bv = [bm.verts.new(to_blender(v)) for v in verts]
            f = bm.faces.new(bv)
            for loop, (u, v) in zip(f.loops, uv):
                loop[uvl].uv = ((isl.x + u) / W, 1.0 - (isl.y + isl.h - v) / H)
        bm.to_mesh(me)
        bm.free()
        ob = bpy.data.objects.new(part, me)
        me.materials.append(glow_mat if part == 'Glow' else mat)
        col.objects.link(ob)
        objs.append(ob)
        print('%-9s %5d Flaechen' % (part, len(me.polygons)))

    tris = sum(sum(len(p.vertices) - 2 for p in o.data.polygons) for o in objs)
    print('Dreiecke gesamt:', tris)

    for o in objs:
        o.select_set(True)
    bpy.ops.wm.obj_export(filepath=os.path.join(HERE, NAME + '.obj'), export_selected_objects=True,
                          forward_axis='NEGATIVE_Z', up_axis='Y', export_materials=True, export_normals=True,
                          export_uv=True, export_triangulated_mesh=False, path_mode='RELATIVE')

    setup_render()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(HERE, NAME + '.blend'))
    if '--no-render' not in sys.argv:
        render_views()
        render_compare()




def setup_render():
    scn = bpy.context.scene
    scn.render.engine = 'BLENDER_WORKBENCH'
    sh_ = scn.display.shading
    sh_.light = 'STUDIO'
    sh_.color_type = 'TEXTURE'
    sh_.show_shadows = True
    scn.display.shadow_shift = 0.1
    scn.render.resolution_x = 2200
    scn.render.resolution_y = 1100
    world = bpy.data.worlds.new('World')
    scn.world = world
    world.color = (0.85, 0.86, 0.88)
    scn.view_settings.view_transform = 'Standard'
    scn.view_settings.exposure = 0.45
    bpy.ops.mesh.primitive_plane_add(size=60, location=(0, 0, -0.001))
    bpy.context.object.name = 'Boden'
    gm = bpy.data.materials.new('boden')
    gm.diffuse_color = (0.78, 0.79, 0.8, 1)
    bpy.context.object.data.materials.append(gm)
    cam_data = bpy.data.cameras.new('Kamera')
    cam_data.type = 'ORTHO'
    cam_data.ortho_scale = 18.5
    cam = bpy.data.objects.new('Kamera', cam_data)
    scn.collection.objects.link(cam)
    scn.camera = cam


def aim(cam, loc, target):
    import mathutils
    cam.location = loc
    d = mathutils.Vector(target) - mathutils.Vector(loc)
    cam.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()


def render_views():
    scn = bpy.context.scene
    cam = scn.camera
    tgt = (0, 0, 1.9)
    # 'photo' = Blickwinkel des Vorbildfotos: von vorn links, leicht erhoeht
    for name, loc in (('photo', (-8, -15, 5.5)), ('front', (10, -14, 9)), ('back', (-10, 14, 9)), ('top', (3, -9, 14))):
        aim(cam, loc, tgt)
        scn.render.filepath = os.path.join(HERE, 'preview_real_%s.png' % name)
        bpy.ops.render.render(write_still=True)


def render_compare():
    pass


if __name__ == '__main__':
    main()
