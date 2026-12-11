"""PL-5000 Stanz-Laser-Zentrum, Neubau im Stil des originalen HBM's Nuclear Tech (Titan, Probestueck).

Aufruf (im Ordner dieses Skripts):
  blender --background --factory-startup --python build_pl5000.py -- [--blockout] [--no-render] [--no-compare]

Erzeugt neben dem Skript: pl5000.blend, pl5000.obj/.mtl, pl5000.png, preview_*.png, compare_alt_neu.png, messwerte.txt
Mit --blockout: nur Grundformen, blockout.png (Silhouette aus 4 Ansichten), kein Export.

Vertrag mit MachinePunchLaserRenderer (unveraendert uebernommen):
  Ursprung = Mitte der Grundflaeche unten, Y oben, Front (Bedienseite) = +Z, 1 Einheit = 1 Block.
  Gruppen wie im Mod: Body, Laser (fest), Ram (faehrt -Y, 0.12), Carriage/Clamps/Sheet (fahren Z, +-0.3),
           Loader (faehrt +X), Unloader (faehrt -X, 2.6), Glow (nur im Betrieb sichtbar).
  Neu fuer die Animation (braucht Java, siehe AROS-UEBERGABE.md): LoaderLift, LoaderSheet, Stack.
  Grundflaeche 15 x 5, Hoehe <= 4 (Multiblock in MachinePunchLaserBlock.defineStructure).

Vorbild: TRUMPF TruMatic 7000 (Mittelformat) mit Be- und Entladung. Masse siehe MASSE.md.
Massstab: 1 Block = 0,75 m in der Breite (vom Vorgaengermodell uebernommen); Tiefe ist auf 5 Bloecke gestaucht.
"""
import math
import os
import sys

import bpy
import bmesh

HERE = os.path.dirname(os.path.abspath(__file__))
OLD = os.path.join(os.path.dirname(HERE), 'punch_laser')
ORIG = r'C:\Users\schni\Documents\Hbm-s-Nuclear-Tech-GIT\src\main\resources\assets\hbm'   # Originalprojekt, nur fuer das Vergleichsbild
NAME = 'pl5000'
PX = 16
ATLAS_W = 256

ARGS = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else []
BLOCKOUT = '--blockout' in ARGS

RAM_AXIS = (-0.375, 0.5)       # x, z
LASER_AXIS = (0.4375, 0.5)
LOADER_X = -5.625        # Ruhelage = Mitte des Blechstapels
SHEET_X = 2.25           # Blechtafel 2,25 x 2,0 Bloecke (Stapel, getragene Tafel und Tafel auf dem Tisch gleich gross)
SHEET_CX = -0.125        # Mitte der Tafel in Arbeitsstellung (unter Stoessel und Laser)
STACK_Y0, STACK_H = 0.125, 0.5625   # Stapel: Unterkante (Palette) und volle Hoehe = 9 Tafeln zu 1/16
UNLOADER_X = 5.75

# ───────────────────────────── Palette (feste Farbstufen, kein Rauschen) ─────────────────────────────


def hx(s):
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))


# Rampe = (Kontur, Schatten, Grundton, Lichtkante). Graustufen aus mining_drill / assembly_machine / chemical_plant.
RAMPS = {
    'steel':  (hx('404040'), hx('696969'), hx('808080'), hx('999999')),
    'dark':   (hx('303030'), hx('404040'), hx('4B4B4B'), hx('585858')),
    'light':  (hx('585858'), hx('999999'), hx('AAAAAA'), hx('BBBBBB')),
    'chrome': (hx('696969'), hx('999999'), hx('BBBBBB'), hx('DDDDDD')),
    'black':  (hx('1E1E1E'), hx('262626'), hx('303030'), hx('404040')),
    'green':  (hx('2E3B2A'), hx('44563C'), hx('56694B'), hx('687B5C')),   # einziger grosser Akzent: Pressenrahmen
    'wood':   (hx('4A3A28'), hx('5E4A32'), hx('7A5E3C'), hx('8C6E48')),
    'red':    (hx('5A1E1A'), hx('842A24'), hx('A8362C'), hx('C0483C')),   # kleiner Akzent: Laserkopf
}
YELLOW, RED, LAMP_G, GLOW = hx('C8A018'), hx('B03028'), hx('30A040'), hx('FFE8B0')
CRT_D, CRT_L = hx('1E3020'), hx('40C050')


def plate(ramp, rivets=False, louver=False, seams=0, fins=False):
    """Blech im HBM-Stil: ruhiger Grundton, 1 px dunkle Kontur, Lichtkante oben auf Seitenflaechen.
    Zylinder: senkrechte Helligkeitsstreifen in festen Stufen."""
    E, S, B, H = RAMPS[ramp]

    def f(isl, x, y):
        w, h = isl.w, isl.h
        if isl.kind == 'mantle':
            if h >= 4 and (y == 0 or y == h - 1):
                return E
            if fins and y % 2 == 0:
                return E
            k = math.sin(math.pi * (x + 0.5) / w)
            return H if k > 0.93 else (B if k > 0.62 else (S if k > 0.3 else E))
        if isl.kind == 'cap':
            cx, cy = (w - 1) / 2, (h - 1) / 2
            r = math.hypot(x - cx, y - cy)
            if r > w / 2 - 1.0:
                return E
            if w >= 6 and r < 0.8:
                return E
            return B
        if min(w, h) <= 2:
            return S if isl.kind == 'bottom' else B
        if x == 0 or y == 0 or x == w - 1 or y == h - 1:
            return E
        if isl.kind == 'bottom':
            return S
        if isl.kind == 'side' and y == 1 and h >= 5:
            return H
        if louver and 2 < x < w - 3 and 2 < y < h - 3:
            return E if y % 2 == 1 else S
        if seams and x % seams == 0:
            return E
        if rivets and w >= 10 and h >= 10:
            if (y in (3, h - 4) and x % 4 == 2 and 2 < x < w - 3) or (x in (3, w - 4) and y % 4 == 2 and 2 < y < h - 3):
                return H
        return B
    return f


def table_top(isl, x, y):
    """Tischplatte: helles Blech, Kugelrollen im 4er-Raster, Segmentfugen."""
    E, S, B, H = RAMPS['steel']
    if isl.kind != 'top':
        return plate('steel')(isl, x, y)
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return E
    if x % 24 == 0:
        return E
    if x % 4 == 2 and y % 4 == 2:
        return E
    return H


def sheet(isl, x, y):
    """Blechtafel: links Stanzlochbild, rechts Laserkontur."""
    E, S, B, H = RAMPS['chrome']
    if isl.kind != 'top':
        return S
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return S
    if 3 <= x < w * 0.45 and 3 <= y < h - 3 and (x - 3) % 5 in (1, 2) and (y - 3) % 5 in (1, 2):
        return RAMPS['black'][2]
    x0, x1, y0, y1 = int(w * 0.58), w - 5, 5, h - 6
    if (x in (x0, x1) and y0 <= y <= y1) or (y in (y0, y1) and x0 <= x <= x1):
        return RAMPS['dark'][1]
    return B


def stack(isl, x, y):
    E, S, B, H = RAMPS['chrome']
    if isl.kind == 'side':
        return E if (x == 0 or x == isl.w - 1) else (S if y % 2 == 0 else B)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1:
        return S
    return B


def wood(isl, x, y):
    E, S, B, H = RAMPS['wood']
    if isl.kind == 'side':
        return E if x % 8 in (3, 4) else B
    if y % 5 == 4:
        return E
    return B


