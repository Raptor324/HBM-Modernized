"""CNC-Stanz-Laser-Zentrum (PL-5000) - Blender-Baukasten im HBM-Stil.

Aufruf:  G:\\blender.exe --background --python build_punch_laser.py
Erzeugt neben diesem Skript:
  punch_laser.blend   - bearbeitbare Szene (ein Objekt je Gruppe, Material "default" mit Pixel-Atlas)
  punch_laser.obj/.mtl, punch_laser.png  - Export fuer den Mod (1 Einheit = 1 Block, Y oben, Ursprung = Mitte unten)
  preview_front.png / preview_back.png    - Vorschau-Renders

Vorbild: Kombi-Stanz-Laser-Maschine mit O-Rahmen. Erkennungsmerkmale: geschlossener Maschinenrahmen mit Oberarm
und Kopfeinheit (Stanzstoessel + Laserkopf), grosser dunkler Buerstentisch, quer verfahrende Koordinatenfuehrung mit
Blechklammern und Werkzeugkassetten, Laserquelle + Strahlfuehrungsrohr, Schaltschrank mit Signalsaeule,
Schrottbehaelter, Lichtschranken-Pfosten. Akzentfarbe: Stahlblau.

Grundflaeche 7 x 5 (Breite X x Tiefe Z), Hoehe 3. Front = +Z (Bedienseite).
Gruppen: Body (statisch), Carriage (faehrt in Z), Clamps + Sheet (fahren mit Carriage, zusaetzlich in X),
Ram (Stanzstoessel, faehrt in Y), Laser (Laserkopf), Glow (leuchtet, FULL_BRIGHT).
"""
import math
import os
import random
import sys

import bpy
import bmesh

HERE = os.path.dirname(os.path.abspath(__file__))
NAME = 'punch_laser'
PX = 16            # Pixel je Block
ATLAS_W = 256

# Drehpunkte / Bewegungsachsen fuer den Renderer
RAM_AXIS = (-0.30, 0.10)      # (x, z) der Stoesselachse
LASER_AXIS = (0.42, 0.12)

# ───────────────────────────── Malerei (HBM-Pixelstil) ─────────────────────────────


def cl(v): return max(0, min(255, int(round(v))))
def sh(c, f): return tuple(cl(x * f) for x in c[:3])
def add(c, d): return tuple(cl(x + d) for x in c[:3])


def hbm(base, panels=True, rivets=False):
    """Koerniges Pixelrauschen, 1-px-Kontur, eingelassenes Paneel auf grossen Flaechen, Zylinder mit eingemaltem
    Licht (senkrechte Baender). Abgeleitet von Beyond tools/machinegen/pool_core._hbm."""
    def f(isl, x, y, rng):
        w, h = isl.w, isl.h
        g = rng.randint(-4, 4)
        if isl.kind == 'mantle':
            k = 0.70 + 0.42 * math.sin(math.pi * (x + 0.5) / w)
            if y == 0 or y == h - 1:
                return sh(base, 0.6)
            return add(sh(base, k), g)
        if isl.kind == 'cap':
            cx, cy = (w - 1) / 2, (h - 1) / 2
            if (x - cx) ** 2 + (y - cy) ** 2 > (w / 2 - 1.2) ** 2:
                return sh(base, 0.62)
            return add(sh(base, 0.92), g)
        if x == 0 or y == 0 or x == w - 1 or y == h - 1:
            return sh(base, 0.62)
        if isl.kind == 'side' and y == 1:
            return add(base, 12 + g)                       # Lichtkante oben
        if rivets and w >= 24 and (y == 2 or y == h - 3) and x % 4 == 2:
            return add(base, 30)
        if rivets and w >= 24 and (y == 3 or y == h - 2) and x % 4 == 3:
            return sh(base, 0.7)
        if panels and w >= 12 and h >= 12:
            ins = 3 if not rivets else 5
            d = min(x, y, w - 1 - x, h - 1 - y)
            if d == ins:
                return sh(base, 0.72)
            if d == ins + 1:
                return add(base, 14) if (x == ins + 1 or y == ins + 1) else sh(base, 0.86)
            if d > ins + 1:
                return add(base, 5 + g)
        return add(base, g)
    return f


STEEL_L = (140, 142, 146)
STEEL = (118, 120, 124)
STEEL_D = (86, 88, 92)
FRAME = (66, 68, 74)
BLUE = (58, 84, 124)
PLINTH = (72, 66, 62)
CHROME = (178, 180, 186)
YELLOW = (226, 168, 22)


