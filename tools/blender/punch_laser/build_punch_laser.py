"""PL-5000 Stanz-Laser-Zentrum - Blender-Baukasten im HBM-Stil (v3).

Aufruf:  G:\\blender.exe --background --factory-startup --python build_punch_laser.py
Erzeugt neben diesem Skript:
  punch_laser.blend   - bearbeitbare Szene (ein Objekt je Gruppe, Material "default" mit Pixel-Atlas)
  punch_laser.obj/.mtl, punch_laser.png  - Export fuer den Mod (1 Einheit = 1 Block, Y oben, Ursprung = Mitte unten)
  preview_front.png / preview_back.png / preview_compare.png

v3 = HBM-Formensprache statt Fotokopie: EINE Maschine auf dickem Sockel, keine Deko-Kleinteile.
  - gelber C-Rahmen aus zwei Pressen-Wangen (einzige Akzentfarbe, wie HBMs Kompressor/Lichtbogenofen)
  - Hydraulikzylinder oben mit geriffelten Schlaeuchen im Bogen zum Hydraulikaggregat hinten
  - Laserresonator als liegendes Rohr mit Kuehlringen auf dem Oberarm, Strahlrohr mit Flanschen zum Kopf
  - Belader: Doppel-T-Portal mit Laufbalken, Energiekette, Sauggreifer ueber dem Blechstapel
  - Entladung: Rutsche in eine Teilekiste; Schaltschrank mit Signalsaeule; Handrad am Aggregat
Grundflaeche 7 x 5 (Breite X x Tiefe Z), Hoehe ~4.6. Front = +Z (Bedienseite).
Gruppen: Body, Carriage (Z), Clamps + Sheet (mit Carriage, zusaetzlich X), Ram (Y), Laser, Loader (X/Y), Glow.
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
ATLAS_W = 352

# Drehpunkte / Bewegungsachsen fuer den Renderer (x, z)
RAM_AXIS = (-0.5, 0.25)
LASER_AXIS = (0.45, 0.25)
LOADER_X = -2.78

# ───────────────────────────── Malerei (HBM-Pixelstil) ─────────────────────────────


def cl(v): return max(0, min(255, int(round(v))))
def sh(c, f): return tuple(cl(x * f) for x in c[:3])
def add(c, d): return tuple(cl(x + d) for x in c[:3])


def grime(isl, y):
    """Schmutz: Seitenflaechen nach unten dunkler."""
    if isl.kind == 'side' and isl.h > 4:
        return 1.0 - 0.14 * (y / isl.h) ** 1.6
    return 1.0


def hbm(base, panels=True, rivets=False, seams=0):
    """HBM-Malweise: koerniges Pixelrauschen (+-4), 1-px-Kontur, Lichtkante oben, eingelassenes Paneel auf grossen
    Flaechen, Nietreihen nur an Naehten, Schmutz nach unten. Zylinder: Licht als senkrechte Baender."""
    def f(isl, x, y, rng):
        w, h = isl.w, isl.h
        g = rng.randint(-4, 4)
        if rng.random() < 0.025:
            g -= 12
        if isl.kind == 'mantle':
            k = 0.64 + 0.46 * math.sin(math.pi * (x + 0.5) / w)
            if y == 0 or y == h - 1:
                return sh(base, 0.56)
            return add(sh(base, k), g)
        if isl.kind == 'cap':
            cx, cy = (w - 1) / 2, (h - 1) / 2
            if (x - cx) ** 2 + (y - cy) ** 2 > (w / 2 - 1.2) ** 2:
                return sh(base, 0.58)
            return add(sh(base, 0.9), g)
        gm = grime(isl, y)
        if x == 0 or y == 0 or x == w - 1 or y == h - 1:
            return sh(base, 0.55)
        if isl.kind == 'side' and y == 1:
            return add(base, 14 + g)
        if seams and x % seams == 0:
            return sh(base, 0.6 * gm)
        if seams and x % seams == 1:
            return add(sh(base, gm), 10)
        if rivets and w >= 16 and (y == 2 or y == h - 3) and x % 5 == 2:
            return add(sh(base, gm), 28)
        if rivets and w >= 16 and (y == 3 or y == h - 2) and x % 5 == 3:
            return sh(base, 0.62 * gm)
        if panels and w >= 14 and h >= 12:
            ins = 3 if not rivets else 5
            d = min(x, y, w - 1 - x, h - 1 - y)
            if d == ins:
                return sh(base, 0.64 * gm)
            if d == ins + 1:
                return add(sh(base, gm), 12) if (x == ins + 1 or y == ins + 1) else sh(base, 0.82 * gm)
        return add(sh(base, gm), g)
    return f


STEEL_L = (128, 128, 130)
STEEL = (104, 104, 107)
STEEL_D = (80, 80, 83)
FRAME = (58, 58, 62)
PLINTH = (72, 64, 60)
CHROME = (166, 168, 172)
YELLOW = (230, 162, 14)
RUBBER = (34, 34, 38)


def deck(isl, x, y, rng):
    """Dunkler Stahlboden: Platten mit Fugen, Ecknieten."""
    c = (84, 82, 84)
    g = rng.randint(-4, 4)
    if rng.random() < 0.03: g -= 10
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.58)
    lx, ly = x % 16, y % 16
    if lx == 15 or ly == 15: return sh(c, 0.6)
    if lx == 0 or ly == 0: return add(c, 9)
    if (lx, ly) in ((2, 2), (13, 2), (2, 13), (13, 13)): return add(c, 22)
    return add(c, g)


def frame(isl, x, y, rng):
    c = FRAME
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.58)
    return add(c, rng.randint(-4, 4))


def rail(isl, x, y, rng):
    if isl.kind == 'top' and 0 < x < isl.w - 1 and 0 < y < isl.h - 1:
        return add((150, 150, 154), rng.randint(-8, 4))
    return frame(isl, x, y, rng)


def brush(isl, x, y, rng):
    """Buerstentisch: fast schwarz, versetzte Buerstenpunkte, Segmentfugen."""
    c = (36, 36, 40)
    if isl.kind != 'top':
        return frame(isl, x, y, rng)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (90, 90, 94)
    if x % 16 == 0: return (20, 20, 22)
    if y % 3 == 1 and (x + (y // 3) % 2 * 2) % 4 == 0:
        return (70, 70, 76) if rng.random() > 0.25 else (54, 54, 58)
    return add(c, rng.randint(-3, 3))


def sheet(isl, x, y, rng):
    """Blechtafel: links Stanzlochfeld, rechts ausgelaserte Kontur mit Anlauffarbe."""
    c = (140, 142, 146)
    if isl.kind != 'top':
        return sh(c, 0.7)
    w, h = isl.w, isl.h
    g = rng.randint(-4, 4)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.62)
    if 3 <= x < w * 0.42 and 3 <= y < h - 3:
        if (x - 3) % 5 in (1, 2) and (y - 3) % 5 in (1, 2): return (26, 26, 30)
    x0, x1, y0, y1 = int(w * 0.52), w - 5, 4, h - 5
    if (x in (x0, x1) and y0 <= y <= y1) or (y in (y0, y1) and x0 <= x <= x1): return (34, 32, 30)
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, min(x1 - x0, y1 - y0) / 4
    if abs(math.hypot(x - cx, y - cy) - r) < 0.6: return (34, 32, 30)
    if x0 - 1 <= x <= x1 + 1 and y0 - 1 <= y <= y1 + 1 and rng.random() < 0.2: return (150, 130, 100)
    return add(c, g)


def stack(isl, x, y, rng):
    """Blechstapel: Seiten mit Lagenfugen, oben glatte Tafel."""
    c = (132, 134, 138)
    if isl.kind == 'side':
        if x == 0 or x == isl.w - 1: return sh(c, 0.6)
        return sh(c, 0.58) if y % 2 == 0 else add(c, rng.randint(-6, 6))
    return sheet(isl, x, y, rng) if isl.w > 10 else add(c, rng.randint(-4, 4))


def louver(isl, x, y, rng):
    if isl.kind != 'side':
        return frame(isl, x, y, rng)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (28, 28, 32)
    if y % 2 == 0: return (18, 18, 22)
    return add((60, 60, 66), rng.randint(-4, 4))


def vent(isl, x, y, rng):
    c = STEEL_D
    if x < 2 or y < 2 or x >= isl.w - 2 or y >= isl.h - 2:
        return sh(c, 0.58) if (x in (0, isl.w - 1) or y in (0, isl.h - 1)) else add(c, rng.randint(-4, 4))
    return (24, 24, 28) if y % 2 == 0 else add((70, 70, 76), rng.randint(-4, 4))


def fan(isl, x, y, rng):
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = min(w, h) / 2 - 1.2
    if r > R: return sh(STEEL_D, 0.58)
    if r < 1.6: return (110, 110, 116)
    a = math.atan2(y - cy, x - cx)
    if (a / (2 * math.pi) * 6 + r * 0.08) % 1 < 0.35: return (86, 86, 92)
    return (20, 20, 24)


def flange(isl, x, y, rng):
    """Flansch von vorn: Schraubenkranz."""
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = w / 2
    if r > R - 1.2: return sh(STEEL_D, 0.58)
    if abs(r - (R - 2.2)) < 0.8:
        a = math.atan2(y - cy, x - cx)
        if (a / (2 * math.pi) * 8) % 1 < 0.22: return (156, 156, 162)
    return add(sh(STEEL_D, 0.95), rng.randint(-4, 4))


def wheel(isl, x, y, rng):
    """Handrad (Cutout): roter Ring, Speichen, Nabe; Rest durchsichtig."""
    red = (200, 34, 30)
    if isl.kind == 'mantle':
        return sh(red, 0.75)
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = w / 2
    if R - 1.6 <= r <= R - 0.2: return add(red, rng.randint(-8, 8))
    if r < 1.3: return (60, 60, 64)
    if r < R - 1.6 and (abs(x - cx) < 0.6 or abs(y - cy) < 0.6): return sh(red, 0.8)
    return (0, 0, 0, 0)


def console(isl, x, y, rng):
    """Schaltschrank-Doppeltuer mit Bildschirm, Lampen, Schaltern, Griffen."""
    c = STEEL
    w, h = isl.w, isl.h
    if isl.kind != 'side' or w < 12 or h < 14:
        return hbm(c)(isl, x, y, rng)
    gm = grime(isl, y)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.55)
    if x == w // 2: return sh(c, 0.6)
    if 3 <= x < w // 2 - 2 and 4 <= y < 11:
        if x == 3 or y == 4: return (18, 22, 20)
        return (60, 200, 104) if (x * 3 + y) % 7 == 0 else (16, 62, 32)
    for i, col in enumerate(((220, 40, 30), (236, 190, 40), (60, 210, 80))):
        if (x, y) == (w // 2 + 3 + i * 3, 5): return col
        if (x, y) == (w // 2 + 3 + i * 3, 6): return sh(col, 0.55)
    if y == 13 and x % 3 == 1 and w // 2 + 2 < x < w - 2: return (28, 28, 32)
    if x in (w // 2 - 2, w // 2 + 2) and h // 2 <= y <= h // 2 + 4: return (32, 32, 36)
    if y >= h - 7 and 3 <= x < w // 2 - 2 and y % 2 == 0: return sh(c, 0.55)
    return add(sh(c, gm), rng.randint(-4, 4))


def pult(isl, x, y, rng):
    """Bedienpult: Bildschirm + Not-Aus."""
    if isl.kind != 'side':
        return hbm(STEEL_D)(isl, x, y, rng)
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(STEEL_D, 0.55)
    if 2 <= x < w - 5 and 2 <= y < h - 2:
        return (60, 200, 104) if (x + y * 2) % 5 == 0 else (16, 62, 32)
    if w - 4 <= x <= w - 2 and h // 2 - 1 <= y <= h // 2: return (210, 30, 26)
    return add(STEEL_D, rng.randint(-4, 4))


def chain(isl, x, y, rng):
    c = (40, 40, 44)
    if x == 0 or x == isl.w - 1: return (20, 20, 22)
    if y == 0 or y == isl.h - 1: return (26, 26, 28)
    if isl.kind == 'side' and (x, y) in ((2, isl.h // 2), (isl.w - 3, isl.h // 2)): return (120, 120, 126)
    return add(c, rng.randint(-4, 4))


def bin_top(isl, x, y, rng):
    """Teilekiste von oben: Rand, dunkles Inneres mit ausgestanzten Teilen."""
    w, h = isl.w, isl.h
    if x < 2 or y < 2 or x >= w - 2 or y >= h - 2:
        return sh(FRAME, 0.6) if (x in (0, w - 1) or y in (0, h - 1)) else add(FRAME, 14)
    if rng.random() < 0.22: return (150, 152, 156) if rng.random() > 0.4 else (104, 106, 110)
    return (20, 20, 24)


def tool(isl, x, y, rng):
    if isl.kind == 'cap':
        cx, cy = (isl.w - 1) / 2, (isl.h - 1) / 2
        return (26, 26, 30) if math.hypot(x - cx, y - cy) < isl.w / 4 else (150, 152, 156)
    return hbm(STEEL_D, panels=False)(isl, x, y, rng)


def glow(isl, x, y, rng):
    cx, cy = (isl.w - 1) / 2, (isl.h - 1) / 2
    d = math.hypot(x - cx, y - cy) / max(1, min(isl.w, isl.h) / 2)
    if d < 0.4: return (255, 250, 220)
    return (255, 170, 60) if rng.random() > 0.2 else (255, 210, 110)


def lamp(col):
    def f(isl, x, y, rng):
        if isl.kind == 'cap': return sh(col, 0.85)
        return sh(col, 0.72 + 0.36 * math.sin(math.pi * (x + 0.5) / isl.w))
    return f


def hose(isl, x, y, rng):
    """Geriffelter HBM-Schlauch: kraeftige Ringe alle 3 px, Licht als Band."""
    c = (58, 58, 62)
    if isl.kind == 'cap': return sh(c, 0.8)
    k = 0.7 + 0.42 * math.sin(math.pi * (x + 0.5) / max(1, isl.w))
    r = y % 3
    if r == 0: return sh(add(c, 34), k)
    if r == 2: return sh(c, 0.5 * k)
    return add(sh(c, k), rng.randint(-3, 3))


def motor(isl, x, y, rng):
    """Elektromotor: Kuehlrippen laengs."""
    if isl.kind == 'mantle':
        k = 0.66 + 0.44 * math.sin(math.pi * (x + 0.5) / isl.w)
        if y == 0 or y == isl.h - 1: return sh(STEEL_D, 0.55)
        return sh((30, 30, 34), k) if x % 3 == 0 else add(sh(STEEL_D, k), rng.randint(-4, 4))
    return fan(isl, x, y, rng)


def reson(isl, x, y, rng):
    """Laserresonator: hellgraues Rohr, dunkle Laengsnaht, Lichtband."""
    if isl.kind == 'mantle' and x == isl.w // 4:
        return sh(STEEL_L, 0.55)
    return hbm(STEEL_L, panels=False)(isl, x, y, rng)


def hazard(isl, x, y, rng):
    """Warnstreifen gelb-schwarz, diagonal, mit Kontur."""
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (26, 26, 28)
    if ((x + y) // 3) % 2 == 0: return add(YELLOW, rng.randint(-6, 6))
    return add((30, 30, 32), rng.randint(-3, 3))


def plinth(isl, x, y, rng):
    """Sockelseiten: dunkle Platten mit senkrechten Fugen und Ecknieten."""
    c = PLINTH
    w, h = isl.w, isl.h
    if isl.kind != 'side':
        return hbm(c, panels=False)(isl, x, y, rng)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.55)
    if y == 1: return add(c, 12)
    if x % 24 == 0: return sh(c, 0.6)
    if (x % 24 in (3, 21)) and y in (3, h - 3): return add(c, 26)
    return add(sh(c, grime(isl, y)), rng.randint(-4, 4))


FONT3x5 = {
    'P': ["XX.", "X.X", "XX.", "X..", "X.."], 'L': ["X..", "X..", "X..", "X..", "XXX"],
    '-': ["...", "...", "XXX", "...", "..."], '5': ["XXX", "X..", "XX.", "..X", "XX."],
    '0': ["XXX", "X.X", "X.X", "X.X", "XXX"], 'C': [".XX", "X..", "X..", "X..", ".XX"],
    'N': ["X.X", "XXX", "XXX", "XXX", "X.X"], ' ': ["...", "...", "...", "...", "..."],
    'A': [".X.", "X.X", "XXX", "X.X", "X.X"], 'S': [".XX", "X..", ".X.", "..X", "XX."],
    'E': ["XXX", "X..", "XX.", "X..", "XXX"], 'R': ["XX.", "X.X", "XX.", "X.X", "X.X"],
    '1': [".X.", "XX.", ".X.", ".X.", "XXX"], '2': ["XX.", "..X", ".X.", "X..", "XXX"],
    'H': ["X.X", "X.X", "XXX", "X.X", "X.X"], '8': ["XXX", "X.X", "XXX", "X.X", "XXX"],
    'Y': ["X.X", "X.X", ".X.", ".X.", ".X."], 'D': ["XX.", "X.X", "X.X", "X.X", "XX."],
}


def stencil(text, base, ink=(26, 26, 28), dx=0, dy=0, kinds=('side',)):
    def f(isl, x, y, rng):
        tw = len(text) * 4 - 1
        ox, oy = (isl.w - tw) // 2 + dx, (isl.h - 5) // 2 + dy
        cx, cy = x - ox, y - oy
        if isl.kind in kinds and 0 <= cy < 5 and 0 <= cx < tw and cx % 4 != 3:
            if FONT3x5.get(text[cx // 4], ["..."] * 5)[cy][cx % 4] == 'X': return ink
        return base(isl, x, y, rng)
    return f


def warn_laser(base, dy=0):
    """Laserwarnzeichen: gelbes Dreieck mit schwarzem Rand und Strahl-Symbol."""
    def f(isl, x, y, rng):
        s = 11
        ox, oy = (isl.w - s) // 2, (isl.h - 10) // 2 + dy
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
    'plinth': plinth, 'deck': deck, 'frame': frame, 'rail': rail,
    'yel': hbm(YELLOW, rivets=True), 'yel_p': hbm(YELLOW, panels=False), 'yel_s': hbm(YELLOW, panels=False, seams=16),
    'steel_l': hbm(STEEL_L), 'steel_lp': hbm(STEEL_L, panels=False), 'steel': hbm(STEEL), 'steel_r': hbm(STEEL, rivets=True),
    'steel_p': hbm(STEEL, panels=False),
    'steel_d': hbm(STEEL_D, panels=False), 'steel_dr': hbm(STEEL_D, rivets=True), 'chrome': hbm(CHROME, panels=False),
    'rubber': hbm(RUBBER, panels=False),
    'brush': brush, 'sheet': sheet, 'stack': stack, 'louver': louver, 'vent': vent, 'fan': fan, 'flange': flange,
    'wheel': wheel, 'console': console, 'pult': pult, 'chain': chain, 'bin_top': bin_top, 'tool': tool, 'glow': glow,
    'hose': hose, 'motor': motor, 'reson': reson, 'hazard': hazard,
    'lamp_r': lamp((220, 40, 30)), 'lamp_y': lamp((236, 186, 30)), 'lamp_g': lamp((60, 210, 80)),
    'label': stencil('PL-5000', hbm(YELLOW, panels=False), ink=(28, 28, 30)),
    'head_front': warn_laser(hbm(STEEL, panels=False)),
    'unit_back': warn_laser(hbm(STEEL, rivets=True), dy=-2),
    'loader_cap': stencil('L-01', hbm(STEEL_D, panels=False), ink=(226, 166, 24), kinds=('side',)),
    'port_fluid': port(PORT_FLUID), 'port_energy': port(PORT_ENERGY),
    'port_item': port(PORT_ITEM), 'port_out': port(PORT_ITEM_OUT),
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




def hose_run(m, part, pts, r=0.07):
    """Geriffelter Schlauch entlang achsparalleler Punkte, dunkle Muffe an jedem Knick."""
    for a, b in zip(pts, pts[1:]):
        k = next(j for j in range(3) if abs(a[j] - b[j]) > 1e-6)
        axis = 'xyz'[k]
        L = abs(b[k] - a[k])
        c = tuple((a[j] + b[j]) / 2 for j in range(3))
        m.cyl(part, c, r, L, axis, 'hose', sides=6, caps=False)
    for p in pts[1:-1]:
        s = r * 1.35
        m.box(part, p[0] - s, p[1] - s, p[2] - s, p[0] + s, p[1] + s, p[2] + s, 'steel_d')
    for p in (pts[0], pts[-1]):
        s = r * 1.4
        m.box(part, p[0] - s, p[1] - s, p[2] - s, p[0] + s, p[1] + s, p[2] + s, 'steel_d')


def build():
    m = Model()
    B = 'Body'

    # ── Sockel mit Anschluessen ──
    m.box(B, -3.5, 0, -2.5, 3.5, 0.5, 2.5, 'plinth', top='deck')
    pe, pf = 5 / 16, 6 / 16
    yb = 0.25
    m.box(B, -pe / 2, yb - pe / 2, -2.52, pe / 2, yb + pe / 2, -2.5, 'steel_d', faces={'-z': 'port_energy'})
    m.box(B, 2.0 - pf / 2, yb - pf / 2, -2.52, 2.0 + pf / 2, yb + pf / 2, -2.5, 'steel_d', faces={'-z': 'port_fluid'})
    m.box(B, -3.52, yb - pf / 2, -pf / 2, -3.5, yb + pf / 2, pf / 2, 'steel_d', faces={'-x': 'port_item'})
    m.box(B, 3.5, yb - pf / 2, 0.0 - pf / 2, 3.52, yb + pf / 2, pf / 2, 'steel_d', faces={'+x': 'port_out'})
    m.box(B, -3.4, 0.5, 2.06, 3.4, 0.52, 2.42, 'hazard')                                       # Bodenmarkierung
    for x in (-2.48, 2.48):                                                                      # Schienen der Fuehrung
        m.box(B, x - 0.07, 0.5, 0.85, x + 0.07, 0.58, 2.1, 'rail')

    # ── C-Rahmen: zwei gelbe Pressenwangen ──
    arm = [(-1.95, 2.6), (0.9, 2.6), (0.9, 3.15), (0.55, 3.5), (-1.95, 3.5)]
    for x0, x1 in ((-1.75, -1.3), (1.05, 1.5)):
        m.box(B, x0, 0.5, -1.95, x1, 1.25, 1.0, 'yel', faces={'+z': 'hazard'})               # Unterwange
        m.box(B, x0, 1.25, -1.95, x1, 2.6, -1.2, 'yel')                                        # Saeule
        m.prism(B, arm, 'x', x0, x1, 'yel', caps='yel', sides={0: 'yel_p', 2: 'yel_p', 3: 'yel_p'})
        m.prism(B, [(-1.2, 1.25), (-0.65, 1.25), (-1.2, 1.8)], 'x', x0 + 0.04, x1 - 0.04, 'yel_p')  # Kehlbleche
        m.prism(B, [(-1.2, 2.6), (-1.2, 2.05), (-0.65, 2.6)], 'x', x0 + 0.04, x1 - 0.04, 'yel_p')
        m.box(B, x0 - 0.02, 0.5, -1.99, x1 + 0.02, 0.62, 1.04, 'frame')                         # Fussleiste
    m.box(B, 1.5, 2.7, -1.85, 1.52, 3.25, 0.4, 'label')                                         # Schriftfeld rechts
    m.box(B, -1.77, 2.7, -1.85, -1.75, 3.25, 0.4, 'label')                                      # Schriftfeld links
    # Kern zwischen den Wangen (dunkel, zurueckgesetzt)
    m.box(B, -1.3, 0.5, -1.9, 1.05, 1.25, 0.9, 'steel_dr', faces={'+z': 'louver'})               # Maschinenbett
    m.box(B, -1.3, 1.25, -1.9, 1.05, 2.6, -1.3, 'steel_d', faces={'+z': 'vent'})                 # Rueckwand im Maul
    m.box(B, -1.3, 2.6, -1.9, 1.05, 3.4, 0.55, 'steel_dr')                                       # Oberarm-Kern
    # Werkzeugkopf vorn am Oberarm
    m.box(B, -1.3, 1.98, -0.75, 1.05, 2.6, 0.82, 'steel', faces={'+z': 'head_front'})
    m.box(B, -1.25, 1.92, -0.7, 1.0, 1.98, 0.78, 'frame')
    # Stanzstoessel
    rx, rz = RAM_AXIS
    m.cyl('Ram', (rx, 1.8, rz), 0.19, 0.4, 'y', 'chrome', sides=12, cap='steel_d')
    m.cyl('Ram', (rx, 1.6, rz), 0.24, 0.05, 'y', 'steel_d', sides=12, cap='flange')
    m.cyl('Ram', (rx, 1.51, rz), 0.09, 0.14, 'y', 'tool', sides=8, cap='tool')
    # Laserkopf
    lx_, lz_ = LASER_AXIS
    m.box('Laser', lx_ - 0.17, 1.72, lz_ - 0.17, lx_ + 0.17, 1.92, lz_ + 0.17, 'steel_d')
    m.cyl('Laser', (lx_, 1.62, lz_), 0.1, 0.2, 'y', 'chrome', sides=8, cap='steel_d')
    m.cyl('Laser', (lx_, 1.495, lz_), 0.05, 0.05, 'y', 'steel_d', sides=8)
    m.cyl('Glow', (lx_, 1.46, lz_), 0.03, 0.02, 'y', 'glow', sides=8)

    # ── Hydraulikzylinder oben + geriffelte Schlaeuche zum Aggregat hinten ──
    hx, hz = RAM_AXIS
    m.cyl(B, (hx, 3.82, hz), 0.3, 0.76, 'y', 'steel', sides=12, cap='steel_d')
    m.cyl(B, (hx, 3.46, hz), 0.38, 0.08, 'y', 'steel_d', sides=12, cap='flange')
    m.cyl(B, (hx, 4.22, hz), 0.34, 0.08, 'y', 'steel_d', sides=12, cap='flange')
    for dx in (-0.13, 0.13):
        hose_run(m, B, [(hx + dx, 4.26, hz), (hx + dx, 4.48, hz), (hx + dx, 4.48, -2.22), (hx + dx, 1.5, -2.22)])

    # ── Laserresonator auf dem Oberarm, Strahlrohr zum Kopf ──
    rcz, rcy = -1.25, 3.86
    m.cyl(B, (-0.3, rcy, rcz), 0.33, 2.6, 'x', 'reson', sides=16, cap='flange')
    for x in (-1.15, -0.45, 0.25):
        m.cyl(B, (x, rcy, rcz), 0.37, 0.09, 'x', 'steel_d', sides=16, caps=False)
    for x in (-1.5, 0.72):
        m.box(B, x - 0.13, 3.4, rcz - 0.32, x + 0.13, 3.64, rcz + 0.32, 'frame')               # Saettel
    m.box('Glow', -0.15, rcy - 0.07, rcz + 0.33, 0.1, rcy + 0.07, rcz + 0.345, 'glow')        # Schauglas
    bx = 1.27
    m.box(B, bx - 0.15, rcy - 0.17, rcz - 0.17, bx + 0.15, rcy + 0.17, rcz + 0.17, 'steel_d')  # Umlenkspiegel
    m.pipe(B, (1.0, rcy, rcz), (bx - 0.15, rcy, rcz), 0.09, flanges=False)
    m.pipe(B, (bx, rcy, rcz + 0.17), (bx, rcy, 0.25), 0.09)
    m.box(B, bx - 0.15, rcy - 0.17, 0.25, bx + 0.15, rcy + 0.17, 0.55, 'steel_d')
    m.pipe(B, (bx, rcy - 0.17, 0.4), (bx, 3.5, 0.4), 0.09)

    # ── Hydraulikaggregat hinten mit Motor und Handrad ──
    m.box(B, -1.75, 0.5, -2.45, 0.3, 1.5, -1.96, 'steel_r', top='steel_d', faces={'-z': 'unit_back'})
    m.cyl(B, (0.72, 0.9, -2.2), 0.24, 0.78, 'x', 'motor', sides=12, cap='fan')
    m.cyl(B, (0.3, 0.9, -2.2), 0.3, 0.06, 'x', 'steel_d', sides=12, cap='flange')
    m.box(B, 0.45, 0.5, -2.4, 1.0, 0.66, -2.0, 'frame')
    m.cyl(B, (-1.35, 1.0, -2.5), 0.1, 0.1, 'z', 'steel_d', sides=8, cap='flange')
    m.cyl(B, (-1.35, 1.0, -2.58), 0.02, 0.1, 'z', 'steel_d', sides=6)
    m.handwheel(B, (-1.35, 1.0, -2.63), 0.17, axis='z')

    # ── Tisch: Buerstenflaeche durch das Maul ──
    for x in (-2.1, 2.2):
        for z in (-0.85, 0.75):
            m.ibeam_v(B, x, z, 0.5, 1.25, s=0.2)
    m.box(B, -2.3, 1.25, -1.1, 2.4, 1.4, 1.0, 'brush')

    # ── Koordinatenfuehrung vorn (faehrt in Z) ──
    C = 'Carriage'
    m.box(C, -2.4, 1.28, 1.0, 2.4, 1.56, 1.32, 'steel_l', top='steel_lp', faces={'+z': 'steel_l'})
    m.box(C, -2.4, 1.28, 1.32, 2.4, 1.36, 1.35, 'hazard')
    for x in (-2.15, -1.85, 1.95, 2.25):
        m.cyl(C, (x, 1.62, 1.16), 0.1, 0.12, 'y', 'tool', sides=10, cap='tool')
    for sx in (-1, 1):
        m.box(C, sx * 2.48 - 0.12, 0.58, 0.98, sx * 2.48 + 0.12, 1.6, 1.36, 'steel_d')
    for x in (-1.0, 0.3):
        m.box('Clamps', x - 0.14, 1.38, 0.82, x + 0.14, 1.52, 1.02, 'steel_d')
        m.box('Clamps', x - 0.12, 1.41, 0.8, x + 0.12, 1.44, 0.83, 'lamp_r')
    m.box('Sheet', -2.0, 1.4, -0.95, 1.6, 1.42, 0.85, 'sheet')

    # ── Belader links: Doppel-T-Portal, Laufbalken, Energiekette, Sauggreifer ──
    m.box(B, -3.4, 0.5, -0.95, -2.35, 0.9, 0.75, 'steel_d', top='frame')                        # Hubtisch
    m.box(B, -3.3, 0.9, -0.85, -2.45, 1.3, 0.65, 'stack')                                        # Blechstapel
    for z in (-1.35, 1.1):
        m.ibeam_v(B, -3.3, z, 0.5, 3.7, s=0.28, mat='frame', along='x')
        m.box(B, -3.46, 0.5, z - 0.18, -3.14, 0.6, z + 0.18, 'steel_d')                          # Fussplatte
    m.ibeam_h(B, 'z', -1.5, 1.25, 3.85, -3.3, s=0.3, mat='frame')
    m.ibeam_h(B, 'x', -3.45, -1.45, 3.85, -0.1, s=0.3, mat='frame')
    m.box(B, -1.66, 3.5, -0.25, -1.38, 3.7, 0.05, 'steel_d')                                     # Auflager auf der Wange
    m.box(B, -3.47, 3.62, -0.3, -3.13, 4.1, 0.1, 'steel_d', faces={'+z': 'loader_cap', '-z': 'loader_cap'})  # Antrieb
    m.cyl(B, (-3.3, 3.86, -0.4), 0.13, 0.22, 'z', 'motor', sides=10, cap='fan')
    # Energiekette: Untertrum auf dem Balken, Bogen, Obertrum
    cz0, cz1 = -0.2, 0.0
    cx, cy, R = -2.55, 4.26, 0.24
    m.box(B, cx, cy - R - 0.05, cz0, -1.6, cy - R + 0.05, cz1, 'chain')
    m.box(B, cx, cy + R - 0.05, cz0, -2.0, cy + R + 0.05, cz1, 'chain')
    for k in range(1, 8):
        a = math.pi / 2 + math.pi * k / 8
        x = cx + R * math.cos(a)
        y = cy + R * math.sin(a)
        m.box(B, x - 0.06, y - 0.05, cz0, x + 0.06, y + 0.05, cz1, 'chain', rot=('z', math.degrees(a) - 90, (x, y, 0)))
    # Sauggreifer
    L = 'Loader'
    lx = LOADER_X
    m.box(L, lx - 0.26, 3.5, -0.32, lx + 0.26, 3.7, 0.12, 'steel_d')
    m.cyl(L, (lx, 2.75, -0.1), 0.06, 1.5, 'y', 'chrome', sides=8)
    m.cyl(L, (lx, 3.38, -0.1), 0.12, 0.24, 'y', 'steel_d', sides=8, cap='steel_d')
    m.ibeam_h(L, 'z', -0.8, 0.6, 1.95, lx, s=0.14, mat='steel_lp')
    m.ibeam_h(L, 'x', lx - 0.35, lx + 0.35, 1.95, -0.1, s=0.14, mat='steel_lp')
    for dx, z in ((0, -0.72), (0, 0.52), (-0.3, -0.1), (0.3, -0.1)):
        m.cyl(L, (lx + dx, 1.84, z), 0.08, 0.08, 'y', 'rubber', sides=8)

    # ── Entladung rechts: Rutsche in die Teilekiste ──
    m.box(B, 2.4, 1.3, -1.0, 3.25, 1.36, 0.9, 'steel_lp', rot=('z', -22, (2.4, 1.36, 0)))
    for z in (-1.04, 0.9):
        m.box(B, 2.4, 1.3, z, 3.25, 1.48, z + 0.04, 'steel_d', rot=('z', -22, (2.4, 1.36, 0)))
    m.box(B, 2.75, 0.5, -1.25, 3.45, 1.0, 1.05, 'steel_dr', top='bin_top')
    m.box(B, 2.72, 0.96, -1.28, 3.48, 1.02, 1.08, 'frame', top='bin_top')

    # ── Schaltschrank hinten rechts mit Signalsaeule und Kabelbogen ──
    m.box(B, 2.05, 0.5, -2.45, 3.45, 2.7, -1.55, 'steel', top='steel_d', faces={'+z': 'console', '+x': 'vent'})
    m.box(B, 2.0, 2.7, -2.5, 3.5, 2.8, -1.5, 'frame')
    m.cyl(B, (3.2, 2.88, -1.8), 0.04, 0.16, 'y', 'steel_d', sides=8)
    m.cyl(B, (3.2, 3.02, -1.8), 0.08, 0.12, 'y', 'lamp_y', sides=8)
    m.cyl('Glow', (3.2, 3.14, -1.8), 0.08, 0.12, 'y', 'lamp_g', sides=8)
    m.cyl(B, (3.2, 3.26, -1.8), 0.08, 0.12, 'y', 'lamp_r', sides=8, cap='steel_d')
    hose_run(m, B, [(2.4, 2.8, -1.85), (2.4, 3.2, -1.85), (1.5, 3.2, -1.85)], r=0.08)

    # ── Bedienpult vorn links ──
    m.cyl(B, (-2.95, 0.95, 1.95), 0.06, 0.9, 'y', 'steel_d', sides=8)
    m.box(B, -3.1, 0.5, 1.8, -2.8, 0.56, 2.1, 'steel_d')
    m.box(B, -3.25, 1.4, 1.75, -2.65, 1.78, 2.15, 'steel_p', faces={'+z': 'pult'}, rot=('x', -25, (-2.95, 1.4, 1.95)))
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
    scn.render.resolution_x = 1600
    scn.render.resolution_y = 1100
    world = bpy.data.worlds.new('World')
    scn.world = world
    world.color = (0.09, 0.09, 0.11)
    scn.view_settings.view_transform = 'Standard'
    bpy.ops.mesh.primitive_plane_add(size=60, location=(0, 0, -0.001))
    bpy.context.object.name = 'Boden'
    gm = bpy.data.materials.new('boden')
    gm.diffuse_color = (0.12, 0.12, 0.14, 1)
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


def render_views():
    scn = bpy.context.scene
    cam = scn.camera
    tgt = (0, 0, 2.0)
    for name, loc in (('front', (10, -14, 10)), ('back', (-10, 14, 10)), ('photo', (7, -16, 5))):
        aim(cam, loc, tgt)
        scn.render.filepath = os.path.join(HERE, 'preview_%s.png' % name)
        bpy.ops.render.render(write_still=True)


def render_compare():
    """Vergleich im selben Renderer neben echten HBM-Modellen (Kompressor links, Elektrolyseur rechts)."""
    root = os.path.normpath(os.path.join(HERE, '..', '..', '..', 'src', 'main', 'resources', 'assets', 'hbm_m'))
    refs = (('compressor', 'compressor', -6.5, 0.0), ('electrolyser', 'electrolyser', 10.5, 0.0))
    for objn, texn, dx, dz in refs:
        objp = os.path.join(root, 'models', objn + '.obj')
        texp = os.path.join(root, 'textures', 'models', texn + '.png')
        if not (os.path.exists(objp) and os.path.exists(texp)):
            print('Referenz fehlt:', objp)
            continue
        before = set(bpy.data.objects)
        bpy.ops.wm.obj_import(filepath=objp, forward_axis='NEGATIVE_Z', up_axis='Y')
        new = [o for o in bpy.data.objects if o not in before]
        m = make_material('ref_' + objn, bpy.data.images.load(texp))
        for o in new:
            o.data.materials.clear()
            o.data.materials.append(m)
            o.location.x += dx
            o.location.y += dz
    scn = bpy.context.scene
    cam = scn.camera
    cam.data.ortho_scale = 29
    aim(cam, (12, -16, 13), (1.8, 0, 3.0))
    scn.render.resolution_x = 2200
    scn.render.resolution_y = 1100
    scn.render.filepath = os.path.join(HERE, 'preview_compare.png')
    bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