def bin_inside(isl, x, y):
    """Offene Kiste von oben: Rand, innen dunkel mit Fertigteilen."""
    E, S, B, H = RAMPS['steel']
    w, h = isl.w, isl.h
    if isl.kind != 'top':
        return plate('steel')(isl, x, y)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return B
    if x == 1 or y == 1 or x == w - 2 or y == h - 2:
        return E
    if x % 5 == 1 or y % 4 == 1:
        return RAMPS['black'][2]
    return RAMPS['chrome'][2] if (x // 5 + y // 4) % 2 else RAMPS['chrome'][1]


def cable_tray(isl, x, y):
    E, S, B, H = RAMPS['black']
    if isl.kind == 'top' or isl.kind == 'side':
        return E if x % 3 == 0 else B
    return B


def warn(isl, x, y):
    """Warnstreifen, nur am Stoesselschutz (Quetschstelle)."""
    return YELLOW if (x + y) % 6 < 3 else RAMPS['black'][2]


def console_panel(isl, x, y):
    """Schraeges Bedienfeld: kleiner Gruenmonitor links, drei Leuchtmelder, Tastenfeld."""
    E, S, B, H = RAMPS['dark']
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return E
    if 1 < x < w // 2 and 1 < y < h - 2:
        if x in (2, w // 2 - 1) or y in (2, h - 3):
            return RAMPS['black'][0]
        return CRT_L if (y % 2 == 1 and (x * 5 + y) % 4) else CRT_D
    if y == 2:
        if x == w // 2 + 1: return RED
        if x == w // 2 + 3: return YELLOW
        if x == w // 2 + 5: return LAMP_G
    if y >= 4 and x > w // 2 and (x - w // 2) % 2 == 1 and y % 2 == 0:
        return RAMPS['light'][2]
    return B


def cabinet_front(isl, x, y):
    """Schaltschrank: zwei Tueren, Griffe, Lueftungsschlitze unten, Typenschild."""
    E, S, B, H = RAMPS['steel']
    w, h = isl.w, isl.h
    if isl.kind != 'side':
        return plate('steel')(isl, x, y)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1:
        return E
    if y == 1:
        return H
    if x == w // 2:
        return E
    if x in (w // 2 - 2, w // 2 + 2) and h // 2 - 2 <= y <= h // 2 + 1:
        return RAMPS['dark'][0]
    if h - 9 <= y <= h - 4 and (3 <= x <= w // 2 - 4 or w // 2 + 4 <= x <= w - 4):
        return E if y % 2 == 0 else S
    if 4 <= y <= 5 and 3 <= x <= 7:
        return RAMPS['light'][3]
    return B


def fan_cap(isl, x, y):
    E, S, B, H = RAMPS['dark']
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    if r > w / 2 - 1.0:
        return RAMPS['steel'][0]
    if r < 1.2:
        return RAMPS['steel'][2]
    if abs(x - cx) < 0.6 or abs(y - cy) < 0.6:
        return RAMPS['steel'][1]
    return RAMPS['black'][1]


def gauge_cap(isl, x, y):
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    if r > w / 2 - 1.0:
        return RAMPS['dark'][0]
    if abs(x - cx) < 0.6 and y <= cy:
        return RED
    return RAMPS['chrome'][3]


def const(c):
    return lambda isl, x, y: c


PAINTERS = {
    'steel': plate('steel'), 'steel_r': plate('steel', rivets=True), 'steel_l': plate('steel', louver=True),
    'dark': plate('dark'), 'dark_r': plate('dark', rivets=True), 'dark_l': plate('dark', louver=True),
    'light': plate('light'), 'chrome': plate('chrome'), 'black': plate('black'),
    'green': plate('green'), 'green_r': plate('green', rivets=True),
    'motor': plate('dark', fins=True), 'red': plate('red'), 'cab_back': plate('steel', rivets=True, seams=12),
    'table': table_top, 'sheet': sheet, 'stack': stack, 'wood': wood, 'bin': bin_inside, 'tray': cable_tray,
    'warn': warn, 'panel': console_panel, 'cabinet': cabinet_front, 'fan': fan_cap, 'gauge': gauge_cap,
    'lamp_r': const(RED), 'lamp_g': const(LAMP_G), 'glow': const(GLOW),
}

# ───────────────────────────── Geometrie-Baukasten ─────────────────────────────


def sn(v):
    """Auf das Pixelraster (1/16 Block) einrasten: garantiert 16 px je Block ohne Streckung."""
    return math.floor(v * PX + 0.5) / PX


class Island:
    def __init__(self, mat, w, h, kind):
        self.mat, self.kind, self.w, self.h = mat, kind, w, h
        self.x = self.y = 0


def rotator(rot):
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
    def __init__(self, detail=True):
        self.detail = detail
        self.faces = []      # dict(part, verts, uv, key, hint, cull)
        self.boxes = []      # (id, part, lo, hi)
        self.islands = {}    # key -> Island   (gleiche Teile teilen sich eine Insel)

    def face(self, part, verts, uv, mat, w, h, kind, hint, cull=None):
        """uv in Pixeln (exakt, auch gebrochen); die Insel wird auf ganze Pixel aufgerundet, nie gestreckt."""
        w, h = max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))
        self.faces.append(dict(part=part, verts=verts, uv=uv, key=(mat, w, h, kind), hint=hint, cull=cull))

    def quad(self, part, verts, size, mat, kind, hint, cull=None):
        w, h = size
        self.face(part, verts, [(0, 0), (w, 0), (w, h), (0, h)], mat, w, h, kind, hint, cull)

    def box(self, part, x0, y0, z0, x1, y1, z1, mat, top=None, bottom=None, faces=None, rot=None, omit=()):
        f = dict(faces or {})
        if not rot:
            x0, y0, z0, x1, y1, z1 = (sn(v) for v in (x0, y0, z0, x1, y1, z1))
            assert x1 > x0 and y1 > y0 and z1 > z0, 'leerer Quader %r' % ((part, x0, y0, z0, x1, y1, z1),)
        X, Y, Z = (x1 - x0) * PX, (y1 - y0) * PX, (z1 - z0) * PX
        T = rotator(rot)
        c = T(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2))
        P = lambda x, y, z: T((x, y, z))
        bid = None
        if not rot:
            bid = len(self.boxes)
            self.boxes.append((bid, part, (x0, y0, z0), (x1, y1, z1)))
        cu = lambda k, s, p: (bid, k, s, p) if bid is not None else None
        Q = lambda name, *a: None if name in omit else self.quad(part, *a)
        Q('+z', [P(x0, y0, z1), P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1)], (X, Y), f.get('+z', mat), 'side', c, cu(2, 1, z1))
        Q('-z', [P(x1, y0, z0), P(x0, y0, z0), P(x0, y1, z0), P(x1, y1, z0)], (X, Y), f.get('-z', mat), 'side', c, cu(2, -1, z0))
        Q('+x', [P(x1, y0, z1), P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1)], (Z, Y), f.get('+x', mat), 'side', c, cu(0, 1, x1))
        Q('-x', [P(x0, y0, z0), P(x0, y0, z1), P(x0, y1, z1), P(x0, y1, z0)], (Z, Y), f.get('-x', mat), 'side', c, cu(0, -1, x0))
        Q('top', [P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0), P(x0, y1, z0)], (X, Z), top or mat, 'top', c, cu(1, 1, y1))
        if rot or y0 > 1e-6:      # Flaechen auf dem Boden sieht niemand
            Q('bottom', [P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1), P(x0, y0, z1)], (X, Z), bottom or mat, 'bottom', c, cu(1, -1, y0))

    def prism(self, part, profile, axis, t0, t1, mat, caps=None, sides=None, skip=()):
        """Konvexes Profil entlang 'x' (Profil = (z, y)) oder 'z' (Profil = (x, y)) extrudiert."""
        def P(a, b, t):
            return (t, b, a) if axis == 'x' else (a, b, t)
        n = len(profile)
        ca = sum(p[0] for p in profile) / n
        cb = sum(p[1] for p in profile) / n
        hint = P(ca, cb, (t0 + t1) / 2)
        L = abs(t1 - t0) * PX
        for i in range(n):
            if i in skip:
                continue
            a0, b0 = profile[i]
            a1, b1 = profile[(i + 1) % n]
            e = math.hypot(a1 - a0, b1 - b0) * PX
            m = (sides or {}).get(i, mat)
            if abs(b1 - b0) < 1e-6:
                kind = 'top' if b0 >= cb else 'bottom'
            else:
                kind = 'side'
            # u entlang der Extrusion, v entlang der Profilkante (damit 'oben' im Bild oben bleibt)
            lo, hi = ((a0, b0), (a1, b1)) if b0 <= b1 else ((a1, b1), (a0, b0))
            verts = [P(lo[0], lo[1], t0), P(lo[0], lo[1], t1), P(hi[0], hi[1], t1), P(hi[0], hi[1], t0)]
            self.quad(part, verts, (L, e), m, kind, hint)
        amin, amax = min(p[0] for p in profile), max(p[0] for p in profile)
        bmin, bmax = min(p[1] for p in profile), max(p[1] for p in profile)
        cm = caps if isinstance(caps, tuple) else (caps, caps)
        W, Hh = (amax - amin) * PX, (bmax - bmin) * PX
        for t, cmat in ((t0, cm[0]), (t1, cm[1])):
            if cmat == 'none':
                continue
            ring = [P(a, b, t) for a, b in profile]
            flip = (axis == 'x') != (t == t1)     # von aussen gesehen nicht gespiegelt
            uv = [((((amax - a) if flip else (a - amin)) / (amax - amin)) * W, (b - bmin) / (bmax - bmin) * Hh) for a, b in profile]
            self.face(part, ring, uv, cmat or mat, W, Hh, 'side', hint)

    def cyl(self, part, center, radius, length, axis, mat, sides=8, cap=None, caps=(True, True), rot=0.0):
        cx, cy, cz = center

        def P(a, t):
            u, v = math.cos(a) * radius, math.sin(a) * radius
            if axis == 'y': return (cx + u, cy + t, cz + v)
            if axis == 'x': return (cx + t, cy + u, cz + v)
            return (cx + u, cy + v, cz + t)
        h = length / 2
        ang = [rot + 2 * math.pi * i / sides for i in range(sides + 1)]
        W = 2 * radius * math.sin(math.pi / sides) * sides * PX      # exakter Umfang in Pixeln
        Hh = length * PX
        seg = W / sides
        for k in range(sides):
            a0, a1 = ang[k], ang[k + 1]
            self.face(part, [P(a0, -h), P(a1, -h), P(a1, h), P(a0, h)],
                      [(k * seg, 0), ((k + 1) * seg, 0), ((k + 1) * seg, Hh), (k * seg, Hh)], mat, W, Hh, 'mantle', center)
        d = 2 * radius * PX
        for t, on in ((h, caps[1]), (-h, caps[0])):
            if not on:
                continue
            if axis == 'y' and t < 0 and cy - h < 1e-6:
                continue
            ring = [P(a, t) for a in ang[:-1]]
            uv = [((math.cos(a) * 0.5 + 0.5) * d, (math.sin(a) * 0.5 + 0.5) * d) for a in ang[:-1]]
            # Deckel als Vierecke (Faecher aus Paaren) statt als Vieleck: jeder OBJ-Lader kann Vierecke.
            for i in range(1, sides - 1, 2):
                idx = [0, i, i + 1, i + 2] if i + 2 < sides else [0, i, i + 1]
                self.face(part, [ring[j] for j in idx], [uv[j] for j in idx], cap or mat, d, d, 'cap', center)

    # ── Bauteile ──

    def ibeam_v(self, part, x, z, y0, y1, s=0.375, mat='dark', along='z'):
        """Senkrechter Doppel-T-Traeger. along = Richtung des Stegs."""
        t = 0.0625
        if along == 'z':
            self.box(part, x - s / 2, y0, z - s / 2, x + s / 2, y1, z - s / 2 + t, mat)
            self.box(part, x - s / 2, y0, z + s / 2 - t, x + s / 2, y1, z + s / 2, mat)
            self.box(part, x - t / 2, y0, z - s / 2 + t, x + t / 2, y1, z + s / 2 - t, mat)
        else:
            self.box(part, x - s / 2, y0, z - s / 2, x - s / 2 + t, y1, z + s / 2, mat)
            self.box(part, x + s / 2 - t, y0, z - s / 2, x + s / 2, y1, z + s / 2, mat)
            self.box(part, x - s / 2 + t, y0, z - t / 2, x + s / 2 - t, y1, z + t / 2, mat)

    def ibeam_h(self, part, axis, a0, a1, y, c, s=0.375, mat='dark'):
        """Liegender Doppel-T-Traeger entlang 'x' (c = z) oder 'z' (c = x), y = Mitte."""
        t = 0.0625
        if axis == 'x':
            self.box(part, a0, y + s / 2 - t, c - s / 2, a1, y + s / 2, c + s / 2, mat)
            self.box(part, a0, y - s / 2, c - s / 2, a1, y - s / 2 + t, c + s / 2, mat)
            self.box(part, a0, y - s / 2 + t, c - t / 2, a1, y + s / 2 - t, c + t / 2, mat)
        else:
            self.box(part, c - s / 2, y + s / 2 - t, a0, c + s / 2, y + s / 2, a1, mat)
            self.box(part, c - s / 2, y - s / 2, a0, c + s / 2, y - s / 2 + t, a1, mat)
            self.box(part, c - t / 2, y - s / 2 + t, a0, c + t / 2, y + s / 2 - t, a1, mat)

    def pipe(self, part, a, b, r=0.0625, mat='steel', flange=(True, True)):
        """Rohr zwischen zwei achsparallelen Punkten, Flansche an den Enden."""
        k = 0 if a[0] != b[0] else (1 if a[1] != b[1] else 2)
        axis = 'xyz'[k]
        L = abs(b[k] - a[k])
        c = tuple((a[j] + b[j]) / 2 for j in range(3))
        self.cyl(part, c, r, L, axis, mat, sides=8, caps=(False, False))
        d = 1 if b[k] > a[k] else -1
        for p, sgn, on in ((a, d, flange[0]), (b, -d, flange[1])):
            if on:
                q = list(p)
                q[k] += sgn * 0.03125
                self.cyl(part, tuple(q), r * 1.6, 0.0625, axis, 'dark', sides=8)

    # ── Auswertung ──

    def cull(self):
        """Verdeckte Flaechen entfernen: Flaeche liegt vollstaendig in/an einem anderen Quader desselben Teils."""
        eps = 1e-6
        by_part = {}
        for b in self.boxes:
            by_part.setdefault(b[1], []).append(b)
        keep, dropped = [], 0
        for f in self.faces:
            c = f['cull']
            hidden = False
            if c:
                bid, k, s, p = c
                _, part, lo, hi = self.boxes[bid]
                o = [a for a in range(3) if a != k]
                for (jid, _, lo2, hi2) in by_part[part]:
                    if jid == bid:
                        continue
                    q = p + s * 1e-4
                    if lo2[k] < q < hi2[k] and all(lo2[a] - eps <= lo[a] and hi[a] <= hi2[a] + eps for a in o):
                        hidden = True
                        break
            if hidden:
                dropped += 1
            else:
                keep.append(f)
        self.faces = keep
        return dropped

    def coplanar_overlaps(self):
        """Gleich gerichtete, deckungsgleich ueberlappende Quaderflaechen (wuerden flimmern). Nur Meldung."""
        vis = set()
        for f in self.faces:
            if f['cull']:
                vis.add(f['cull'])
        items = []
        for (bid, k, s, p) in vis:
            _, part, lo, hi = self.boxes[bid]
            o = [a for a in range(3) if a != k]
            items.append((k, s, round(p, 5), part, bid, lo[o[0]], hi[o[0]], lo[o[1]], hi[o[1]]))
        items.sort()
        out = []
        for i in range(len(items)):
            for j in range(i + 1, len(items)):
                a, b = items[i], items[j]
                if a[:3] != b[:3]:
                    break
                movable = lambda part: part not in ('Body', 'Laser')
                if a[3] != b[3] and (movable(a[3]) or movable(b[3])):
                    pass
                ox = min(a[6], b[6]) - max(a[5], b[5])
                oy = min(a[8], b[8]) - max(a[7], b[7])
                if ox > 1e-6 and oy > 1e-6:
                    out.append((a, b))
        return out

    def pack(self, width, pad=1):
        for f in self.faces:
            k = f['key']
            if k not in self.islands:
                self.islands[k] = Island(k[0], k[1], k[2], k[3])
        isl = sorted(self.islands.values(), key=lambda i: (-i.h, -i.w, i.mat, i.kind))
        x = y = row = 0
        for i in isl:
            if x + i.w + pad > width:
                x, y, row = 0, y + row + pad, 0
            i.x, i.y = x, y
            x += i.w + pad
            row = max(row, i.h)
        return y + row


