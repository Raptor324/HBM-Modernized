"""CNC-Stanz-Laser-Zentrum mit Be- und Entladung (PL-5000) - Blender-Baukasten im HBM-Stil.

Aufruf:  G:\\blender.exe --background --python build_punch_laser.py
Erzeugt neben diesem Skript:
  punch_laser.blend   - bearbeitbare Szene (ein Objekt je Gruppe, Material "default" mit Pixel-Atlas)
  punch_laser.obj/.mtl, punch_laser.png  - Export fuer den Mod (1 Einheit = 1 Block, Y oben, Ursprung = Mitte unten)
  preview_front.png / preview_back.png / preview_compare.png

Vorbild (Foto einer Kombi-Stanz-Laser-Anlage), Erkennungsmerkmale von links nach rechts:
  Belader: blaue Saeule mit schwarzer Energiekette als Schleife, pfeilfoermiges blaues Gehaeuse, langer grauer
           Laufbalken bis zum Maschinenkopf, graues Fahrbein auf Bodenschienen, Sauggreifer.
  Maschine: grauer Oberarm mit blauem Schriftband, Kopfblock mit abgeschraegter Front und Typenschild, schwarzer
           Buerstentisch mit grauer Koordinatenfuehrung vorn, blauer Unterbau mit schwarzem Lamellenblock.
  Entladung: Scherenhubtisch mit schraeger Rutsche, Palette mit orangen Fertigteilen.
  Davor: blaue Schrottkisten auf Sockel, gelber Pfosten, Fussschalter mit Kabel.

Grundflaeche 9 x 5 (Breite X x Tiefe Z), Hoehe ~4. Front = +Z (Bedienseite).
Gruppen: Body (statisch), Carriage (faehrt in Z), Clamps + Sheet (fahren mit, zusaetzlich in X),
Ram (Stanzstoessel, Y), Laser (Laserkopf), Loader (Sauggreifer, X entlang des Laufbalkens, Mast in Y),
Glow (leuchtet, FULL_BRIGHT).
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
ATLAS_W = 320

# Drehpunkte / Bewegungsachsen fuer den Renderer (x, z)
RAM_AXIS = (1.15, 0.32)
LASER_AXIS = (0.62, 0.36)
LOADER_X = -2.2

# ───────────────────────────── Malerei (HBM-Pixelstil) ─────────────────────────────


def cl(v): return max(0, min(255, int(round(v))))
def sh(c, f): return tuple(cl(x * f) for x in c[:3])
def add(c, d): return tuple(cl(x + d) for x in c[:3])


def grime(isl, y):
    """Schmutz: Seitenflaechen nach unten dunkler."""
    if isl.kind == 'side' and isl.h > 4:
        return 1.0 - 0.16 * (y / isl.h) ** 1.6
    return 1.0


def hbm(base, panels=True, rivets=False):
    """HBM-Malweise: kraeftiges Pixelkorn (+-6), 1-px-Kontur, Lichtkante oben, eingelassenes Paneel auf grossen
    Flaechen, Nietreihen nur an Naehten, Schmutz nach unten, vereinzelte dunkle Flecken.
    Zylinder: Licht als senkrechte Baender eingemalt."""
    def f(isl, x, y, rng):
        w, h = isl.w, isl.h
        g = rng.randint(-6, 6)
        if rng.random() < 0.035:
            g -= 14                                                   # Flecken
        if isl.kind == 'mantle':
            k = 0.66 + 0.44 * math.sin(math.pi * (x + 0.5) / w)
            if y == 0 or y == h - 1:
                return sh(base, 0.58)
            return add(sh(base, k), g)
        if isl.kind == 'cap':
            cx, cy = (w - 1) / 2, (h - 1) / 2
            if (x - cx) ** 2 + (y - cy) ** 2 > (w / 2 - 1.2) ** 2:
                return sh(base, 0.6)
            return add(sh(base, 0.9), g)
        gm = grime(isl, y)
        if x == 0 or y == 0 or x == w - 1 or y == h - 1:
            return sh(base, 0.58)
        if isl.kind == 'side' and y == 1:
            return add(base, 12 + g)
        if rivets and w >= 20 and (y == 2 or y == h - 3) and x % 4 == 2:
            return add(sh(base, gm), 26)
        if rivets and w >= 20 and (y == 3 or y == h - 2) and x % 4 == 3:
            return sh(base, 0.66 * gm)
        if panels and w >= 14 and h >= 12:
            ins = 3 if not rivets else 5
            d = min(x, y, w - 1 - x, h - 1 - y)
            if d == ins:
                return sh(base, 0.68 * gm)
            if d == ins + 1:
                return add(sh(base, gm), 12) if (x == ins + 1 or y == ins + 1) else sh(base, 0.84 * gm)
        return add(sh(base, gm), g)
    return f


STEEL_L = (132, 134, 136)
STEEL = (108, 110, 113)
STEEL_D = (80, 82, 86)
FRAME = (64, 66, 70)
BLUE = (48, 72, 112)
PLINTH = (66, 62, 58)
CHROME = (168, 170, 176)
YELLOW = (220, 164, 22)
ORANGE = (206, 98, 34)
RUBBER = (34, 34, 38)


def deck(isl, x, y, rng):
    """Dunkler Stahlboden: Platten mit Fugen, Ecknieten, Gebrauchsspuren."""
    c = (78, 78, 82)
    g = rng.randint(-6, 6)
    if rng.random() < 0.04: g -= 12
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.6)
    lx, ly = x % 16, y % 16
    if lx == 15 or ly == 15: return sh(c, 0.62)
    if lx == 0 or ly == 0: return add(c, 9)
    if (lx, ly) in ((2, 2), (13, 2), (2, 13), (13, 13)): return add(c, 20)
    return add(c, g)


def frame(isl, x, y, rng):
    c = FRAME
    g = rng.randint(-5, 5)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.6)
    return add(c, g)


def rail(isl, x, y, rng):
    """Bodenschiene: blanke Lauffläche oben."""
    if isl.kind == 'top' and 0 < x < isl.w - 1 and 0 < y < isl.h - 1:
        return add((150, 150, 154), rng.randint(-8, 4))
    return frame(isl, x, y, rng)


def brush(isl, x, y, rng):
    """Buerstentisch: fast schwarz, versetzte Buerstenpunkte, Fugen zwischen den Tischsegmenten."""
    c = (36, 36, 40)
    if isl.kind != 'top':
        return frame(isl, x, y, rng)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (84, 86, 90)
    if x % 20 == 0: return (22, 22, 24)
    if y % 3 == 1 and (x + (y // 3) % 2 * 2) % 4 == 0:
        return (66, 66, 72) if rng.random() > 0.25 else (52, 52, 56)
    return add(c, rng.randint(-3, 3))


def sheet(isl, x, y, rng):
    """Blechtafel (gedecktes Grau): links Stanzlochfeld, rechts ausgelaserte Kontur mit Anlauffarbe."""
    c = (138, 140, 144)
    if isl.kind != 'top':
        return sh(c, 0.7)
    w, h = isl.w, isl.h
    g = rng.randint(-4, 4)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.66)
    if 3 <= x < w * 0.42 and 3 <= y < h - 3:
        if (x - 3) % 5 in (1, 2) and (y - 3) % 5 in (1, 2): return (28, 28, 32)
    x0, x1, y0, y1 = int(w * 0.52), w - 5, 4, h - 5
    on_rect = (x in (x0, x1) and y0 <= y <= y1) or (y in (y0, y1) and x0 <= x <= x1)
    if on_rect: return (34, 32, 30)
    cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, min(x1 - x0, y1 - y0) / 4
    if abs(math.hypot(x - cx, y - cy) - r) < 0.6: return (34, 32, 30)
    if x0 - 1 <= x <= x1 + 1 and y0 - 1 <= y <= y1 + 1 and rng.random() < 0.2: return (150, 132, 102)
    return add(c, g)


def louver(isl, x, y, rng):
    """Schwarzer Lamellenblock (Antrieb/Lueftung im Unterbau)."""
    if isl.kind != 'side':
        return frame(isl, x, y, rng)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (30, 30, 34)
    if x % 2 == 0: return (20, 20, 24)
    return add((56, 58, 64), rng.randint(-4, 4))


def vent(isl, x, y, rng):
    c = STEEL_D
    if x < 2 or y < 2 or x >= isl.w - 2 or y >= isl.h - 2:
        return sh(c, 0.6) if (x in (0, isl.w - 1) or y in (0, isl.h - 1)) else add(c, rng.randint(-5, 5))
    return (26, 26, 30) if y % 2 == 0 else add((66, 68, 74), rng.randint(-4, 4))


def fan(isl, x, y, rng):
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = min(w, h) / 2 - 1.5
    if r > R: return sh(STEEL_D, 0.6)
    if r < 1.6: return (104, 106, 112)
    if abs(r - R) < 0.7 or int(r) % 2 == 0: return (86, 88, 94)
    return (20, 20, 24)


def flange(isl, x, y, rng):
    """Flansch von vorn: Schraubenkranz."""
    w, h = isl.w, isl.h
    cx, cy = (w - 1) / 2, (h - 1) / 2
    r = math.hypot(x - cx, y - cy)
    R = w / 2
    if r > R - 1.2: return sh(STEEL_D, 0.6)
    if abs(r - (R - 2.2)) < 0.8:
        a = math.atan2(y - cy, x - cx)
        if (a / (2 * math.pi) * 8) % 1 < 0.22: return (150, 152, 158)
    return add(sh(STEEL_D, 0.95), rng.randint(-5, 5))


def wheel(isl, x, y, rng):
    """Handrad (Cutout): roter Ring, Speichen, Nabe; Rest durchsichtig."""
    red = (196, 34, 30)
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
    c = STEEL_L
    w, h = isl.w, isl.h
    if isl.kind != 'side' or w < 12 or h < 14:
        return hbm(c)(isl, x, y, rng)
    gm = grime(isl, y)
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(c, 0.58)
    if x == w // 2: return sh(c, 0.62)
    if 3 <= x < w // 2 - 2 and 4 <= y < 12:
        if x == 3 or y == 4: return (18, 22, 20)
        return (60, 200, 104) if (x * 3 + y) % 7 == 0 else (16, 62, 32)
    for i, col in enumerate(((220, 40, 30), (236, 190, 40), (60, 210, 80))):
        if (x, y) == (w // 2 + 3 + i * 3, 5): return col
        if (x, y) == (w // 2 + 3 + i * 3, 6): return sh(col, 0.55)
    if y == 15 and x % 3 == 1 and w // 2 + 2 < x < w - 2: return (28, 28, 32)
    if x in (w // 2 - 2, w // 2 + 2) and h // 2 <= y <= h // 2 + 4: return (36, 36, 40)
    if y >= h - 7 and 3 <= x < w // 2 - 2 and y % 2 == 0: return sh(c, 0.56)
    return add(sh(c, gm), rng.randint(-6, 6))


def pult(isl, x, y, rng):
    """Kleines Bedienpult: Bildschirm + Not-Aus."""
    if isl.kind != 'side':
        return hbm(STEEL)(isl, x, y, rng)
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return sh(STEEL, 0.58)
    if 2 <= x < w - 5 and 2 <= y < h - 2:
        return (60, 200, 104) if (x + y * 2) % 5 == 0 else (16, 62, 32)
    if (x, y) in ((w - 3, h // 2), (w - 3, h // 2 - 1)): return (210, 30, 26)
    return add(STEEL, rng.randint(-6, 6))


def chain(isl, x, y, rng):
    c = (40, 40, 44)
    if x == 0 or x == isl.w - 1: return (20, 20, 22)
    if y == 0 or y == isl.h - 1: return (26, 26, 28)
    if isl.kind == 'side' and (x, y) in ((2, isl.h // 2), (isl.w - 3, isl.h // 2)): return (116, 116, 122)
    return add(c, rng.randint(-4, 4))


def post(isl, x, y, rng):
    if isl.kind == 'cap': return sh(YELLOW, 0.8)
    k = 0.7 + 0.38 * math.sin(math.pi * (x + 0.5) / isl.w)
    if y >= isl.h - 2: return sh((40, 40, 44), k)
    if y < 3: return sh((36, 36, 40), k)
    return add(sh(YELLOW, k), rng.randint(-6, 6))


def bin_top(isl, x, y, rng):
    w, h = isl.w, isl.h
    if x < 2 or y < 2 or x >= w - 2 or y >= h - 2:
        return sh(BLUE, 0.6) if (x in (0, w - 1) or y in (0, h - 1)) else add(BLUE, 8)
    if rng.random() < 0.18: return (140, 142, 148) if rng.random() > 0.4 else (100, 102, 108)
    return (22, 22, 26)


def bucket_top(isl, x, y, rng):
    if isl.kind == 'mantle': return hbm(BLUE, panels=False)(isl, x, y, rng)
    w = isl.w
    cx = (w - 1) / 2
    r = math.hypot(x - cx, y - cx)
    if r > w / 2 - 1.4: return add(BLUE, 8)
    return (22, 22, 26) if rng.random() > 0.15 else (120, 122, 128)


def tool(isl, x, y, rng):
    if isl.kind == 'cap':
        cx, cy = (isl.w - 1) / 2, (isl.h - 1) / 2
        return (28, 28, 32) if math.hypot(x - cx, y - cy) < isl.w / 4 else (140, 142, 148)
    return hbm(YELLOW, panels=False)(isl, x, y, rng)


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
    c = (54, 54, 58)
    if isl.kind == 'cap': return sh(c, 0.8)
    k = y % 4
    if k == 0: return add(c, 28)
    if k == 3: return sh(c, 0.6)
    return add(c, rng.randint(-4, 4))


def wood(isl, x, y, rng):
    """Europalette: Bretter laengs, dunkle Fugen."""
    c = (128, 96, 62)
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.58)
    if isl.kind == 'top' and y % 5 == 4: return sh(c, 0.5)
    if isl.kind == 'side' and x % 8 in (3, 4) : return sh(c, 0.62)
    return add(sh(c, 0.92 + rng.random() * 0.12), 0)


def parts(isl, x, y, rng):
    """Stapel ausgeschnittener oranger Teile: Lagen mit Fugen, oben Teilekonturen."""
    c = ORANGE
    if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return sh(c, 0.55)
    if isl.kind == 'side':
        if y % 2 == 0: return sh(c, 0.68)
        return add(c, rng.randint(-8, 8))
    if x % 6 == 0 or y % 5 == 0: return sh(c, 0.6)
    return add(c, rng.randint(-8, 8))


def pedal(isl, x, y, rng):
    if isl.kind != 'top':
        return add(RUBBER, rng.randint(-3, 3))
    w, h = isl.w, isl.h
    if x == 0 or y == 0 or x == w - 1 or y == h - 1: return (18, 18, 20)
    if (x - w // 2) ** 2 + (y - 1.5) ** 2 < 1.6: return (210, 34, 28)
    if y > 3 and x % 2 == 0: return (24, 24, 26)
    return add(RUBBER, rng.randint(-3, 3))


FONT3x5 = {
    'P': ["XX.", "X.X", "XX.", "X..", "X.."], 'L': ["X..", "X..", "X..", "X..", "XXX"],
    '-': ["...", "...", "XXX", "...", "..."], '5': ["XXX", "X..", "XX.", "..X", "XX."],
    '0': ["XXX", "X.X", "X.X", "X.X", "XXX"], 'C': [".XX", "X..", "X..", "X..", ".XX"],
    'N': ["X.X", "XXX", "XXX", "XXX", "X.X"], ' ': ["...", "...", "...", "...", "..."],
    'A': [".X.", "X.X", "XXX", "X.X", "X.X"], 'S': [".XX", "X..", ".X.", "..X", "XX."],
    'E': ["XXX", "X..", "XX.", "X..", "XXX"], 'R': ["XX.", "X.X", "XX.", "X.X", "X.X"],
    '1': [".X.", "XX.", ".X.", ".X.", "XXX"], '2': ["XX.", "..X", ".X.", "X..", "XXX"],
    'H': ["X.X", "X.X", "XXX", "X.X", "X.X"], '8': ["XXX", "X.X", "XXX", "X.X", "XXX"],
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


def plate(text):
    """Dunkles Typenschild mit heller Schrift."""
    def f(isl, x, y, rng):
        if x == 0 or y == 0 or x == isl.w - 1 or y == isl.h - 1: return (150, 152, 156)
        return stencil(text, lambda i, a, b, r: (40, 42, 48), ink=(200, 204, 210), kinds=('side', 'cap'))(isl, x, y, rng)
    return f


def warn_laser(base):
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
                return (236, 188, 0)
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
        return add(STEEL_D, rng.randint(-5, 5))
    return f


PAINTERS = {
    'plinth': hbm(PLINTH, panels=False), 'deck': deck, 'frame': frame, 'rail': rail,
    'blue': hbm(BLUE), 'blue_r': hbm(BLUE, rivets=True), 'blue_p': hbm(BLUE, panels=False),
    'steel_l': hbm(STEEL_L), 'steel_lp': hbm(STEEL_L, panels=False), 'steel': hbm(STEEL),
    'steel_d': hbm(STEEL_D, panels=False), 'chrome': hbm(CHROME, panels=False), 'rubber': hbm(RUBBER, panels=False),
    'brush': brush, 'sheet': sheet, 'louver': louver, 'vent': vent, 'fan': fan, 'flange': flange, 'wheel': wheel,
    'console': console, 'pult': pult, 'chain': chain, 'post': post, 'bin_top': bin_top, 'bucket': bucket_top,
    'tool': tool, 'glow': glow, 'hose': hose, 'wood': wood, 'parts': parts, 'pedal': pedal,
    'lamp_r': lamp((220, 40, 30)), 'lamp_y': lamp((236, 186, 30)), 'lamp_g': lamp((60, 210, 80)),
    'band': stencil('PL-5000', hbm(BLUE, panels=False), ink=(196, 200, 208)),
    'head_plate': plate('58'),
    'arm_end': warn_laser(hbm(STEEL_L, panels=False)),
    'src_back': warn_laser(hbm(STEEL)),
    'loader_cap': stencil('L-01', hbm(BLUE, panels=False), ink=(196, 200, 208), kinds=('cap', 'side')),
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


def build():
    m = Model()
    B = 'Body'

    # ── Sockel, Anschluesse, Bodenschienen ──
    m.box(B, -4.5, 0, -2.5, 4.5, 0.25, 2.5, 'plinth', top='deck')
    pe, pf = 5 / 16, 6 / 16
    m.box(B, -pe / 2, 0.03, -2.52, pe / 2, 0.03 + pe, -2.5, 'steel_d', faces={'-z': 'port_energy'})
    m.box(B, -2.5 - pf / 2, 0.03, -2.52, -2.5 + pf / 2, 0.03 + pf, -2.5, 'steel_d', faces={'-z': 'port_fluid'})
    m.box(B, -4.52, 0.03, 0.5 - pf / 2, -4.5, 0.03 + pf, 0.5 + pf / 2, 'steel_d', faces={'-x': 'port_item'})
    m.box(B, 4.5, 0.03, 0.5 - pf / 2, 4.52, 0.03 + pf, 0.5 + pf / 2, 'steel_d', faces={'+x': 'port_out'})
    for x in (-4.2, -3.05):
        m.box(B, x - 0.07, 0.25, -2.45, x + 0.07, 0.33, 2.45, 'rail')

    # ── Belader links ──
    m.box(B, -4.38, 0.33, -2.3, -3.72, 3.35, -1.65, 'blue_r', faces={'+z': 'blue'})          # Saeule
    for y in (0.9, 1.9, 2.9):                                                                     # Versteifungen
        m.box(B, -4.42, y, -2.34, -3.68, y + 0.08, -1.61, 'blue_p')
    m.ibeam_v(B, -4.05, 2.0, 0.75, 3.35, s=0.3, mat='steel_lp', along='x')                     # graues Fahrbein vorn
    m.box(B, -4.45, 0.33, 1.55, -3.7, 0.75, 2.45, 'steel_lp')                                     # Fahrschuh
    m.box(B, -4.4, 0.33, 2.45, -3.75, 0.6, 2.47, 'rubber')                                        # Puffer
    m.box(B, -4.38, 3.35, -2.3, -3.72, 3.55, 2.2, 'blue', faces={'+z': 'blue_p'})                 # Portalbalken (Z)
    m.box(B, -4.45, 3.35, -0.42, 1.0, 3.7, 0.02, 'steel_l', faces={'+z': 'steel_l'})              # Laufbalken (X)
    m.box(B, -4.45, 3.4, 0.02, 1.0, 3.44, 0.06, 'rubber')                                         # Zahnstange
    arrow = [(-4.47, 3.7), (-3.05, 3.7), (-2.55, 3.94), (-3.05, 4.18), (-4.47, 4.18)]
    m.prism(B, [(a, b) for a, b in arrow], 'z', -0.95, 0.35, 'blue', caps=('blue_p', 'loader_cap'))            # Pfeilgehaeuse
    # Energiekette als Schleife ueber der Saeule (in Y-Z-Ebene)
    cz, cy, R = -1.95, 3.55, 0.62
    for k in range(15):
        a = math.pi * k / 14
        z = cz + R * math.cos(a)
        y = cy + R * math.sin(a)
        m.box(B, -4.12, y - 0.08, z - 0.09, -3.8, y + 0.08, z + 0.09, 'chain',
              rot=('x', math.degrees(a), (-3.96, y, z)))
    # Sauggreifer (faehrt am Laufbalken)
    L = 'Loader'
    lx = LOADER_X
    m.box(L, lx - 0.3, 3.08, -0.5, lx + 0.3, 3.35, 0.1, 'steel_d')                               # Laufwagen
    m.cyl(L, (lx, 2.55, -0.2), 0.07, 1.05, 'y', 'chrome', sides=8)                                # Hubmast
    m.cyl(L, (lx, 2.98, -0.2), 0.12, 0.16, 'y', 'steel_d', sides=8)                               # Mastfuehrung
    m.ibeam_h(L, 'x', lx - 0.9, lx + 0.9, 1.98, -0.2, s=0.14, mat='steel_lp')                      # Saugtraverse
    m.ibeam_h(L, 'z', -0.85, 0.45, 1.98, lx, s=0.12, mat='steel_lp')
    for dx, z in ((-0.8, -0.2), (0.8, -0.2), (0.0, -0.8), (0.0, 0.4)):
        m.cyl(L, (lx + dx, 1.87, z), 0.08, 0.07, 'y', 'rubber', sides=8)

    # ── Maschine: Unterbau, Ruecksaeule, Oberarm, Kopf ──
    m.box(B, -1.6, 0.25, -2.3, 1.85, 0.98, 0.45, 'blue_r', faces={'+z': 'blue'})
    m.box(B, -0.55, 0.25, 0.45, 0.85, 0.9, 0.62, 'rubber', faces={'+z': 'louver'})                # Lamellenblock
    m.box(B, -1.6, 0.98, -2.3, 1.85, 2.35, -1.45, 'blue', faces={'-z': 'blue_r'})
    for x in (-1.2, -0.45, 0.3, 1.05):
        m.prism(B, [(-1.45, 0.98), (-1.2, 0.98), (-1.45, 1.6)], 'x', x - 0.06, x + 0.06, 'blue_p')  # Rippen
    m.box(B, -1.5, 2.35, -2.3, 1.85, 3.08, 0.65, 'steel_l', faces={'-x': 'arm_end'})               # Oberarm
    m.box(B, -1.5, 2.45, 0.65, 0.35, 2.85, 0.68, 'band')                                           # Schriftband
    m.box(B, -1.51, 2.36, -2.31, 0.35, 2.42, 0.69, 'blue_p')                                       # blaue Unterkante
    head = [(-0.9, 1.85), (0.98, 1.85), (0.98, 2.55), (0.62, 3.3), (-0.9, 3.3)]
    m.prism(B, head, 'x', 0.35, 1.85, 'steel_l', caps='steel_lp', sides={2: 'steel_lp', 3: 'steel_lp'})  # Kopfblock
    # Typenschild + dunkles Sichtfenster auf der Schraege
    tilt = -math.degrees(math.atan2(0.98 - 0.62, 3.3 - 2.55))      # Schraege lehnt nach hinten
    for t, x0, x1, hh, mat_ in ((0.35, 0.95, 1.3, 0.1, 'head_plate'), (0.8, 0.45, 1.75, 0.05, 'rubber')):
        pz, py = 0.98 - 0.36 * t, 2.55 + 0.75 * t
        m.box(B, x0, py - hh, pz, x1, py + hh, pz + 0.025, mat_, rot=('x', tilt, (0, py, pz)))
    m.box(B, 0.35, 1.8, -0.4, 1.85, 1.85, 0.98, 'steel_d')                                          # Kopf-Unterkante
    # Antriebe oben: zwei Servomotoren mit Flansch + Getriebe
    for x in (-0.9, -0.1):
        m.cyl(B, (x, 3.26, -1.35), 0.17, 0.95, 'z', 'steel_d', sides=12, cap='steel_d')
        m.cyl(B, (x, 3.26, -0.84), 0.23, 0.07, 'z', 'steel_d', sides=12, cap='flange')
        m.box(B, x - 0.24, 3.08, -0.8, x + 0.24, 3.42, -0.45, 'steel', top='steel_d')
    # Schlauchpaket vom Schrank ueber den Arm zum Kopf
    m.cyl(B, (1.45, 3.38, -1.2), 0.07, 1.9, 'z', 'hose', sides=6)
    m.cyl(B, (1.3, 3.38, -1.2), 0.05, 1.9, 'z', 'hose', sides=6)
    m.cyl(B, (2.4, 3.0, -2.15), 0.07, 0.8, 'y', 'hose', sides=6)
    m.cyl(B, (1.92, 3.38, -2.15), 0.07, 1.0, 'x', 'hose', sides=6)

    # ── Stanzstoessel + Laserkopf unter dem Kopf ──
    rx, rz = RAM_AXIS
    m.cyl('Ram', (rx, 1.52, rz), 0.17, 0.5, 'y', 'chrome', sides=12, cap='steel_d')
    m.cyl('Ram', (rx, 1.24, rz), 0.21, 0.06, 'y', 'steel_d', sides=12, cap='flange')
    m.cyl('Ram', (rx, 1.165, rz), 0.08, 0.09, 'y', 'chrome', sides=8, cap='steel_d')
    lx_, lz_ = LASER_AXIS
    m.box('Laser', lx_ - 0.15, 1.45, lz_ - 0.15, lx_ + 0.15, 1.8, lz_ + 0.15, 'steel_d')
    m.cyl('Laser', (lx_, 1.33, lz_), 0.09, 0.24, 'y', 'chrome', sides=8, cap='steel_d')
    m.cyl('Laser', (lx_, 1.18, lz_), 0.05, 0.07, 'y', 'steel_d', sides=8)
    m.cyl('Glow', (lx_, 1.14, lz_), 0.03, 0.012, 'y', 'glow', sides=8)

    # ── Tisch: Doppel-T-Unterbau, Buerstenflaeche ──
    for x in (-2.95, -2.1, 2.2, 3.0):
        for z in (-1.05, 1.3):
            m.ibeam_v(B, x, z, 0.25, 0.9, s=0.18)
    m.ibeam_h(B, 'x', -3.05, -1.6, 0.85, -1.05, s=0.14)
    m.ibeam_h(B, 'x', -3.05, 3.1, 0.85, 1.3, s=0.14)
    m.ibeam_h(B, 'x', 1.85, 3.1, 0.85, -1.05, s=0.14)
    m.box(B, -3.1, 0.92, -1.2, 3.15, 1.06, 1.42, 'brush')
    m.box(B, -3.1, 0.92, -1.24, 3.15, 1.1, -1.2, 'steel_lp')                                       # hintere Kante

    # ── Koordinatenfuehrung vorn (faehrt in Z) ──
    C = 'Carriage'
    m.box(C, -3.1, 0.9, 1.42, 3.15, 1.2, 1.7, 'steel_l', top='steel_lp')
    m.box(C, -3.1, 0.9, 1.7, 3.15, 0.96, 1.73, 'blue_p')
    for x in (-2.75, -2.4, -2.05, 2.15, 2.5, 2.85):
        m.cyl(C, (x, 1.27, 1.56), 0.11, 0.14, 'y', 'tool', sides=10)
    for sx in (-1, 1):
        m.box(C, sx * 3.25 - 0.12, 0.85, 1.36, sx * 3.25 + 0.12, 1.26, 1.78, 'steel_d')
    for x in (-1.4, 0.4, 1.8):
        m.box('Clamps', x - 0.13, 1.04, 1.18, x + 0.13, 1.18, 1.44, 'steel_d')
        m.box('Clamps', x - 0.11, 1.065, 1.16, x + 0.11, 1.09, 1.2, 'lamp_r')
    m.box('Sheet', -2.6, 1.06, -0.95, 2.0, 1.08, 1.3, 'sheet')

    # ── Laserquelle hinten links + Strahlfuehrung ──
    m.box(B, -3.55, 0.25, -2.4, -1.72, 1.5, -1.45, 'steel', top='steel_d', faces={'-z': 'src_back', '+z': 'vent', '-x': 'vent'})
    m.cyl(B, (-3.05, 1.55, -1.92), 0.3, 0.1, 'y', 'steel_d', sides=12, cap='fan')
    m.pipe(B, (-2.1, 1.5, -1.92), (-2.1, 2.7, -1.92), 0.08)
    m.box(B, -2.24, 2.62, -2.06, -1.96, 2.9, -1.78, 'steel_d')                                     # Umlenkspiegel
    m.pipe(B, (-1.96, 2.76, -1.92), (-1.5, 2.76, -1.92), 0.08)
    # Kuehlwasser: Leitungen zum Anschluss, Absperrventil mit Handrad
    m.pipe(B, (-2.5, 0.3, -2.3), (-2.5, 0.95, -2.3), 0.05, mat='steel_d', flanges=False)
    m.cyl(B, (-2.5, 0.72, -2.3), 0.09, 0.16, 'y', 'steel_d', sides=8, cap='flange')
    m.cyl(B, (-2.5, 1.0, -2.3), 0.02, 0.1, 'y', 'steel_d', sides=6)
    m.handwheel(B, (-2.5, 1.06, -2.3), 0.15)
    m.cyl(B, (-2.5, 0.95, -2.1), 0.05, 0.4, 'z', 'hose', sides=6)

    # ── Schaltschrank hinten rechts ──
    m.box(B, 2.05, 0.25, -2.42, 4.4, 2.55, -1.5, 'steel_l', top='steel_d', faces={'+z': 'console', '+x': 'vent', '-z': 'blue'})
    m.box(B, 2.05, 2.55, -2.42, 4.4, 2.63, -1.5, 'steel_d')
    m.cyl(B, (4.1, 2.7, -1.75), 0.04, 0.14, 'y', 'steel_d', sides=8)
    m.cyl(B, (4.1, 2.83, -1.75), 0.07, 0.12, 'y', 'lamp_y', sides=8)
    m.cyl('Glow', (4.1, 2.95, -1.75), 0.07, 0.12, 'y', 'lamp_g', sides=8)
    m.cyl(B, (4.1, 3.07, -1.75), 0.07, 0.12, 'y', 'lamp_r', sides=8, cap='steel_d')

    # ── Entladung rechts: Scherenhubtisch mit Rutsche, Palette mit orangen Teilen ──
    m.box(B, 3.0, 0.25, -1.05, 4.4, 0.36, 1.6, 'frame')
    m.box(B, 3.0, 0.8, -1.05, 4.4, 0.92, 1.6, 'steel_l', top='steel_lp')
    ang = math.degrees(math.atan2(0.8 - 0.36, 4.25 - 3.15))
    for z in (-0.95, 1.5):
        for s in (1, -1):
            m.box(B, 3.08, 0.54, z - 0.035, 4.32, 0.62, z + 0.035, 'steel_lp', rot=('z', s * ang, (3.7, 0.58, z)))
        m.cyl(B, (3.7, 0.58, z), 0.05, 0.1, 'z', 'steel_d', sides=8, cap='steel_d')
    m.cyl(B, (3.7, 0.58, 0.28), 0.06, 2.4, 'z', 'chrome', sides=8, caps=False)                   # Hubzylinder-Achse
    # schraege Rutsche vom Tisch auf den Hubtisch
    m.box(B, 2.95, 0.98, -0.95, 3.9, 1.03, 1.25, 'steel_lp', rot=('z', -12, (2.95, 1.03, 0)))
    m.box(B, 2.95, 1.03, -0.98, 3.9, 1.12, -0.93, 'steel_d', rot=('z', -12, (2.95, 1.03, 0)))
    m.box(B, 2.95, 1.03, 1.23, 3.9, 1.12, 1.28, 'steel_d', rot=('z', -12, (2.95, 1.03, 0)))
    # Palette + Teilestapel hinten auf dem Hubtisch
    m.box(B, 3.4, 0.92, -0.95, 4.35, 1.04, 0.1, 'wood')
    m.box(B, 3.5, 1.04, -0.85, 4.25, 1.36, 0.0, 'parts')
    m.box(B, 3.55, 1.36, -0.75, 4.1, 1.48, -0.15, 'parts')

    # ── Vorn: Schrottkisten auf Sockel, Eimer, Pfosten, Fussschalter ──
    m.box(B, 0.0, 0.25, 1.82, 2.6, 0.34, 2.45, 'blue_p')
    for x0, x1 in ((0.08, 1.22), (1.35, 2.52)):
        m.box(B, x0, 0.34, 1.88, x1, 0.86, 2.4, 'blue_r', top='bin_top')
        m.box(B, x0 - 0.03, 0.82, 1.85, x1 + 0.03, 0.88, 2.43, 'blue_p', top='bin_top')
    m.cyl(B, (1.25, 0.6, 1.25), 0.24, 0.5, 'y', 'blue_p', sides=12, cap='bucket')
    for x, z in ((-1.0, 2.3), (-3.95, 2.3)):
        m.cyl(B, (x, 0.85, z), 0.065, 1.2, 'y', 'post', sides=8)
        m.cyl(B, (x, 0.27, z), 0.14, 0.04, 'y', 'steel_d', sides=8)
    m.box(B, -0.7, 0.25, 2.0, -0.32, 0.38, 2.42, 'rubber', top='pedal')
    m.cyl(B, (-0.51, 0.28, 1.2), 0.025, 1.6, 'z', 'hose', sides=6)
    # Bedienpult auf Saeule vorn links am Tisch
    m.cyl(B, (-2.4, 0.75, 2.2), 0.05, 1.0, 'y', 'steel_d', sides=8)
    m.cyl(B, (-2.4, 0.27, 2.2), 0.14, 0.04, 'y', 'steel_d', sides=8)
    m.box(B, -2.7, 1.25, 2.02, -2.1, 1.62, 2.38, 'steel', faces={'+z': 'pult'}, rot=('x', -25, (-2.4, 1.25, 2.2)))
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
    scn.render.resolution_y = 1000
    world = bpy.data.worlds.new('World')
    scn.world = world
    world.color = (0.16, 0.17, 0.19)
    scn.view_settings.view_transform = 'Standard'
    bpy.ops.mesh.primitive_plane_add(size=40, location=(0, 0, -0.001))
    bpy.context.object.name = 'Boden'
    gm = bpy.data.materials.new('boden')
    gm.diffuse_color = (0.30, 0.31, 0.32, 1)
    bpy.context.object.data.materials.append(gm)
    cam_data = bpy.data.cameras.new('Kamera')
    cam_data.type = 'ORTHO'
    cam_data.ortho_scale = 12.5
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
    tgt = (0, 0, 1.5)
    # 'photo' entspricht ungefaehr dem Blickwinkel des Vorbild-Fotos (von vorn rechts, flach)
    for name, loc in (('front', (9, -14, 9)), ('back', (-9, 14, 9)), ('photo', (6, -16, 4.2))):
        aim(cam, loc, tgt)
        scn.render.filepath = os.path.join(HERE, 'preview_%s.png' % name)
        bpy.ops.render.render(write_still=True)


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
    m = make_material('hbm_ref', bpy.data.images.load(texp))
    for o in new:
        o.data.materials.clear()
        o.data.materials.append(m)
        o.location.x -= 8.5
    scn = bpy.context.scene
    cam = scn.camera
    cam.data.ortho_scale = 19
    aim(cam, (5, -15, 10), (-4.2, 0, 1.4))
    scn.render.resolution_x = 2000
    scn.render.filepath = os.path.join(HERE, 'preview_compare.png')
    bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