def deck(isl, x, y, rng):
    """Dunkler Stahlboden (Sockeloberseite): Platten mit Fugen."""
    c = (84, 84, 88)
    g = rng.randint(-4, 4)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.62)
    lx, ly = x % 16, y % 16
    if lx == 15 or ly == 15: return sh(c, 0.66)
    if lx == 0 or ly == 0: return add(c, 10)
    if (lx, ly) in ((2, 2), (13, 2), (2, 13), (13, 13)): return add(c, 22)
    return add(c, g)


def frame(isl, x, y, rng):
    """Doppel-T-Traeger: dunkle Mittelrille laengs."""
    c = FRAME
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.62)
    if isl.kind == 'side':
        if isl.w >= isl.h and y == isl.h // 2: return sh(c, 0.7)
        if isl.h > isl.w and x == isl.w // 2: return sh(c, 0.7)
    return add(c, rng.randint(-4, 4))


def brush(isl, x, y, rng):
    """Buerstentisch: fast schwarz, versetzte Buerstenpunkte, heller Rahmen, Querfugen alle 16 px."""
    c = (40, 40, 44)
    if isl.kind != 'top':
        return frame(isl, x, y, rng)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (96, 98, 104)
    if x == 1 or y == 1 or x == isl.w - 2 or y == isl.h - 2: return (60, 62, 66)
    if x % 16 == 0: return (28, 28, 30)
    if y % 3 == 1 and (x + (y // 3) % 2 * 2) % 4 == 0: return (72, 72, 78) if rng.random() > 0.2 else (58, 58, 62)
    return add(c, rng.randint(-3, 3))


def sheet(isl, x, y, rng):
    """Blechtafel: helles Blech, links Stanzlochfeld, rechts ausgelaserte Kontur; Schnittkante dunkler."""
    c = (170, 172, 176)
    if isl.kind != 'top':
        return sh(c, 0.75)
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.7)
    # Lochfeld (2x2-Loecher im 5-px-Raster) in der linken Haelfte
    if 4 <= x < w * 0.45 and 4 <= y < h - 4:
        if (x - 4) % 5 in (1, 2) and (y - 4) % 5 in (1, 2): return (34, 34, 38)
    # Laserkontur: Rechteck mit Rundloch, rechts
    x0, x1, y0, y1 = int(w * 0.55), w - 5, 5, h - 6
    on_rect = (x in (x0, x1) and y0 <= y <= y1) or (y in (y0, y1) and x0 <= x <= x1)
    if on_rect: return (40, 38, 36)
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, min(x1 - x0, y1 - y0) / 4
    if abs(math.hypot(x - cx, y - cy) - r) < 0.6: return (40, 38, 36)
    # leichte Anlauffarbe neben dem Laserschnitt
    if x0 - 1 <= x <= x1 + 1 and y0 - 1 <= y <= y1 + 1 and rng.random() < 0.25: return (176, 160, 130)
    return add(c, rng.randint(-3, 3))


def vent(isl, x, y, rng):
    c = STEEL_D
    if x < 2 or y < 2 or x >= isl.w - 2 or y >= isl.h - 2:
        return sh(c, 0.62) if (x in (0, isl.w - 1) or y in (0, isl.h - 1)) else c
    return (30, 30, 34) if y % 2 == 0 else (70, 72, 78)


def fan(isl, x, y, rng):
    """Luefter von oben: Gitterring mit Speichen."""
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = min(w, h) / 2 - 1.5
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(STEEL_D, 0.62)
    if r > R: return add(STEEL_D, rng.randint(-4, 4))
    if r < 1.6: return (110, 112, 118)
    if abs(r - R) < 0.7 or int(r) % 2 == 0: return (92, 94, 100)
    return (22, 22, 26)


def console(isl, x, y, rng):
    """Schaltschrank-Tuer: Bildschirm, drei Lampen, Schalterreihe, Tuergriff."""
    c = STEEL_L
    w, h = isl.w, isl.h
    if isl.kind != 'side' or w < 12 or h < 14:
        return hbm(c)(isl, x, y, rng)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.62)
    if x == w // 2: return sh(c, 0.7)                          # Tuerspalt (Doppeltuer)
    if 3 <= x < w // 2 - 2 and 4 <= y < 12:
        if x == 3 or y == 4: return (20, 24, 22)
        return (60, 210, 110) if (x * 3 + y) % 7 == 0 else (18, 70, 36)
    for i, col in enumerate(((230, 40, 30), (240, 200, 40), (60, 220, 80))):
        if (x, y) == (w // 2 + 3 + i * 3, 5): return col
        if (x, y) == (w // 2 + 3 + i * 3, 6): return sh(col, 0.6)
    if y == 15 and x % 3 == 1 and w // 2 + 2 < x < w - 2: return (30, 30, 34)
    if x in (w // 2 - 2, w // 2 + 2) and h // 2 <= y <= h // 2 + 4: return (40, 40, 44)   # Griffe
    if y >= h - 6 and 3 <= x < w // 2 - 2 and y % 2 == 0: return sh(c, 0.6)           # Lueftungsschlitze
    return add(c, rng.randint(-4, 4))


def chain(isl, x, y, rng):
    """Energiekette: schwarze Glieder mit Bolzen."""
    c = (44, 44, 48)
    if x == 0 or x == isl.w - 1: return (24, 24, 26)
    if y == 0 or y == isl.h - 1: return (30, 30, 32)
    if isl.kind == 'side' and (x, y) in ((2, isl.h // 2), (isl.w - 3, isl.h // 2)): return (120, 120, 126)
    return add(c, rng.randint(-3, 3))


def post(isl, x, y, rng):
    """Lichtschranken-Pfosten: gelb-schwarze Ringe, oben Sensorkopf."""
    if isl.kind == 'cap': return (40, 40, 44)
    k = 0.75 + 0.35 * math.sin(math.pi * (x + 0.5) / isl.w)
    if y < 3: return sh((40, 40, 44), k)
    return sh(YELLOW if (y // 4) % 2 == 0 else (36, 36, 38), k)


def bin_top(isl, x, y, rng):
    """Schrottbehaelter offen: Rand, dunkler Innenraum mit ausgestanzten Butzen."""
    w, h = isl.w, isl.h
    if x < 2 or y < 2 or x >= w - 2 or y >= h - 2:
        return sh(BLUE, 0.62) if (x in (0, w - 1) or y in (0, h - 1)) else add(BLUE, 10)
    if rng.random() < 0.16: return (150, 152, 158) if rng.random() > 0.4 else (110, 112, 118)
    return (26, 26, 30)


def tool(isl, x, y, rng):
    """Werkzeugkassette: gelb, Deckel mit Werkzeugaufnahme."""
    if isl.kind == 'cap':
        cx, cy = (isl.w - 1) / 2, (isl.h - 1) / 2
        r = math.hypot(x - cx, y - cy)
        return (30, 30, 34) if r < isl.w / 4 else (150, 152, 158)
    return hbm(YELLOW, panels=False)(isl, x, y, rng)


def glow(isl, x, y, rng):
    """Laserfunke / Duese (leuchtet)."""
    cx, cy = (isl.w - 1) / 2, (isl.h - 1) / 2
    d = math.hypot(x - cx, y - cy) / max(1, min(isl.w, isl.h) / 2)
    if d < 0.4: return (255, 250, 220)
    return (255, 170, 60) if rng.random() > 0.2 else (255, 210, 110)


def lamp(col):
    def f(isl, x, y, rng):
        if isl.kind == 'cap': return sh(col, 0.85)
        k = 0.75 + 0.35 * math.sin(math.pi * (x + 0.5) / isl.w)
        return sh(col, k)
    return f


def hose(isl, x, y, rng):
    """Geriffelter Schlauch (Kuehlwasser/Gas)."""
    c = (58, 58, 62)
    if isl.kind == 'cap': return sh(c, 0.8)
    k = y % 4
    if k == 0: return add(c, 30)
    if k == 3: return sh(c, 0.62)
    return add(c, rng.randint(-3, 3))


FONT3x5 = {
    'P': ["XX.", "X.X", "XX.", "X..", "X.."], 'L': ["X..", "X..", "X..", "X..", "XXX"],
    '-': ["...", "...", "XXX", "...", "..."], '5': ["XXX", "X..", "XX.", "..X", "XX."],
    '0': ["XXX", "X.X", "X.X", "X.X", "XXX"], 'C': [".XX", "X..", "X..", "X..", ".XX"],
    'N': ["X.X", "XXX", "XXX", "XXX", "X.X"], ' ': ["...", "...", "...", "...", "..."],
    'A': [".X.", "X.X", "XXX", "X.X", "X.X"], 'S': [".XX", "X..", ".X.", "..X", "XX."],
    'E': ["XXX", "X..", "XX.", "X..", "XXX"], 'R': ["XX.", "X.X", "XX.", "X.X", "X.X"],
}


def stencil(text, base, ink=(28, 28, 30), dx=0):
    def f(isl, x, y, rng):
        tw = len(text) * 4 - 1
        ox, oy = (isl.w - tw) // 2 + dx, (isl.h - 5) // 2
        cx, cy = x - ox, y - oy
        if isl.kind == 'side' and 0 <= cy < 5 and 0 <= cx < tw and cx % 4 != 3:
            if FONT3x5.get(text[cx // 4], ["..."] * 5)[cy][cx % 4] == 'X': return ink
        return base(isl, x, y, rng)
    return f


def warn_laser(base):
    """Gelbes Warndreieck mit Laserstrahl-Symbol (Stern) mittig auf der Flaeche."""
    def f(isl, x, y, rng):
        s = 11
        ox, oy = (isl.w - s) // 2, (isl.h - 10) // 2
        lx, ly = x - ox, y - oy
        if isl.kind == 'side' and 0 <= ly < 10 and 0 <= lx < s:
            half = ly * (s / 2) / 9
            mid = (s - 1) / 2
            if abs(lx - mid) <= half + 0.01:
                if abs(lx - mid) > half - 1.0 or ly == 9: return (20, 20, 22)
                if (lx, ly) in ((5, 4), (5, 5), (5, 6), (4, 6), (6, 6), (5, 7), (3, 6), (7, 6)): return (20, 20, 22)
                return (240, 192, 0)
        return base(isl, x, y, rng)
    return f


PORT_FLUID = ["LLMMLL", "LDKKDL", "MKKKKM", "MKKKKM", "LDKKDL", "LLMMLL"]
PORT_ENERGY = ["CEEEC", "EOoOE", "EoWoE", "EOoOE", "CEEEC"]
PORT_ITEM_OUT = ["LLLLLL", "LKYYKL", "LKYYKL", "LYYYYL", "LKYYKL", "LLLLLL"]
PORT_ITEM = ["LLLLLL", "LKYYKL", "LYYYYL", "LKYYKL", "LKYYKL", "LLLLLL"]
PORT_COLORS = {
    'L': (100, 98, 100), 'M': (82, 80, 82), 'D': (32, 32, 32), 'K': (6, 6, 6),
    'Y': (222, 182, 34), 'C': (46, 46, 48), 'E': (58, 58, 60), 'O': (200, 74, 0), 'o': (206, 102, 40), 'W': (206, 152, 118),
}


def port(rows):
    def f(isl, x, y, rng):
        if isl.w == len(rows) and isl.h == len(rows):
            return PORT_COLORS[rows[y][x]]
        return add(STEEL_D, rng.randint(-4, 4))
    return f


PAINTERS = {
    'plinth': hbm(PLINTH, panels=False), 'deck': deck, 'frame': frame,
    'blue': hbm(BLUE), 'blue_r': hbm(BLUE, rivets=True),
    'steel_l': hbm(STEEL_L), 'steel': hbm(STEEL), 'steel_d': hbm(STEEL_D, panels=False),
    'chrome': hbm(CHROME, panels=False), 'brush': brush, 'sheet': sheet, 'vent': vent, 'fan': fan,
    'console': console, 'chain': chain, 'post': post, 'bin_top': bin_top, 'tool': tool, 'glow': glow, 'hose': hose,
    'lamp_r': lamp((220, 40, 30)), 'lamp_y': lamp((240, 190, 30)), 'lamp_g': lamp((60, 220, 80)),
    'arm_side': stencil('PL-5000', hbm(STEEL_L, panels=False)),
    'arm_front': warn_laser(hbm(STEEL_L, panels=False)),
    'src_back': warn_laser(hbm(STEEL)),
    'src_side': stencil('LASER', hbm(STEEL), ink=(28, 28, 30)),
    'port_fluid': port(PORT_FLUID), 'port_energy': port(PORT_ENERGY),
    'port_item': port(PORT_ITEM), 'port_out': port(PORT_ITEM_OUT),
}

# ───────────────────────────── Geometrie ─────────────────────────────


class Island:
    def __init__(self, mat, w, h, kind, seed):
        self.mat, self.kind, self.seed = mat, kind, seed
        self.w, self.h = max(1, int(round(w))), max(1, int(round(h)))
        self.x = self.y = 0


class Model:
    def __init__(self):
        self.parts = {}
        self.islands = []
        self.hidden = {}          # geteilte Mini-Inseln fuer unsichtbare Unterseiten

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
        """Quader. faces = {'+z','-z','+x','-x': Material}. rot = (Winkel um X in Grad, Drehpunkt) fuer Kettenglieder."""
        f = dict(faces or {})
        X, Y, Z = (x1 - x0) * PX, (y1 - y0) * PX, (z1 - z0) * PX
        c = ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
        T = (lambda p: p)
        if rot:
            ang, piv = math.radians(rot[0]), rot[1]
            ca, sa = math.cos(ang), math.sin(ang)
            def T(p):
                y, z = p[1] - piv[1], p[2] - piv[2]
                return (p[0], piv[1] + y * ca - z * sa, piv[2] + y * sa + z * ca)
            c = T(c)
        P = lambda x, y, z: T((x, y, z))
        self.quad(part, [P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1)], (X, Y), f.get('+z', mat), 'side', c)
        self.quad(part, [P(x1, y0, z0), P(x0, y0, z0), P(x0, y1, z0), P(x1, y1, z0)], (X, Y), f.get('-z', mat), 'side', c)
        self.quad(part, [P(x1, y0, z1), P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1)], (Z, Y), f.get('+x', mat), 'side', c)
        self.quad(part, [P(x0, y0, z0), P(x0, y0, z1), P(x0, y1, z1), P(x0, y1, z0)], (Z, Y), f.get('-x', mat), 'side', c)
        self.quad(part, [P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0), P(x0, y1, z0)], (X, Z), top or mat, 'top', c)
        bv = [P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1), P(x0, y0, z1)]
        if show_bottom:
            self.quad(part, bv, (X, Z), bottom or mat, 'bottom', c)
        else:
            hi = self.hidden_isl(bottom or mat)
            self.face(part, bv, [(0, 0), (4, 0), (4, 4), (0, 4)], hi, c)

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
            verts = [P(a0, -h), P(a1, -h), P(a1, h), P(a0, h)]
            uv = [(k * seg, 0), ((k + 1) * seg, 0), ((k + 1) * seg, i.h), (k * seg, i.h)]
            self.face(part, verts, uv, i, center)
        if not caps:
            return
        d = 2 * radius * PX
        for t in (h, -h):
            ring = [P(a, t) for a in ang[:-1]]
            ci = self.isl(cap or mat, d, d, 'cap')
            uv = [((math.cos(a) * 0.5 + 0.5) * ci.w, (math.sin(a) * 0.5 + 0.5) * ci.h) for a in ang[:-1]]
            self.face(part, ring, uv, ci, center)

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

    # ── Sockel mit Anschluessen ──
    m.box(B, -3.5, 0, -2.5, 3.5, 0.25, 2.5, 'plinth', top='deck')
    pe = 5 / 16
    pf = 6 / 16
    m.box(B, -pe / 2, 0.03, -2.52, pe / 2, 0.03 + pe, -2.5, 'steel_d', faces={'-z': 'port_energy'})          # Strom hinten Mitte
    m.box(B, -2.5 - pf / 2, 0.03, -2.52, -2.5 + pf / 2, 0.03 + pf, -2.5, 'steel_d', faces={'-z': 'port_fluid'})  # Kuehlwasser/Gas
    m.box(B, -3.52, 0.03, 0.2 - pf / 2, -3.5, 0.03 + pf, 0.2 + pf / 2, 'steel_d', faces={'-x': 'port_item'})    # Bleche rein (links)
    m.box(B, 3.5, 0.03, 0.2 - pf / 2, 3.52, 0.03 + pf, 0.2 + pf / 2, 'steel_d', faces={'+x': 'port_out'})       # Teile raus (rechts)

    # ── O-Rahmen: Unterbett, Ruecksaeule, Oberarm, Kopfgehaeuse ──
    m.box(B, -1.4, 0.25, -2.4, 1.4, 0.95, 0.2, 'blue_r')
    m.box(B, -1.4, 0.95, -2.4, 1.4, 2.0, -1.5, 'blue', faces={'-z': 'blue_r'})
    m.box(B, -1.3, 2.0, -2.4, 1.3, 2.75, 0.5, 'steel_l', faces={'+x': 'arm_side', '-x': 'arm_side', '+z': 'arm_front'})
    m.box(B, -1.31, 2.1, -2.41, 1.31, 2.22, 0.51, 'blue')                                     # blaues Zierband
    m.box(B, -0.95, 1.55, -0.45, 0.95, 2.0, 0.62, 'steel')                                    # Kopfgehaeuse
    m.box(B, -1.0, 2.75, -2.2, 1.0, 2.92, -0.3, 'steel_d', top='vent')                         # Antriebshaube
    m.cyl(B, (0.6, 2.86, -1.25), 0.13, 1.1, 'z', 'steel_d', sides=10)                          # Servomotor Y-Achse
    m.cyl(B, (-0.6, 2.86, -1.25), 0.13, 1.1, 'z', 'steel_d', sides=10)
    # Rippen an der Ruecksaeule (Versteifung)
    for x in (-1.0, -0.35, 0.35, 1.0):
        m.box(B, x - 0.06, 0.95, -1.5, x + 0.06, 1.55, -1.35, 'blue')

    # ── Tisch: Traeger + Buerstenflaeche + Seitenschienen ──
    for x in (-3.1, -1.8, 1.8, 3.1):
        for z in (-1.1, 1.45):
            if abs(x) < 1.5 and z < 0.3:
                continue
            m.box(B, x - 0.09, 0.25, z - 0.09, x + 0.09, 0.9, z + 0.09, 'frame')
    m.box(B, -3.3, 0.86, -1.2, 3.3, 0.98, -1.0, 'frame')
    m.box(B, -3.3, 0.86, 1.35, 3.3, 0.98, 1.55, 'frame')
    m.box(B, -3.3, 0.98, -1.3, 3.3, 1.08, 1.7, 'brush')
    m.box(B, -3.45, 0.9, -1.3, -3.3, 1.12, 1.95, 'steel')                                       # Fuehrungsschienen
    m.box(B, 3.3, 0.9, -1.3, 3.45, 1.12, 1.95, 'steel')
    # Bedienpult auf Saeule vorn links (schraeges Pult zum Bediener)
    m.box(B, -2.85, 0.25, 2.05, -2.45, 0.32, 2.4, 'steel_d')
    m.cyl(B, (-2.65, 0.75, 2.22), 0.06, 0.9, 'y', 'steel_d', sides=8)
    m.box(B, -3.0, 1.2, 2.0, -2.3, 1.62, 2.4, 'steel_l', faces={'+z': 'console'},
          rot=(-25, (-2.65, 1.2, 2.2)))

    # ── Koordinatenfuehrung (faehrt in Z) mit Werkzeugkassetten ──
    C = 'Carriage'
    m.box(C, -3.3, 1.08, 1.5, 3.3, 1.3, 1.78, 'blue', top='steel_d')
    for sx in (-1, 1):
        m.box(C, sx * 3.45 - 0.12, 1.0, 1.42, sx * 3.45 + 0.12, 1.4, 1.86, 'steel_d')
    for i, x in enumerate((-2.9, -2.55, -2.2, -1.85, 2.2, 2.55, 2.9)):
        m.cyl(C, (x, 1.38, 1.64), 0.12, 0.16, 'y', 'tool', sides=10)

    # ── Klammern (fahren mit der Fuehrung, verstellbar in X) ──
    for x in (-1.7, 0.4, 2.1):
        m.box('Clamps', x - 0.13, 1.06, 1.22, x + 0.13, 1.2, 1.5, 'steel_d')
        m.box('Clamps', x - 0.11, 1.09, 1.2, x + 0.11, 1.12, 1.24, 'lamp_r')

    # ── Blechtafel ──
    m.box('Sheet', -2.4, 1.08, -0.95, 1.9, 1.1, 1.4, 'sheet')

    # ── Stanzstoessel (Ram) ──
    rx, rz = RAM_AXIS
    m.cyl('Ram', (rx, 1.42, rz), 0.17, 0.26, 'y', 'chrome', sides=12, cap='steel_d')
    m.cyl('Ram', (rx, 1.24, rz), 0.2, 0.06, 'y', 'steel_d', sides=12)                         # Abstreifer
    m.cyl('Ram', (rx, 1.17, rz), 0.08, 0.08, 'y', 'chrome', sides=8, cap='steel_d')           # Stempel

    # ── Laserkopf ──
    lx, lz = LASER_AXIS
    m.box('Laser', lx - 0.17, 1.38, lz - 0.17, lx + 0.17, 1.55, lz + 0.17, 'steel_d')
    m.cyl('Laser', (lx, 1.28, lz), 0.09, 0.2, 'y', 'chrome', sides=8, cap='steel_d')
    m.cyl('Laser', (lx, 1.15, lz), 0.05, 0.06, 'y', 'steel_d', sides=8)
    m.cyl('Glow', (lx, 1.115, lz), 0.03, 0.01, 'y', 'glow', sides=8)
    # Schlauchpaket zum Kopf
    m.cyl(B, (lx + 0.25, 1.75, lz - 0.05), 0.05, 0.45, 'y', 'hose', sides=6)

    # ── Laserquelle + Kuehler hinten links, Strahlfuehrung zum Oberarm ──
    m.box(B, -3.4, 0.25, -2.4, -1.65, 1.65, -1.45, 'steel', top='steel_d',
          faces={'-x': 'vent', '-z': 'src_back', '+z': 'vent'})
    m.cyl(B, (-2.95, 1.7, -1.92), 0.3, 0.1, 'y', 'steel_d', sides=12, cap='fan')               # Luefter
    m.cyl(B, (-2.15, 1.9, -1.92), 0.09, 0.5, 'y', 'steel_l', sides=8)                           # Strahlrohr hoch
    m.cyl(B, (-2.15, 1.67, -1.92), 0.13, 0.05, 'y', 'steel_d', sides=8)                         # Flansch unten
    m.cyl(B, (-2.15, 2.25, -1.92), 0.12, 0.2, 'y', 'steel_d', sides=8)                          # Umlenkspiegel-Gehaeuse
    m.cyl(B, (-1.72, 2.25, -1.92), 0.09, 0.7, 'x', 'steel_l', sides=8)                          # Strahlrohr quer
    m.cyl(B, (-1.36, 2.25, -1.92), 0.13, 0.05, 'x', 'steel_d', sides=8)                         # Flansch am Arm
    # Kuehlwasserschlaeuche zum Anschluss
    m.cyl(B, (-2.6, 0.55, -2.45), 0.05, 0.5, 'y', 'hose', sides=6)
    m.cyl(B, (-2.35, 0.55, -2.45), 0.05, 0.5, 'y', 'hose', sides=6)

    # ── Schaltschrank hinten rechts mit Signalsaeule ──
    m.box(B, 1.65, 0.25, -2.4, 3.4, 2.3, -1.45, 'steel_l', top='steel_d',
          faces={'+x': 'console', '-z': 'blue'})
    m.box(B, 1.65, 2.3, -2.4, 3.4, 2.38, -1.45, 'steel_d')
    m.cyl(B, (3.1, 2.45, -1.75), 0.05, 0.14, 'y', 'steel_d', sides=8)
    m.cyl(B, (3.1, 2.58, -1.75), 0.07, 0.12, 'y', 'lamp_y', sides=8)
    m.cyl(B, (3.1, 2.82, -1.75), 0.07, 0.12, 'y', 'lamp_r', sides=8, cap='steel_d')
    m.cyl('Glow', (3.1, 2.70, -1.75), 0.07, 0.12, 'y', 'lamp_g', sides=8)
    # Energiekette vom Schrank zum Oberarm (liegende Schleife)
    y_low, y_high, z = 2.42, 2.78, -1.95
    links = []
    xs = [2.95 - k * 0.22 for k in range(6)]
    for x in xs:
        links.append((x, y_low))
    for k in range(1, 6):
        a = math.pi * k / 6
        links.append((xs[-1] - 0.18 * math.sin(a), (y_low + y_high) / 2 - (y_high - y_low) / 2 * math.cos(a)))
    for x in [xs[-1] + k * 0.22 for k in range(0, 3)]:
        links.append((x, y_high))
    for x, y in links:
        m.box(B, x - 0.1, y - 0.07, z - 0.13, x + 0.1, y + 0.07, z + 0.13, 'chain')
    m.box(B, 1.3, 2.7, -2.12, 2.25, 2.86, -1.78, 'steel_d')                                     # Kettenhalter am Arm

    # ── Schrottbehaelter vorn rechts unter dem Tisch ──
    m.box(B, 1.85, 0.25, 0.25, 3.05, 0.8, 1.35, 'blue_r', top='bin_top')
    m.box(B, 2.1, 0.8, 0.6, 2.8, 0.86, 1.0, 'steel_d')                                          # Rutsche

    # ── Lichtschranken-Pfosten vorn ──
    for x in (-3.3, 3.3):
        m.cyl(B, (x, 0.75, 2.3), 0.06, 1.0, 'y', 'post', sides=8)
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
                img[i.y + y, i.x + x] = (c[0] / 255, c[1] / 255, c[2] / 255, 1.0)
    return img


def main():
    model = build()
    height = model.pack(ATLAS_W)
    height += (-height) % 4
    W, H = ATLAS_W, height
    print('Atlas %dx%d, %d Inseln' % (W, H, len(model.islands)))

    # Atlas malen und speichern
    import numpy as np
    arr = paint_atlas(model, W, H)
    png = os.path.join(HERE, NAME + '.png')
    img = bpy.data.images.new(NAME, W, H, alpha=True)
    img.pixels.foreach_set(np.flipud(arr).ravel())      # Blender-Bilder beginnen unten
    img.filepath_raw = png
    img.file_format = 'PNG'
    img.save()

    # Szene leeren
    bpy.ops.wm.read_factory_settings(use_empty=True)
    img = bpy.data.images.load(png)
    img.name = NAME

    mat = bpy.data.materials.new('default')
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get('Principled BSDF')
    tex = nt.nodes.new('ShaderNodeTexImage')
    tex.image = img
    tex.interpolation = 'Closest'
    nt.links.new(tex.outputs['Color'], bsdf.inputs['Base Color'])
    bsdf.inputs['Roughness'].default_value = 0.8
    if 'Specular IOR Level' in bsdf.inputs:
        bsdf.inputs['Specular IOR Level'].default_value = 0.2

    glow_mat = bpy.data.materials.new('glow')
    glow_mat.use_nodes = True
    gnt = glow_mat.node_tree
    gb = gnt.nodes.get('Principled BSDF')
    gt = gnt.nodes.new('ShaderNodeTexImage')
    gt.image = img
    gt.interpolation = 'Closest'
    gnt.links.new(gt.outputs['Color'], gb.inputs['Base Color'])
    gnt.links.new(gt.outputs['Color'], gb.inputs['Emission Color'])
    gb.inputs['Emission Strength'].default_value = 3.0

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

    # Export OBJ (Y oben, wie die uebrigen Mod-Modelle)
    for o in objs:
        o.select_set(True)
    bpy.ops.wm.obj_export(filepath=os.path.join(HERE, NAME + '.obj'), export_selected_objects=True,
                          forward_axis='NEGATIVE_Z', up_axis='Y', export_materials=True, export_normals=True,
                          export_uv=True, export_triangulated_mesh=False, path_mode='RELATIVE')

    setup_render(objs)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(HERE, NAME + '.blend'))
    if '--no-render' not in sys.argv:
        render_views()
        render_compare()


def setup_render(objs):
    scn = bpy.context.scene
    scn.render.engine = 'BLENDER_WORKBENCH'
    sh = scn.display.shading
    sh.light = 'STUDIO'
    sh.color_type = 'TEXTURE'
    sh.show_shadows = True
    sh.show_cavity = False
    scn.display.shadow_shift = 0.1
    scn.render.resolution_x = 1400
    scn.render.resolution_y = 900
    scn.render.film_transparent = False
    world = bpy.data.worlds.new('World')
    scn.world = world
    world.color = (0.16, 0.17, 0.19)
    scn.view_settings.view_transform = 'Standard'
    scn.view_settings.exposure = 0.35
    # Boden
    bpy.ops.mesh.primitive_plane_add(size=30, location=(0, 0, -0.001))
    bpy.context.object.name = 'Boden'
    gm = bpy.data.materials.new('boden')
    gm.diffuse_color = (0.30, 0.31, 0.32, 1)
    bpy.context.object.data.materials.append(gm)
    cam_data = bpy.data.cameras.new('Kamera')
    cam_data.type = 'ORTHO'
    cam_data.ortho_scale = 10.5
    cam = bpy.data.objects.new('Kamera', cam_data)
    scn.collection.objects.link(cam)
    scn.camera = cam


def aim(cam, loc, target):
    import mathutils
    cam.location = loc
    d = mathutils.Vector(target) - mathutils.Vector(loc)
    cam.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()


def render_compare():
    """Vergleich im selben Renderer neben einem echten HBM-Modell (Elektrolyseur)."""
    root = os.path.normpath(os.path.join(HERE, '..', '..', '..', 'src', 'main', 'resources', 'assets', 'hbm_m'))
    objp = os.path.join(root, 'models', 'electrolyser.obj')
    texp = os.path.join(root, 'textures', 'models', 'electrolyser.png')
    if not (os.path.exists(objp) and os.path.exists(texp)):
        return
    before = set(bpy.data.objects)
    bpy.ops.wm.obj_import(filepath=objp, forward_axis='NEGATIVE_Z', up_axis='Y')
    new = [o for o in bpy.data.objects if o not in before]
    m = bpy.data.materials.new('hbm_ref')
    m.use_nodes = True
    t = m.node_tree.nodes.new('ShaderNodeTexImage')
    t.image = bpy.data.images.load(texp)
    t.interpolation = 'Closest'
    m.node_tree.links.new(t.outputs['Color'], m.node_tree.nodes['Principled BSDF'].inputs['Base Color'])
    for o in new:
        o.data.materials.clear()
        o.data.materials.append(m)
        o.location.x -= 7.5
    scn = bpy.context.scene
    cam = scn.camera
    cam.data.ortho_scale = 17
    aim(cam, (5, -15, 10), (-3.6, 0, 1.2))
    scn.render.resolution_x = 1800
    scn.render.filepath = os.path.join(HERE, 'preview_compare.png')
    bpy.ops.render.render(write_still=True)


def render_views():
    scn = bpy.context.scene
    cam = scn.camera
    tgt = (0, 0, 1.1)
    for name, loc in (('front', (9, -12, 8.5)), ('back', (-9, 12, 8.5))):
        aim(cam, loc, tgt)
        scn.render.filepath = os.path.join(HERE, 'preview_%s.png' % name)
        bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