# ───────────────────────────── Die Maschine ─────────────────────────────


def build(detail=True):
    m = Model(detail)
    B = 'Body'
    D = detail

    # ═══ 1. Presse: schwerer gegossener C-Rahmen (gruen). Bett breiter als der Staender, Oberarm bis y 3,5 ═══
    m.box(B, -2.0, 0, -2.375, 2.0, 0.1875, 1.0, 'dark')                                     # Fundamentrahmen
    m.box(B, -1.75, 0.1875, -2.25, 1.75, 0.9375, 0.8125, 'green', faces={'+z': 'green_r'})  # Bett
    m.box(B, -1.375, 0.9375, -2.25, 1.375, 2.125, -1.25, 'green')                           # Staender
    m.box(B, -1.375, 2.125, -2.25, 1.375, 3.5, 0.3125, 'green', omit=('+z',))               # Oberarm
    m.prism(B, [(0.3125, 2.125), (0.8125, 2.125), (0.8125, 2.75), (0.3125, 3.5)], 'x', -1.375, 1.375, 'green', skip=(3,))  # Nase
    if D:
        for sx in (-1, 1):
            a, b = sorted((sx * 1.375, sx * 1.5))
            m.box(B, a, 0.9375, -2.25, b, 3.5, -2.0625, 'green')                            # Rippe Rueckenkante
            m.box(B, a, 0.9375, -1.4375, b, 2.125, -1.25, 'green')                          # Rippe Kehle
            m.box(B, a, 3.3125, -2.0625, b, 3.5, 0.3125, 'green')                           # Gurt oben
            m.box(B, a, 2.125, -1.25, b, 2.3125, 0.8125, 'green')                           # Gurt unten am Arm
            for z in (-1.75, -1.0):                                                         # Zuganker-Muttern am Arm
                m.cyl(B, (sx * 1.40625, 2.8125, z), 0.1875, 0.0625, 'x', 'dark', sides=8)
            a, b = sorted((sx * 1.75, sx * 1.8125))
            for z in (-1.75, -0.375):                                                       # und am Bett
                m.cyl(B, ((a + b) / 2, 0.5625, z), 0.1875, 0.0625, 'x', 'dark', sides=8)
        m.box(B, -0.5, 0.375, 0.8125, 0.5, 0.5625, 0.875, 'light')                          # Typenschild am Bett

    # Werkzeugkopf vorn unter der Nase, buendig mit der Stirn: Stoessel und Laserkopf sind von vorn-oben zu sehen
    m.box(B, -0.875, 1.625, -0.25, 0.875, 2.125, 0.8125, 'dark', faces={'+z': 'dark_r'})
    m.box(B, -0.9375, 1.5, -0.3125, 0.9375, 1.625, 0.875, 'steel',
          faces={'+z': 'warn', '+x': 'warn', '-x': 'warn'})                                 # Stoesselschutz (Quetschstelle)
    rx, rz = RAM_AXIS
    m.cyl('Ram', (rx, 1.375, rz), 0.1875, 0.25, 'y', 'chrome', sides=12, cap='dark')        # Stoessel
    m.cyl('Ram', (rx, 1.21875, rz), 0.09375, 0.0625, 'y', 'dark', sides=8)                  # Stempel
    lx, lz = LASER_AXIS
    m.box('Laser', lx - 0.1875, 1.3125, lz - 0.1875, lx + 0.1875, 1.5, lz + 0.1875, 'red')  # Schneidkopf (rot)
    m.cyl('Laser', (lx, 1.25, lz), 0.0625, 0.125, 'y', 'chrome', sides=8, cap='dark')       # Duese
    m.cyl('Glow', (lx, 1.1775, lz), 0.03125, 0.015, 'y', 'glow', sides=8)
    if D:
        # Fokussiereinheit an der Kopfstirn, Strahlrohr hinauf zum Umlenkspiegel an der Nase
        m.box(B, lx - 0.1875, 1.6875, 0.8125, lx + 0.1875, 2.0625, 1.0, 'red')
        m.pipe(B, (lx, 2.0625, 0.90625), (lx, 2.6875, 0.90625), 0.0625, 'steel', flange=(True, False))
        m.box(B, lx - 0.125, 2.6875, 0.75, lx + 0.125, 2.9375, 1.0625, 'dark')

    # Hydraulikzylinder steckt in der Nase, genau ueber dem Stoessel
    m.cyl(B, (rx, 3.4375, rz), 0.4375, 0.875, 'y', 'steel', sides=12, caps=(False, False))
    m.cyl(B, (rx, 3.90625, rz), 0.5, 0.0625, 'y', 'dark', sides=12)
    if D:
        m.box(B, -0.75, 3.5, -2.0, -0.125, 3.875, -1.5, 'dark', faces={'+z': 'dark_r'})    # Ventilblock
        for x in (-0.5625, -0.3125):                                                        # Druckleitungen zum Zylinder
            m.pipe(B, (x, 3.6875, -1.5), (x, 3.6875, rz - 0.40), 0.0625, 'steel', flange=(True, True))
        # Steigleitung vom Aggregat: Pumpe -> seitlich am Staender hoch -> Ventilblock
        m.pipe(B, (-2.6875, 1.3125, -1.875), (-1.6875, 1.3125, -1.875), 0.0625, 'steel', flange=(True, False))
        m.box(B, -1.75, 1.1875, -2.0, -1.5, 1.4375, -1.75, 'dark')
        m.pipe(B, (-1.625, 1.4375, -1.875), (-1.625, 3.5625, -1.875), 0.0625, 'steel', flange=(False, False))
        m.box(B, -1.75, 3.5625, -2.0, -1.5, 3.8125, -1.75, 'dark')
        m.pipe(B, (-1.5, 3.6875, -1.875), (-0.75, 3.6875, -1.875), 0.0625, 'steel', flange=(False, True))
        for y in (2.0, 2.875):                                                              # Rohrschellen
            m.box(B, -1.75, y, -1.9375, -1.5, y + 0.0625, -1.8125, 'dark')

    # Laser-Resonator auf dem Arm (Strahl laeuft im Arm nach vorn)
    m.box(B, 0.125, 3.5, -2.125, 1.25, 3.9375, -0.5, 'dark', faces={'+x': 'dark_l', '-x': 'dark_l', '+z': 'dark_r'})
    if D:
        m.box(B, 0.25, 3.9375, -2.0, 1.125, 4.0, -0.625, 'steel')                           # Wartungsdeckel

    # ═══ 2. Tisch: Stahlplatte durch die Kehle, Fluegel auf geschweissten Gestellen ═══
    m.box(B, -4.4375, 0.875, -1.375, 4.4375, 1.0625, 1.4375, 'steel', top='table', bottom='dark')
    for sx in (-1, 1):
        for x in (sx * 2.5, sx * 4.25):
            for z in (-1.1875, 1.1875):
                m.box(B, x - 0.0625, 0.0625, z - 0.0625, x + 0.0625, 0.875, z + 0.0625, 'dark')   # Beine
                if D:
                    m.box(B, x - 0.125, 0, z - 0.125, x + 0.125, 0.0625, z + 0.125, 'steel')       # Fussplatten
        a0, a1 = sorted((sx * 1.75, sx * 4.1875))
        m.box(B, a0, 0.6875, -0.125, a1, 0.875, 0.125, 'dark')                              # Laengstraeger
        if D:
            b0, b1 = sorted((sx * 2.5625, sx * 4.1875))
            for z in (-1.1875, 1.1875):
                m.box(B, b0, 0.25, z - 0.03125, b1, 0.3125, z + 0.03125, 'dark')            # Laengsstreben
            for x in (sx * 2.5, sx * 4.25):
                m.box(B, x - 0.03125, 0.25, -1.125, x + 0.03125, 0.3125, 1.125, 'dark')     # Querstreben
                m.box(B, x - 0.03125, 0.75, -1.125, x + 0.03125, 0.875, 1.125, 'dark')      # Quertraeger

    # Koordinatenfuehrung: Schiene reitet auf der Tischplatte, faehrt in Z
    C = 'Carriage'
    m.box(C, -3.9375, 1.0625, 1.125, 3.9375, 1.25, 1.375, 'steel', faces={'+z': 'steel_r'})
    for sx in (-1, 1):
        a, b = sorted((sx * 3.9375, sx * 4.1875))
        m.box(C, a, 1.0625, 1.0625, b, 1.3125, 1.4375, 'dark')                              # Endbloecke
    if D:
        m.cyl(C, (3.6875, 1.375, 1.25), 0.125, 0.375, 'x', 'motor', sides=8, cap='dark')    # Vorschubmotor
        m.box(C, 3.5, 1.25, 1.1875, 3.875, 1.3125, 1.3125, 'dark')                          # Motorfuss
    for x in (-0.875, -0.125, 0.625):
        m.box('Clamps', x - 0.125, 1.0625, 1.0, x + 0.125, 1.25, 1.125, 'dark')             # Pratzenkoerper
        m.box('Clamps', x - 0.09375, 1.125, 0.875, x + 0.09375, 1.1875, 1.0, 'steel')       # obere Backe
    m.box('Sheet', SHEET_CX - SHEET_X / 2, 1.0625, -1.0, SHEET_CX + SHEET_X / 2, 1.125, 1.0, 'sheet')

    # ═══ 3. Hydraulikaggregat hinten links: Tank, Motor, Pumpe ═══
    m.box(B, -4.375, 0, -2.4375, -2.0625, 1.0, -1.625, 'steel', faces={'+z': 'steel_r', '-z': 'steel_r'})
    m.cyl(B, (-3.6875, 1.3125, -2.0), 0.3125, 1.0, 'x', 'motor', sides=12, cap='dark')      # E-Motor
    if D:
        m.box(B, -4.0625, 1.0, -2.25, -3.3125, 1.0625, -1.75, 'dark')                       # Motorfuss
        m.box(B, -3.1875, 1.0, -2.25, -2.6875, 1.5625, -1.75, 'dark')                       # Pumpe
        m.cyl(B, (-4.1875, 1.0625, -2.25), 0.125, 0.125, 'y', 'dark', sides=8)              # Einfuellstutzen
        m.cyl(B, (-2.5, 0.625, -1.59375), 0.125, 0.0625, 'z', 'dark', sides=8, cap='gauge')  # Manometer vorn
        # Rueckseite: Oelstandsanzeige und Ablasshahn
        m.box(B, -3.0, 0.3125, -2.5, -2.875, 0.8125, -2.4375, 'light')
        m.box(B, -3.75, 0.125, -2.5, -3.5625, 0.25, -2.4375, 'dark')

    # ═══ 4. Schaltschrank und Kuehler hinten rechts, Gasflaschen fuer den Laser ═══
    m.box(B, 2.0625, 0, -2.4375, 3.5, 2.1875, -1.625, 'steel', faces={'+z': 'cabinet', '-z': 'cab_back', '+x': 'steel_l'})
    m.box(B, 3.5625, 0, -2.4375, 4.375, 1.875, -1.625, 'dark', faces={'+z': 'dark_l', '+x': 'dark_l', '-z': 'dark_l'})   # Kuehler
    if D:
        m.cyl(B, (3.96875, 1.90625, -2.03125), 0.3125, 0.0625, 'y', 'steel', sides=12, cap='fan')        # Luefter
        m.box(B, 3.5, 0.25, -2.25, 3.5625, 0.375, -1.875, 'black')                                      # Kuehlschlaeuche
        m.cyl(B, (2.3125, 2.25, -1.875), 0.0625, 0.125, 'y', 'lamp_r', sides=8)                          # Stoerlampe
        m.box(B, 1.375, 1.75, -2.0, 2.0625, 1.875, -1.875, 'black')                                     # Kabelkanal zum Staender
    for x in (5.0, 5.4375, 5.875):
        m.cyl(B, (x, 0.6875, -2.0), 0.1875, 1.375, 'y', 'steel', sides=8)                   # Flasche
        if D:
            m.cyl(B, (x, 1.4375, -2.0), 0.125, 0.125, 'y', 'dark', sides=8)                 # Schulter
            m.cyl(B, (x, 1.59375, -2.0), 0.0625, 0.1875, 'y', 'chrome', sides=8)            # Ventil
    if D:
        m.pipe(B, (6.0625, 1.625, -2.0), (4.375, 1.625, -2.0), 0.03125, 'chrome', flange=(False, False))  # Sammelleitung
        m.box(B, 4.75, 0, -2.375, 6.125, 0.0625, -1.625, 'dark')                            # Flaschenboden
        m.box(B, 4.75, 0.0625, -2.375, 4.8125, 1.125, -2.3125, 'dark')                      # Gestellpfosten
        m.box(B, 6.0625, 0.0625, -2.375, 6.125, 1.125, -2.3125, 'dark')
        m.box(B, 4.75, 1.0, -2.3125, 4.8125, 1.0625, -1.8125, 'dark')                       # Buegel
        m.box(B, 6.0625, 1.0, -2.3125, 6.125, 1.0625, -1.8125, 'dark')
        m.box(B, 4.75, 1.0, -1.8125, 6.125, 1.0625, -1.75, 'dark')                          # Sicherungsbuegel vorn

    # ═══ 4b. Rueckseite des Rahmens: Druckspeicher, Wartungsklappe, Abluft, Kabelkanal ═══
    if D:
        m.box(B, -1.125, 0.875, -2.5, -0.25, 1.0, -2.25, 'dark')                            # Konsole der Druckspeicher
        for x in (-0.875, -0.5):
            m.cyl(B, (x, 1.625, -2.375), 0.125, 1.25, 'y', 'steel', sides=8, caps=(False, False))   # Druckspeicher
        m.box(B, -1.125, 2.25, -2.5, -0.25, 2.375, -2.25, 'dark')                           # Verteiler oben
        m.pipe(B, (-0.6875, 2.375, -2.375), (-0.6875, 3.5, -2.375), 0.0625, 'steel', flange=(False, False))  # zum Ventilblock
        m.box(B, -0.8125, 3.5, -2.5, -0.5625, 3.75, -2.0, 'dark')                           # Winkelstueck in den Ventilblock
        m.box(B, 0.0, 1.0, -2.3125, 1.125, 2.0, -2.25, 'green_r')                           # Wartungsklappe
        m.box(B, 0.9375, 1.4375, -2.375, 1.0, 1.625, -2.3125, 'dark')                       # Griff
        m.box(B, 0.125, 2.5, -2.3125, 1.125, 3.25, -2.25, 'dark_l')                         # Abluftgitter des Resonators
        m.box(B, -2.0625, 0, -2.5, 2.0625, 0.125, -2.375, 'black')                          # Kabelkanal am Boden: Aggregat - Schrank

    # ═══ 5. Portale: niedriger als die Presse, Laufbalken greifen seitlich in den Oberarm ═══
    GY = 3.0                                                                                # Mitte der Laufbalken
    for sx in (-1, 1):
        X = sx * 7.125
        for z in (-2.125, 2.0):
            m.ibeam_v(B, X, z, 0.0625, GY - 0.1875, s=0.375, mat='steel', along='z')
            if D:
                m.box(B, X - 0.3125, 0, z - 0.3125, X + 0.3125, 0.0625, z + 0.3125, 'steel')   # Fussplatte
        m.ibeam_h(B, 'z', -2.375, 2.25, GY, X, s=0.375, mat='steel')                        # Querhaupt
        a0, a1 = sorted((sx * 1.5, sx * 6.9375))
        m.ibeam_h(B, 'x', a0, a1, GY, -0.125, s=0.375, mat='steel')                         # Laufbalken
        c0, c1 = sorted((sx * 1.375, sx * 1.5))
        m.box(B, c0, GY - 0.3125, -0.375, c1, GY + 0.3125, 0.125, 'green')                  # Anschlussplatte am Arm
        if D:
            for z, d in ((-2.125 + 0.1875, 1), (2.0 - 0.1875, -1)):                         # Knotenbleche
                tri = [(z, GY - 0.1875), (z + d * 0.5, GY - 0.1875), (z, GY - 0.6875)]
                if d < 0:
                    tri = [tri[1], tri[0], tri[2]]
                m.prism(B, tri, 'x', X, X + 0.0625, 'steel')
    if D:
        m.box(B, 1.75, GY + 0.1875, -0.25, 6.75, GY + 0.3125, 0.0, 'tray')                  # Kabelrinne rechts
        m.cyl(B, (7.125, GY + 0.375, -0.125), 0.1875, 0.5, 'z', 'motor', sides=8, cap='dark')   # Fahrmotor
        m.box(B, 6.9375, GY + 0.1875, -0.3125, 7.3125, GY + 0.25, 0.0625, 'dark')

    # Belader (links). Drei Gruppen, damit der Renderer Fahren und Heben trennen kann:
    #   Loader      = Laufkatze mit Mastfuehrung (faehrt X)
    #   LoaderLift  = Hubmast, Saugrahmen, Sauger (faehrt X mit der Katze und zusaetzlich Y)
    #   LoaderSheet = Blechtafel an den Saugern (wie LoaderLift, nur sichtbar waehrend des Tragens)
    L, LL = 'Loader', 'LoaderLift'
    x = LOADER_X
    m.box(L, x - 0.3125, GY - 0.375, -0.4375, x + 0.3125, GY - 0.25, 0.1875, 'steel')       # Katze unter dem Balken
    if D:
        m.box(L, x - 0.3125, GY - 0.25, -0.4375, x + 0.3125, GY + 0.25, -0.375, 'steel')    # Wangen umgreifen den Balken
        m.box(L, x - 0.3125, GY - 0.25, 0.125, x + 0.3125, GY + 0.25, 0.1875, 'steel')
    m.box(L, x - 0.125, GY - 0.75, 0.1875, x + 0.125, GY + 0.25, 0.4375, 'dark')            # Mastfuehrung vor dem Balken
    m.box(LL, x - 0.0625, 1.6875, 0.25, x + 0.0625, 3.5, 0.375, 'chrome')                   # Hubmast (laeuft durch die Fuehrung)
    m.box(LL, x - 0.875, 1.5625, 0.25, x + 0.875, 1.6875, 0.375, 'steel')                   # Saugtraverse X
    m.box(LL, x - 0.0625, 1.5, -0.875, x + 0.0625, 1.625, 0.875, 'steel')                   # Saugtraverse Z
    if D:
        for dx, z in ((-0.75, 0.3125), (0.75, 0.3125), (-0.375, 0.3125), (0.375, 0.3125), (0, -0.75), (0, 0.75)):
            m.cyl(LL, (x + dx, 1.4375, z), 0.0625, 0.125, 'y', 'black', sides=8)            # Sauger, Unterkante 1.375
    m.box('LoaderSheet', x - SHEET_X / 2, 1.3125, -1.0, x + SHEET_X / 2, 1.375, 1.0, 'sheet')
    # Blechstapel auf Palette. Stack ist eine eigene Gruppe: Fuellstand per Y-Skalierung um y = STACK_Y0.
    m.box(B, -6.875, 0, -1.125, -4.4375, 0.125, 1.125, 'wood')
    m.box('Stack', x - SHEET_X / 2, STACK_Y0, -1.0, x + SHEET_X / 2, STACK_Y0 + STACK_H, 1.0, 'stack')

    # Entlader (rechts): Laufkatze, Teleskopmast, Greiferbalken mit Fingern
    U = 'Unloader'
    x = UNLOADER_X
    m.box(U, x - 0.3125, GY - 0.375, -0.4375, x + 0.3125, GY - 0.25, 0.1875, 'steel')
    if D:
        m.box(U, x - 0.3125, GY - 0.25, -0.4375, x + 0.3125, GY + 0.25, -0.375, 'steel')
        m.box(U, x - 0.3125, GY - 0.25, 0.125, x + 0.3125, GY + 0.25, 0.1875, 'steel')
    m.box(U, x - 0.125, 1.9375, -0.25, x + 0.125, GY - 0.375, 0.0, 'dark')                  # Mast aussen
    m.box(U, x - 0.0625, 1.5625, -0.1875, x + 0.0625, 1.9375, -0.0625, 'chrome')            # Mast innen
    m.box(U, x - 0.125, 1.4375, -0.875, x + 0.125, 1.5625, 0.625, 'steel')                  # Greiferbalken
    if D:
        for z in (-0.8125, 0.5625):
            for dx in (-0.09375, 0.09375):
                m.box(U, x + dx - 0.03125, 1.1875, z - 0.0625, x + dx + 0.03125, 1.4375, z + 0.0625, 'dark')  # Finger
    # Teilekiste unter dem Entlader
    m.box(B, 4.875, 0.125, -1.125, 6.5, 0.875, 1.125, 'steel', top='bin', faces={'+z': 'steel_r', '-z': 'steel_r'})
    for z in (-0.875, 0.875):
        m.box(B, 4.875, 0, z - 0.125, 6.5, 0.125, z + 0.125, 'dark')                        # Kufen

    # ═══ 6. Bedienpult vorn rechts, Schrottkiste mit Rutsche vorn ═══
    m.box(B, 3.875, 0, 1.9375, 4.375, 1.0, 2.375, 'dark', faces={'+z': 'dark_l'})
    m.prism(B, [(1.9375, 1.0), (2.375, 1.0), (2.375, 1.125), (1.9375, 1.4375)], 'x', 3.875, 4.375, 'dark',
            sides={2: 'panel'}, skip=(0,))
    if D:
        m.box(B, 4.0625, 0, 1.4375, 4.1875, 0.0625, 1.9375, 'black')                        # Kabel zum Tisch
        m.cyl(B, (4.25, 1.4375 + 0.0625, 2.0), 0.0625, 0.125, 'y', 'lamp_g', sides=8)       # Betriebslampe
    m.box(B, -0.75, 0, 1.5, 0.75, 0.5, 2.25, 'steel', top='bin', faces={'+z': 'steel_r'})   # Schrottkiste
    if D:
        m.prism(B, [(0.8125, 0.75), (0.8125, 0.8125), (1.625, 0.5625), (1.625, 0.5)], 'x', -0.5, 0.5, 'steel')  # Rutsche
    return m


# ───────────────────────────── Blender ─────────────────────────────


def to_blender(p):
    """Modell (Y oben, Front +Z) -> Blender (Z oben, Front -Y)."""
    return (p[0], -p[2], p[1])


def normal(v):
    n = [0.0, 0.0, 0.0]
    for i in range(len(v)):
        a, b = v[i], v[(i + 1) % len(v)]
        n[0] += (a[1] - b[1]) * (a[2] + b[2])
        n[1] += (a[2] - b[2]) * (a[0] + b[0])
        n[2] += (a[0] - b[0]) * (a[1] + b[1])
    return n


def paint_atlas(model, W, H):
    import numpy as np
    img = np.zeros((H, W, 4), dtype=np.float32)
    for i in model.islands.values():
        fn = PAINTERS[i.mat]
        for y in range(i.h):
            for x in range(i.w):
                c = fn(i, x, y)
                img[i.y + y, i.x + x] = (c[0] / 255, c[1] / 255, c[2] / 255, 1.0)
    return img


def make_material(name, img):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get('Principled BSDF')
    tex = nt.nodes.new('ShaderNodeTexImage')
    tex.image = img
    tex.interpolation = 'Closest'
    nt.links.new(tex.outputs['Color'], bsdf.inputs['Base Color'])
    bsdf.inputs['Roughness'].default_value = 0.9
    nt.nodes.active = tex
    return mat


def mesh_objects(model, mat, W, H, col):
    objs = {}
    parts = {}
    for f in model.faces:
        parts.setdefault(f['part'], []).append(f)
    for part, faces in parts.items():
        me = bpy.data.meshes.new(part)
        bm = bmesh.new()
        uvl = bm.loops.layers.uv.new('UVMap')
        for f in faces:
            verts, uv, hint = f['verts'], f['uv'], f['hint']
            isl = model.islands.get(f['key'])
            n = normal(verts)
            mid = [sum(v[k] for v in verts) / len(verts) for k in range(3)]
            if sum(n[k] * (mid[k] - hint[k]) for k in range(3)) < 0:
                verts, uv = verts[::-1], uv[::-1]
            bv = [bm.verts.new(to_blender(v)) for v in verts]
            face = bm.faces.new(bv)
            if isl:
                for loop, (u, v) in zip(face.loops, uv):
                    loop[uvl].uv = ((isl.x + u) / W, 1.0 - (isl.y + isl.h - v) / H)
        bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)
        bm.normal_update()
        bm.to_mesh(me)
        bm.free()
        ob = bpy.data.objects.new(part, me)
        if mat:
            me.materials.append(mat)
        col.objects.link(ob)
        objs[part] = ob
    return objs


def setup_scene(res=(1400, 700)):
    scn = bpy.context.scene
    scn.render.engine = 'BLENDER_WORKBENCH'
    sh_ = scn.display.shading
    sh_.light = 'STUDIO'
    sh_.color_type = 'TEXTURE'
    sh_.show_shadows = True
    sh_.show_cavity = False
    scn.display.shadow_shift = 0.1
    scn.render.resolution_x, scn.render.resolution_y = res
    scn.render.film_transparent = False
    world = bpy.data.worlds.new('World')
    scn.world = world
    world.color = (0.42, 0.44, 0.47)
    scn.view_settings.view_transform = 'Standard'
    scn.view_settings.exposure = 0.7
    me = bpy.data.meshes.new('Boden')
    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=1, y_segments=1, size=40)
    bm.to_mesh(me)
    bm.free()
    gm = bpy.data.materials.new('boden')
    gm.diffuse_color = (0.42, 0.44, 0.47, 1)
    me.materials.append(gm)
    ground = bpy.data.objects.new('Boden', me)
    ground.location = (0, 0, -0.002)
    scn.collection.objects.link(ground)
    cam_data = bpy.data.cameras.new('Kamera')
    cam_data.type = 'ORTHO'
    cam_data.ortho_scale = 18.5
    cam = bpy.data.objects.new('Kamera', cam_data)
    scn.collection.objects.link(cam)
    scn.camera = cam
    return ground


def player_box():
    """Spieler 0,6 x 1,8 als Groessenvergleich (nur Vorschau, wird nicht exportiert)."""
    me = bpy.data.meshes.new('Spieler')
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    for v in bm.verts:
        v.co.x *= 0.6
        v.co.y *= 0.6
        v.co.z = (v.co.z + 0.5) * 1.8
    bm.to_mesh(me)
    bm.free()
    pm = bpy.data.materials.new('spieler')
    pm.diffuse_color = (0.75, 0.25, 0.2, 1)
    me.materials.append(pm)
    ob = bpy.data.objects.new('Spieler', me)
    ob.location = (2.9, -3.1, 0)        # vor dem Bedienpult
    bpy.context.scene.collection.objects.link(ob)
    return ob


def aim(cam, loc, target):
    import mathutils
    cam.location = loc
    d = mathutils.Vector(target) - mathutils.Vector(loc)
    cam.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()


VIEWS = {
    'front': ((10, -14, 9), (0, 0, 1.7), 18.5),
    'back': ((-10, 14, 9), (0, 0, 1.7), 18.5),
    'left': ((-13, -11, 7), (0, 0, 1.7), 18.5),
    'top': ((0, -0.01, 30), (0, 0, 0), 17.0),
    'ortho_front': ((0, -30, 2.0), (0, 0, 2.0), 17.0),
    'ortho_side': ((30, 0, 2.0), (0, 0, 2.0), 17.0),
    'close': ((5, -9, 5.5), (0, 0, 1.9), 8.5),
}


def render(view, path, res=None):
    scn = bpy.context.scene
    loc, tgt, scale = VIEWS[view]
    aim(scn.camera, loc, tgt)
    scn.camera.data.ortho_scale = scale
    if res:
        scn.render.resolution_x, scn.render.resolution_y = res
    scn.render.filepath = path
    bpy.ops.render.render(write_still=True)


def load_px(path):
    import numpy as np
    img = bpy.data.images.load(path)
    w, h = img.size
    a = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(a)
    a = a.reshape(h, w, 4)[::-1].copy()      # Zeile 0 = oben
    bpy.data.images.remove(img)
    return a


def save_px(arr, path):
    import numpy as np
    h, w = arr.shape[:2]
    img = bpy.data.images.new('out', w, h, alpha=True)
    img.pixels.foreach_set(np.ascontiguousarray(arr[::-1]).ravel())
    img.filepath_raw = path
    img.file_format = 'PNG'
    img.save()
    bpy.data.images.remove(img)


FONT = {
    'A': [".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"], 'L': ["X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"],
    'T': ["XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "..X.."], 'N': ["X...X", "XX..X", "X.X.X", "X..XX", "X...X", "X...X", "X...X"],
    'E': ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"], 'U': ["X...X", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."],
    'M': ["X...X", "XX.XX", "X.X.X", "X...X", "X...X", "X...X", "X...X"], 'O': [".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."],
    'D': ["XXXX.", "X...X", "X...X", "X...X", "X...X", "X...X", "XXXX."], 'V': ["X...X", "X...X", "X...X", "X...X", "X...X", ".X.X.", "..X.."],
    '3': ["XXXX.", "....X", "....X", ".XXX.", "....X", "....X", "XXXX."], 'I': ["XXX", ".X.", ".X.", ".X.", ".X.", ".X.", "XXX"],
    'G': [".XXXX", "X....", "X....", "X.XXX", "X...X", "X...X", ".XXX."], 'R': ["XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X"],
    'S': [".XXXX", "X....", "X....", ".XXX.", "....X", "....X", "XXXX."], 'P': ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."],
    'B': ["XXXX.", "X...X", "X...X", "XXXX.", "X...X", "X...X", "XXXX."], 'H': ["X...X", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"],
    'C': [".XXXX", "X....", "X....", "X....", "X....", "X....", ".XXXX"], 'K': ["X...X", "X..X.", "X.X..", "XX...", "X.X..", "X..X.", "X...X"],
    '1': ["..X..", ".XX..", "..X..", "..X..", "..X..", "..X..", ".XXX."], '2': [".XXX.", "X...X", "....X", "...X.", "..X..", ".X...", "XXXXX"],
    ' ': ["...", "...", "...", "...", "...", "...", "..."], '-': [".....", ".....", ".....", ".XXX.", ".....", ".....", "....."],
}


def stamp(arr, text, x0=12, y0=10, s=3):
    x = x0
    for ch in text:
        g = FONT[ch]
        for r, row in enumerate(g):
            for c, px in enumerate(row):
                if px == 'X':
                    arr[y0 + r * s:y0 + (r + 1) * s, x + c * s:x + (c + 1) * s] = (1, 1, 1, 1)
        x += (len(g[0]) + 1) * s


def import_old(path):
    before = set(bpy.data.objects)
    bpy.ops.wm.obj_import(filepath=path)
    new = [o for o in bpy.data.objects if o not in before]
    for o in new:
        for slot in o.material_slots:
            if slot.material and slot.material.use_nodes:
                for n in slot.material.node_tree.nodes:
                    if n.type == 'TEX_IMAGE':
                        n.interpolation = 'Closest'
                        slot.material.node_tree.nodes.active = n
    return new


def stats(model, objs, W, H, arr):
    """Messwerte fuer die Checkliste."""
    import colorsys
    lines = []
    tot = 0
    lo, hi = [9e9] * 3, [-9e9] * 3
    for part, ob in objs.items():
        n = len(ob.data.polygons)
        tot += n
        vs = [(v.co.x, v.co.z, -v.co.y) for v in ob.data.vertices]     # zurueck nach Modellkoordinaten
        plo = [min(v[k] for v in vs) for k in range(3)]
        phi = [max(v[k] for v in vs) for k in range(3)]
        for k in range(3):
            lo[k], hi[k] = min(lo[k], plo[k]), max(hi[k], phi[k])
        lines.append('%-9s %5d Flaechen   x %.3f..%.3f  y %.3f..%.3f  z %.3f..%.3f' % (part, n, plo[0], phi[0], plo[1], phi[1], plo[2], phi[2]))
    lines.append('Flaechen gesamt: %d' % tot)
    lines.append('Bounding-Box: %.3f x %.3f x %.3f (X x Y x Z), x %.3f..%.3f, z %.3f..%.3f' % (hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2], lo[0], hi[0], lo[2], hi[2]))
    # Texeldichte je Flaeche: sqrt(UV-Flaeche in px / Weltflaeche)
    dens = []
    for ob in objs.values():
        uvl = ob.data.uv_layers.active.data
        for p in ob.data.polygons:
            if p.area < 1e-9:
                continue
            uv = [uvl[i].uv for i in p.loop_indices]
            a = 0.0
            for i in range(len(uv)):
                u0, v0 = uv[i]
                u1, v1 = uv[(i + 1) % len(uv)]
                a += u0 * W * v1 * H - u1 * W * v0 * H
            dens.append(math.sqrt(abs(a) / 2 / p.area))
    dens.sort()
    med = dens[len(dens) // 2]
    off = sum(1 for d in dens if abs(d - 16) > 1.6)
    lines.append('Texeldichte px/Block: Median %.2f, Min %.2f, Max %.2f, Flaechen ausserhalb 16 +-10 %%: %d von %d' % (med, dens[0], dens[-1], off, len(dens)))
    # Farben und Saettigung (nur belegte Inselpixel)
    cols, sat, n = set(), 0.0, 0
    for i in model.islands.values():
        for y in range(i.h):
            for x in range(i.w):
                r, g, b, _ = arr[i.y + y, i.x + x]
                c = (int(round(r * 255)), int(round(g * 255)), int(round(b * 255)))
                cols.add(c)
                sat += colorsys.rgb_to_hsv(r, g, b)[1]
                n += 1
    lines.append('Atlas %dx%d, %d Inseln, %d Farben, mittlere Saettigung %.3f (ueber %d Inselpixel)' % (W, H, len(model.islands), len(cols), sat / n, n))
    return lines


def main():
    model = build(detail=not BLOCKOUT)
    dropped = model.cull()
    print('verdeckte Flaechen entfernt:', dropped)
    ov = model.coplanar_overlaps()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    col = bpy.data.collections.new(NAME)
    bpy.context.scene.collection.children.link(col)

    if BLOCKOUT:
        objs = mesh_objects(model, None, 1, 1, col)
        setup_scene((700, 380))
        player_box()
        scn = bpy.context.scene
        scn.display.shading.light = 'FLAT'
        scn.display.shading.color_type = 'SINGLE'
        scn.display.shading.single_color = (0.03, 0.03, 0.03)
        scn.display.shading.show_shadows = False
        scn.world.color = (0.9, 0.9, 0.9)
        bpy.data.objects['Boden'].hide_render = True
        import numpy as np
        tiles = []
        for v in ('ortho_front', 'ortho_side', 'top', 'front'):
            p = os.path.join(HERE, '_bo_%s.png' % v)
            render(v, p)
            tiles.append(load_px(p))
            os.remove(p)
        save_px(np.vstack([np.hstack(tiles[:2]), np.hstack(tiles[2:])]), os.path.join(HERE, 'blockout.png'))
        print('Blockout: %d Flaechen' % sum(len(o.data.polygons) for o in objs.values()))
        return

    height = model.pack(ATLAS_W)
    W, H = ATLAS_W, height + (-height) % 16      # Vielfaches von 16, sonst senkt der Block-Atlas die Mipmaps
    import numpy as np
    arr = paint_atlas(model, W, H)
    png = os.path.join(HERE, NAME + '.png')
    save_px(arr, png)
    img = bpy.data.images.load(png)
    img.name = NAME
    mat = make_material('default', img)
    objs = mesh_objects(model, mat, W, H, col)

    lines = stats(model, objs, W, H, arr)
    lines.append('verdeckte Flaechen entfernt: %d' % dropped)
    lines.append('deckungsgleiche Doppelflaechen (Flimmergefahr): %d' % len(ov))
    for a, b in ov[:40]:
        lines.append('   Achse %d Richtung %+d Ebene %.4f: %s/%s  [%.3f..%.3f, %.3f..%.3f] gegen [%.3f..%.3f, %.3f..%.3f]' % (
            a[0], a[1], a[2], a[3], b[3], a[5], a[6], a[7], a[8], b[5], b[6], b[7], b[8]))
    with open(os.path.join(HERE, 'messwerte.txt'), 'w', encoding='utf-8') as fh:
        fh.write('\n'.join(lines) + '\n')
    print('\n'.join(lines))

    for o in objs.values():
        o.select_set(True)
    bpy.ops.wm.obj_export(filepath=os.path.join(HERE, NAME + '.obj'), export_selected_objects=True,
                          forward_axis='NEGATIVE_Z', up_axis='Y', export_materials=True, export_normals=True,
                          export_uv=True, export_triangulated_mesh=False, path_mode='RELATIVE')
    for o in objs.values():
        o.select_set(False)
    # Der Lader des Mods liest Ka als Eigenleuchten: Ka muss 0 sein (Hinweis von Aros)
    mtl = os.path.join(HERE, NAME + '.mtl')
    with open(mtl, encoding='utf-8') as fh:
        txt = fh.read()
    import re
    txt = re.sub(r'(?m)^Ka .*$', 'Ka 0.000000 0.000000 0.000000', txt)
    with open(mtl, 'w', encoding='utf-8', newline='\n') as fh:
        fh.write(txt)

    setup_scene()
    pl = player_box()
    if 'LoaderSheet' in objs:
        objs['LoaderSheet'].hide_render = True      # nur waehrend des Tragens sichtbar
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(HERE, NAME + '.blend'))
    if '--no-render' in ARGS:
        return
    for v in ('front', 'back', 'left', 'top', 'close'):
        render(v, os.path.join(HERE, 'preview_%s.png' % v), (1400, 700))

    if '--no-compare' in ARGS:
        return
    p = os.path.join(HERE, '_cmp.png')

    def show_new(on):
        for k, o in objs.items():
            o.hide_render = (not on) or k == 'LoaderSheet'

    def shot(label, view='front', res=(1400, 620)):
        render(view, p, res)
        a = load_px(p)
        stamp(a, label)
        return a

    # 1) Runde 1 gegen Runde 2: gleiche Kamera, gleiches Licht
    panels = []
    show_new(False)
    old = import_old(os.path.join(HERE, 'runde1', 'pl5000.obj'))
    for o in old:
        if o.name.startswith('LoaderSheet'):
            o.hide_render = True
    panels.append(shot('RUNDE 1'))
    panels.append(shot('RUNDE 1 HINTEN', 'back'))
    for o in old:
        bpy.data.objects.remove(o, do_unlink=True)
    show_new(True)
    panels.insert(1, shot('RUNDE 2'))
    panels.append(shot('RUNDE 2 HINTEN', 'back'))
    save_px(np.vstack(panels), os.path.join(HERE, 'compare_runde1_runde2.png'))

    # 2) Neben Original-Modellen aus HBM's NTM (nur Vorschau, nichts davon wird exportiert)
    if os.path.isdir(ORIG):
        pl.hide_render = True
        x = 9.0
        for name in ('chemical_plant', 'assembly_machine', 'mining_drill'):
            new = import_old(os.path.join(ORIG, 'models', 'machines', name + '.obj'))
            img = bpy.data.images.load(os.path.join(ORIG, 'textures', 'models', 'machines', name + '.png'))
            mt = make_material('orig_' + name, img)
            w = 7.0 if name == 'mining_drill' else 3.0
            for o in new:
                o.data.materials.clear()
                o.data.materials.append(mt)
                o.location = (x + w / 2, 0.0, 0.5 if name == 'mining_drill' else 0.0)
            x += w + 1.0
        VIEWS['orig'] = ((16, -14, 9), (6, 0, 2.2), 33.0)
        a = shot('NEU - ORIGINAL HBM', 'orig', (1600, 700))
        save_px(a, os.path.join(HERE, 'compare_original.png'))
    os.remove(p)


if __name__ == '__main__':
    main()
