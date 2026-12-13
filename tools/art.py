#!/usr/bin/env python3
"""All of Brainstorm's artwork, drawn in code.

Writes Android vector drawables to app/src/main/res/drawable and the name-to-resource map
ArtRegistry.kt. With --preview DIR it also writes SVG copies for looking at.
Everything here is original artwork; flags are public national designs.
"""
import math
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res/drawable")
REG = os.path.join(ROOT, "app/src/main/java/com/brainstorm/tv/ui/ArtRegistry.kt")

ART = {}  # name -> (width, height, [elements])


def art(name, w=100, h=100):
    def deco(fn):
        ART[name] = (w, h, fn())
        return fn
    return deco


def n(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


# ---- shapes -----------------------------------------------------------------------------------

def P(d, fill=None, stroke=None, sw=0, a=1.0, cap="round"):
    return {"d": d, "fill": fill, "stroke": stroke, "sw": sw, "a": a, "cap": cap}


def C(cx, cy, r, fill=None, **kw):
    return E(cx, cy, r, r, fill, **kw)


def E(cx, cy, rx, ry, fill=None, rot=0, **kw):
    a = math.radians(rot)
    dx, dy = rx * math.cos(a), rx * math.sin(a)
    d = (f"M{n(cx - dx)},{n(cy - dy)} A{n(rx)},{n(ry)} {n(rot)} 1,0 {n(cx + dx)},{n(cy + dy)} "
         f"A{n(rx)},{n(ry)} {n(rot)} 1,0 {n(cx - dx)},{n(cy - dy)} Z")
    return P(d, fill, **kw)


def R(x, y, w, h, fill=None, r=0, **kw):
    if r <= 0:
        d = f"M{n(x)},{n(y)} L{n(x + w)},{n(y)} L{n(x + w)},{n(y + h)} L{n(x)},{n(y + h)} Z"
    else:
        r = min(r, w / 2, h / 2)
        d = (f"M{n(x + r)},{n(y)} L{n(x + w - r)},{n(y)} A{n(r)},{n(r)} 0 0,1 {n(x + w)},{n(y + r)} "
             f"L{n(x + w)},{n(y + h - r)} A{n(r)},{n(r)} 0 0,1 {n(x + w - r)},{n(y + h)} "
             f"L{n(x + r)},{n(y + h)} A{n(r)},{n(r)} 0 0,1 {n(x)},{n(y + h - r)} "
             f"L{n(x)},{n(y + r)} A{n(r)},{n(r)} 0 0,1 {n(x + r)},{n(y)} Z")
    return P(d, fill, **kw)


def G(points, fill=None, **kw):
    d = "M" + " L".join(f"{n(x)},{n(y)}" for x, y in points) + " Z"
    return P(d, fill, **kw)


def L(points, stroke, sw, **kw):
    d = "M" + " L".join(f"{n(x)},{n(y)}" for x, y in points)
    return P(d, None, stroke=stroke, sw=sw, **kw)


def star_points(cx, cy, r1, r2, k=5, start=-90):
    pts = []
    for i in range(k * 2):
        r = r1 if i % 2 == 0 else r2
        a = math.radians(start + i * 180 / k)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def ngon(cx, cy, r, k, start=-90):
    return [(cx + r * math.cos(math.radians(start + i * 360 / k)),
             cy + r * math.sin(math.radians(start + i * 360 / k))) for i in range(k)]


def grad(c1, c2, x1, y1, x2, y2):
    return ("grad", c1, c2, x1, y1, x2, y2)


def eyes(x1, x2, y, r=4.5, white=True):
    out = []
    for x in (x1, x2):
        if white:
            out.append(C(x, y, r * 1.55, "#FFFFFF"))
        out += [C(x, y + 0.5, r, "#1B1035"), C(x + r * 0.35, y - r * 0.35, r * 0.34, "#FFFFFF")]
    return out


def smile(cx, cy, w, sw=2.6, colour="#1B1035"):
    return P(f"M{n(cx - w)},{n(cy)} Q{n(cx)},{n(cy + w)} {n(cx + w)},{n(cy)}", None, stroke=colour, sw=sw)


def cheeks(x1, x2, y, colour="#FF6FA5"):
    return [E(x1, y, 5.5, 3.5, colour, a=0.55), E(x2, y, 5.5, 3.5, colour, a=0.55)]


# ---- basic shapes for the youngest -------------------------------------------------------------

def shape(name, el):
    ART["shape_" + name] = (100, 100, el)


OUT = dict(stroke="#FFFFFF", sw=3)
shape("circle", [C(50, 50, 40, "#FF4D8D", **OUT)])
shape("square", [R(14, 14, 72, 72, "#35C3FF", r=3, **OUT)])
shape("triangle", [G([(50, 10), (92, 84), (8, 84)], "#FFC233", **OUT)])
shape("star", [G(star_points(50, 53, 46, 20), "#FFE14D", **OUT)])
shape("heart", [P("M50,88 C20,66 8,50 8,33 C8,19 19,11 30,11 C39,11 46,16 50,25 C54,16 61,11 70,11 "
                  "C81,11 92,19 92,33 C92,50 80,66 50,88 Z", "#FF3D5A", **OUT)])
shape("rectangle", [R(5, 27, 90, 46, "#48E08A", r=2, **OUT)])
shape("diamond", [G([(50, 6), (84, 50), (50, 94), (16, 50)], "#B27CFF", **OUT)])
shape("hexagon", [G(ngon(50, 50, 43, 6, 0), "#FF8A3D", **OUT)])
shape("pentagon", [G(ngon(50, 53, 43, 5), "#2EE6C5", **OUT)])
shape("oval", [E(50, 50, 46, 29, "#7A8CFF", **OUT)])


# ---- animals -----------------------------------------------------------------------------------

@art("animal_elephant")
def _():
    g, d = "#9AA7C7", "#7E8CB0"
    return [E(22, 42, 19, 25, d), E(78, 42, 19, 25, d), E(22, 43, 11, 16, "#E8A6C0"), E(78, 43, 11, 16, "#E8A6C0"),
            C(50, 42, 28, g),
            P("M41,58 C41,76 38,82 46,89 C52,94 62,90 61,83 C60,79 54,80 54,83 C49,82 52,74 59,60 Z", g),
            G([(37, 63), (30, 76), (41, 69)], "#FFF6E0"), G([(63, 63), (70, 76), (59, 69)], "#FFF6E0"),
            *eyes(40, 60, 40, 3.6)]


@art("animal_giraffe")
def _():
    y, b = "#FFC94A", "#C87A24"
    out = [R(38, 46, 24, 54, y, r=8), C(45, 62, 5, b), C(56, 76, 6, b), C(43, 89, 5, b),
           L([(40, 20), (36, 6)], b, 4), L([(60, 20), (64, 6)], b, 4), C(36, 6, 4.5, "#6B3D14"), C(64, 6, 4.5, "#6B3D14"),
           E(24, 24, 12, 6, y, rot=20), E(76, 24, 12, 6, y, rot=-20),
           E(50, 34, 21, 24, y), E(50, 49, 17, 13, "#FFE2A0"), C(43, 49, 2, b), C(57, 49, 2, b),
           smile(50, 55, 6, 2), C(50, 19, 4, b), *eyes(41, 59, 31, 3.4)]
    return out


@art("animal_lion")
def _():
    out = []
    for i in range(14):
        a = math.radians(i * 360 / 14)
        out.append(C(50 + 30 * math.cos(a), 52 + 30 * math.sin(a), 13, "#D9701E"))
    out += [C(50, 52, 33, "#E98A28"), C(30, 30, 8, "#FFC24A"), C(70, 30, 8, "#FFC24A"), C(50, 53, 27, "#FFC24A"),
            E(43, 64, 9, 7.5, "#FFF1D6"), E(57, 64, 9, 7.5, "#FFF1D6"), G([(44, 56), (56, 56), (50, 63)], "#7A3B1E"),
            smile(50, 68, 6, 2.2), *eyes(40, 60, 47, 3.8)]
    return out


@art("animal_pig")
def _():
    p, d = "#FF9EC4", "#F06FA2"
    return [G([(18, 38), (20, 10), (42, 24)], d), G([(82, 38), (80, 10), (58, 24)], d), C(50, 54, 36, p),
            E(50, 64, 17, 12, d), E(44, 64, 3, 5, "#8A2F55"), E(56, 64, 3, 5, "#8A2F55"),
            *cheeks(24, 76, 62, "#FF4F8B"), smile(50, 80, 8), *eyes(36, 64, 44, 4)]


@art("animal_frog")
def _():
    g, d = "#4BD66B", "#2FA94E"
    return [E(50, 62, 40, 29, g), C(30, 33, 15, g), C(70, 33, 15, g), *eyes(30, 70, 32, 6),
            E(50, 74, 24, 13, "#C9F7B8"), P("M24,60 Q50,86 76,60", None, stroke="#14532A", sw=3.4),
            *cheeks(21, 79, 64), C(45, 50, 1.8, d), C(55, 50, 1.8, d)]


@art("animal_owl")
def _():
    b, d = "#A8744A", "#7D522F"
    return [G([(20, 30), (22, 6), (42, 20)], d), G([(80, 30), (78, 6), (58, 20)], d), E(50, 55, 34, 38, b),
            E(16, 62, 9, 24, d, rot=10), E(84, 62, 9, 24, d, rot=-10), E(50, 70, 22, 21, "#F0D4A8"),
            C(36, 38, 15, "#F7E6C4"), C(64, 38, 15, "#F7E6C4"), *eyes(36, 64, 38, 6),
            G([(44, 48), (56, 48), (50, 60)], "#FFB020"),
            P("M38,68 l5,5 l5,-5 M52,68 l5,5 l5,-5 M45,78 l5,5 l5,-5", None, stroke=d, sw=2.2),
            R(34, 90, 10, 6, "#FFB020", r=3), R(56, 90, 10, 6, "#FFB020", r=3)]


@art("animal_penguin")
def _():
    k = "#2B2F52"
    return [E(50, 55, 31, 40, k), E(18, 60, 8, 23, k, rot=22), E(82, 60, 8, 23, k, rot=-22),
            E(50, 64, 21, 29, "#FFFFFF"), C(41, 38, 11, "#FFFFFF"), C(59, 38, 11, "#FFFFFF"),
            *eyes(41, 59, 36, 4, white=False), G([(42, 45), (58, 45), (50, 56)], "#FFA726"),
            E(38, 94, 12, 5, "#FFA726"), E(62, 94, 12, 5, "#FFA726")]


@art("animal_cat")
def _():
    c, d = "#F5A65B", "#D97F34"
    return [G([(17, 44), (20, 8), (45, 27)], c), G([(83, 44), (80, 8), (55, 27)], c),
            G([(23, 34), (24, 17), (37, 27)], "#FF9EB5"), G([(77, 34), (76, 17), (63, 27)], "#FF9EB5"),
            E(50, 55, 36, 32, c), L([(50, 25), (50, 35)], d, 4), L([(41, 27), (43, 35)], d, 3), L([(59, 27), (57, 35)], d, 3),
            E(50, 68, 17, 12, "#FFE9D2"), G([(45, 61), (55, 61), (50, 66)], "#C4456B"), smile(44, 70, 5.5, 2), smile(56, 70, 5.5, 2),
            L([(8, 58), (30, 64)], "#FFFFFF", 1.6), L([(9, 72), (30, 70)], "#FFFFFF", 1.6),
            L([(92, 58), (70, 64)], "#FFFFFF", 1.6), L([(91, 72), (70, 70)], "#FFFFFF", 1.6), *eyes(37, 63, 49, 4.2)]


@art("animal_dog")
def _():
    c, d = "#D9A066", "#8A552C"
    return [E(50, 52, 31, 34, c), E(17, 44, 12, 25, d, rot=18), E(83, 44, 12, 25, d, rot=-18),
            E(64, 41, 13, 12, "#B97C46"), E(50, 67, 20, 16, "#FFEBD0"), E(50, 60, 9, 6.5, "#2A1A12"),
            smile(50, 72, 8, 2.4), E(50, 81, 6, 7, "#FF6F86"), *eyes(38, 63, 43, 4)]


@art("animal_fish")
def _():
    o = "#FF8A2A"
    return [G([(68, 50), (95, 26), (90, 50), (95, 74)], o), E(45, 50, 33, 25, o),
            G([(34, 28), (58, 14), (62, 32)], "#F0661C"), G([(36, 72), (56, 86), (60, 68)], "#F0661C"),
            P("M44,27 Q56,50 44,73", None, stroke="#FFFFFF", sw=8), P("M63,31 Q71,50 63,69", None, stroke="#FFFFFF", sw=6),
            *eyes(26, 26, 43, 4.4)[:3], smile(20, 58, 5, 2.2), C(8, 30, 3.5, "#9BE7FF"), C(13, 17, 2.4, "#9BE7FF")]


@art("animal_butterfly")
def _():
    return [E(28, 34, 24, 20, "#B44CFF", rot=25), E(72, 34, 24, 20, "#B44CFF", rot=-25),
            E(31, 68, 19, 17, "#FF4FA3", rot=-20), E(69, 68, 19, 17, "#FF4FA3", rot=20),
            C(27, 33, 8, "#FFE14D"), C(73, 33, 8, "#FFE14D"), C(32, 69, 6, "#5FE6FF"), C(68, 69, 6, "#5FE6FF"),
            R(45, 28, 10, 58, "#2B1B4F", r=5), C(50, 24, 9, "#2B1B4F"),
            P("M46,18 Q38,4 30,8 M54,18 Q62,4 70,8", None, stroke="#2B1B4F", sw=3),
            C(46.5, 23, 2, "#FFFFFF"), C(53.5, 23, 2, "#FFFFFF")]


@art("animal_snail")
def _():
    g = "#A7E36B"
    return [P("M8,84 Q10,72 24,72 L24,50 Q24,38 33,40 Q42,42 40,54 L40,72 L86,72 Q96,74 94,84 Z", g),
            L([(27, 42), (22, 24)], g, 4), L([(37, 43), (42, 24)], g, 4), C(22, 22, 5.5, "#FFFFFF"), C(42, 22, 5.5, "#FFFFFF"),
            C(22, 22, 2.8, "#1B1035"), C(42, 22, 2.8, "#1B1035"), smile(31, 58, 5, 2),
            C(64, 52, 27, "#C06BE8"), C(65, 53, 17, "#E39BFF"), C(67, 54, 8, "#8F3FC0")]


@art("animal_turtle")
def _():
    g, s = "#7FD36B", "#2F9E68"
    return [E(22, 74, 9, 8, g), E(68, 76, 9, 8, g), G([(84, 66), (96, 68), (84, 74)], g),
            C(16, 50, 14, g), *eyes(13, 13, 47, 3.6)[:3], smile(14, 56, 5, 2),
            P("M20,70 Q24,24 55,24 Q86,24 90,70 Z", s), P("M20,70 L90,70", None, stroke="#C9F27A", sw=6),
            G(ngon(55, 48, 13, 6, 0), "#4CC57E"), G(ngon(34, 56, 8, 6, 0), "#4CC57E"), G(ngon(76, 56, 8, 6, 0), "#4CC57E")]


@art("animal_rabbit")
def _():
    w, p = "#EDEAF7", "#FF9EBB"
    return [E(34, 26, 10, 26, w, rot=-10), E(66, 26, 10, 26, w, rot=10), E(34, 27, 4.5, 18, p, rot=-10),
            E(66, 27, 4.5, 18, p, rot=10), C(50, 63, 31, w), E(50, 72, 6, 4, p), smile(44, 76, 5.5, 2),
            smile(56, 76, 5.5, 2), R(45, 81, 4.5, 8, "#FFFFFF", r=1, stroke="#8C86A8", sw=0.8),
            R(50.5, 81, 4.5, 8, "#FFFFFF", r=1, stroke="#8C86A8", sw=0.8), *cheeks(29, 71, 72), *eyes(38, 62, 58, 4)]


@art("animal_monkey")
def _():
    b, t = "#8A5430", "#F3CDA0"
    return [C(17, 48, 14, b), C(83, 48, 14, b), C(17, 48, 8, t), C(83, 48, 8, t), C(50, 50, 33, b),
            C(39, 45, 13, t), C(61, 45, 13, t), E(50, 65, 24, 19, t), C(46, 60, 2, b), C(54, 60, 2, b),
            smile(50, 68, 11, 2.6), *eyes(40, 60, 45, 4)]


@art("animal_duck")
def _():
    y = "#FFDD3C"
    return [E(52, 70, 36, 23, y), G([(80, 62), (96, 48), (88, 76)], y), E(56, 70, 19, 11, "#F5C518", rot=-10),
            C(36, 34, 23, y), E(14, 40, 13, 7, "#FF9124"), *eyes(34, 34, 28, 4)[:3],
            L([(42, 92), (40, 98)], "#FF9124", 4), L([(60, 92), (62, 98)], "#FF9124", 4)]


@art("animal_bee")
def _():
    return [E(40, 24, 16, 20, "#BDEBFF", rot=-30, a=0.9), E(66, 24, 16, 20, "#BDEBFF", rot=30, a=0.9),
            E(53, 58, 36, 27, "#FFCF26"), P("M52,32 Q62,58 52,84", None, stroke="#2B1B1B", sw=9),
            P("M70,35 Q80,58 70,81", None, stroke="#2B1B1B", sw=8), G([(88, 54), (99, 60), (88, 64)], "#2B1B1B"),
            *eyes(27, 39, 50, 3.6), smile(33, 63, 6, 2.2),
            P("M28,33 Q22,18 14,20 M40,31 Q40,16 32,12", None, stroke="#2B1B1B", sw=2.6)]


@art("animal_whale")
def _():
    b = "#3D7BFF"
    return [P("M10,58 Q12,32 46,32 Q70,32 78,54 Q84,56 86,44 L78,28 Q90,30 91,38 Q93,28 100,28 "
              "Q99,44 92,48 Q92,80 52,82 Q14,82 10,58 Z", b),
            P("M13,64 Q30,66 44,64 Q60,62 74,68 Q64,81 50,81 Q22,80 13,64 Z", "#CFE4FF"),
            *eyes(28, 28, 52, 4)[:3], smile(22, 64, 7, 2),
            P("M42,30 Q40,14 30,14 M42,30 Q46,12 58,14", None, stroke="#8FE3FF", sw=4)]


@art("animal_octopus")
def _():
    p = "#FF6FB1"
    out = []
    for i, x in enumerate([14, 28, 43, 57, 72, 86]):
        bend = -10 if i < 3 else 10
        out.append(P(f"M{n(50 + (x - 50) * 0.45)},58 Q{n(x)},72 {n(x + bend * 0.3)},82 Q{n(x + bend)},92 {n(x + bend * 1.3)},86",
                     None, stroke=p, sw=9))
    out += [E(50, 40, 30, 31, p), *eyes(39, 61, 40, 5), smile(50, 54, 7), *cheeks(28, 72, 52, "#FF2E86"),
            C(38, 18, 3, "#FFA9D2"), C(50, 15, 2, "#FFA9D2")]
    return out


@art("animal_snake")
def _():
    g = "#69D84F"
    return [P("M78,84 Q20,96 22,74 Q24,58 54,62 Q78,64 74,48 Q70,36 46,40", None, stroke=g, sw=14),
            P("M78,84 L94,78", None, stroke=g, sw=8), E(36, 34, 19, 15, g), *eyes(29, 43, 29, 3.8),
            P("M18,39 L5,42 L0,38 M5,42 L1,47", None, stroke="#FF3D5A", sw=2.4),
            C(44, 74, 3, "#2F9E3A"), C(62, 87, 3, "#2F9E3A"), C(66, 63, 3, "#2F9E3A")]


@art("animal_zebra")
def _():
    w, k = "#F4F3FA", "#23203A"
    return [E(27, 22, 8, 17, w, rot=-25), E(73, 22, 8, 17, w, rot=25), E(27, 23, 3.5, 10, k, rot=-25),
            E(73, 23, 3.5, 10, k, rot=25), L([(50, 6), (50, 24)], k, 10), E(50, 50, 25, 32, w),
            P("M27,42 L42,45 M73,42 L58,45 M28,57 L40,58 M72,57 L60,58 M42,20 L46,31 M58,20 L54,31", None, stroke=k, sw=4.5),
            E(50, 75, 20, 17, "#4A4666"), E(43, 75, 3, 4, k), E(57, 75, 3, 4, k), smile(50, 82, 6, 2, "#FFFFFF"),
            *eyes(39, 61, 45, 3.6)]


@art("animal_bear")
def _():
    b, t = "#9C6438", "#E3B583"
    return [C(23, 26, 13, b), C(77, 26, 13, b), C(23, 26, 6, t), C(77, 26, 6, t), C(50, 55, 36, b),
            E(50, 68, 18, 14, t), E(50, 62, 8, 5.5, "#2A1A12"), smile(50, 72, 7, 2.4), *eyes(36, 64, 46, 4)]


@art("animal_panda")
def _():
    k = "#221E36"
    return [C(22, 24, 14, k), C(78, 24, 14, k), C(50, 55, 37, "#FFFFFF"), E(34, 50, 11, 14, k, rot=35),
            E(66, 50, 11, 14, k, rot=-35), *eyes(36, 64, 49, 4), E(50, 66, 7, 5, k), smile(50, 73, 8, 2.4),
            *cheeks(23, 77, 68)]


@art("animal_fox")
def _():
    o = "#FF7A29"
    return [G([(12, 44), (16, 6), (44, 28)], o), G([(88, 44), (84, 6), (56, 28)], o),
            G([(19, 30), (20, 15), (33, 26)], "#3A1E2B"), G([(81, 30), (80, 15), (67, 26)], "#3A1E2B"),
            P("M10,48 Q18,24 50,24 Q82,24 90,48 Q76,70 50,90 Q24,70 10,48 Z", o),
            P("M10,48 Q28,52 40,60 Q46,66 50,90 Q24,70 10,48 Z", "#FFF4E8"),
            P("M90,48 Q72,52 60,60 Q54,66 50,90 Q76,70 90,48 Z", "#FFF4E8"),
            E(50, 82, 7, 5.5, "#2A1622"), *eyes(35, 65, 46, 4)]


# ---- things ------------------------------------------------------------------------------------

@art("obj_banana")
def _():
    return [P("M24,14 Q22,62 58,76 Q76,82 90,72 Q84,92 56,90 Q14,84 14,40 Q14,24 18,14 Z", "#FFD93B",
              stroke="#C99A12", sw=2),
            R(16, 6, 9, 10, "#6B4A12", r=2), P("M20,30 Q22,66 60,82", None, stroke="#F2B90C", sw=3)]


@art("obj_apple")
def _():
    return [P("M50,30 C62,18 92,24 88,54 C86,76 70,94 58,90 C52,87 48,87 42,90 C30,94 14,76 12,54 C8,24 38,18 50,30 Z", "#FF3B4E"),
            P("M50,30 Q48,16 56,8", None, stroke="#6B3D14", sw=5), E(66, 14, 13, 7, "#4BD66B", rot=-25),
            E(28, 48, 6, 11, "#FF98A2", rot=25)]


@art("obj_umbrella")
def _():
    return [L([(50, 50), (50, 84)], "#D8D4F0", 5), P("M50,84 Q50,94 40,93 Q34,92 34,86", None, stroke="#D8D4F0", sw=5),
            P("M6,52 Q10,10 50,10 Q90,10 94,52 Q83,42 72,52 Q61,42 50,52 Q39,42 28,52 Q17,42 6,52 Z", "#8E5BFF"),
            P("M50,10 Q28,20 28,52 M50,10 Q72,20 72,52", None, stroke="#C3A5FF", sw=2), L([(50, 3), (50, 11)], "#D8D4F0", 4)]


@art("obj_key")
def _():
    y = "#FFC530"
    return [C(28, 50, 22, y), C(28, 50, 10, "#3A2A6A"), R(46, 45, 48, 10, y, r=3), R(72, 53, 8, 17, y, r=2),
            R(86, 53, 8, 12, y, r=2)]


@art("obj_guitar")
def _():
    w = "#E0903A"
    return [R(46, 8, 8, 46, "#6B3D14"), R(42, 3, 16, 12, "#8A552C", r=3), C(50, 57, 18, w), C(50, 76, 23, w),
            C(50, 67, 8, "#3A1E10"), R(40, 82, 20, 5, "#3A1E10", r=2),
            L([(48, 14), (48, 84)], "#FFF6E0", 0.9), L([(52, 14), (52, 84)], "#FFF6E0", 0.9)]


@art("obj_clock")
def _():
    out = [C(24, 18, 12, "#FF5D7A"), C(76, 18, 12, "#FF5D7A"), C(50, 54, 40, "#FF5D7A"), C(50, 54, 32, "#FFFFFF")]
    for i in range(12):
        a = math.radians(i * 30)
        out.append(L([(50 + 26 * math.cos(a), 54 + 26 * math.sin(a)), (50 + 29 * math.cos(a), 54 + 29 * math.sin(a))], "#2B1B4F", 2))
    out += [L([(50, 54), (50, 33)], "#2B1B4F", 4), L([(50, 54), (65, 62)], "#2B1B4F", 5), C(50, 54, 4, "#FF5D7A"),
            L([(28, 88), (22, 97)], "#FF5D7A", 6), L([(72, 88), (78, 97)], "#FF5D7A", 6)]
    return out


@art("obj_rocket")
def _():
    return [G([(30, 56), (14, 80), (34, 74)], "#FF4D6D"), G([(70, 56), (86, 80), (66, 74)], "#FF4D6D"),
            P("M50,4 Q72,24 68,58 L64,76 L36,76 L32,58 Q28,24 50,4 Z", "#EAF0FF"),
            P("M50,4 Q60,12 64,24 L36,24 Q40,12 50,4 Z", "#FF4D6D"), C(50, 42, 10, "#35C3FF", stroke="#2B3A8F", sw=4),
            P("M40,78 Q44,98 50,98 Q56,98 60,78 Z", "#FFB020"), P("M45,78 Q48,90 50,90 Q52,90 55,78 Z", "#FFE86B")]


@art("obj_car")
def _():
    return [P("M8,66 L8,54 Q9,48 18,47 L28,30 Q30,27 36,27 L66,27 Q72,27 75,32 L84,47 Q94,49 94,56 L94,66 Z", "#29B6FF"),
            P("M32,47 L39,34 L49,34 L49,47 Z", "#DDF4FF"), P("M55,47 L55,34 L66,34 L75,47 Z", "#DDF4FF"),
            C(28, 68, 12, "#221E36"), C(74, 68, 12, "#221E36"), C(28, 68, 5, "#C9C6DA"), C(74, 68, 5, "#C9C6DA"),
            E(91, 56, 3, 4, "#FFE86B")]


@art("obj_house")
def _():
    return [R(68, 18, 10, 24, "#B0506A"), R(18, 46, 64, 46, "#FFD9A0"), G([(8, 50), (50, 12), (92, 50)], "#E5484D"),
            R(42, 64, 17, 28, "#8A4FD6", r=2), C(55, 79, 2, "#FFE86B"),
            R(24, 56, 13, 13, "#7FD8FF", stroke="#FFFFFF", sw=2), R(64, 56, 13, 13, "#7FD8FF", stroke="#FFFFFF", sw=2)]


@art("obj_tree")
def _():
    g = "#37B75A"
    return [R(43, 60, 14, 36, "#8A552C", r=3), C(32, 48, 21, g), C(68, 48, 21, g), C(50, 30, 25, g),
            C(50, 52, 22, g), C(40, 36, 4, "#FF4D6D"), C(64, 44, 4, "#FF4D6D"), C(48, 56, 4, "#FF4D6D")]


@art("obj_balloon")
def _():
    return [P("M50,66 Q40,78 52,84 Q62,90 50,98", None, stroke="#D8D4F0", sw=1.8), E(50, 36, 28, 32, "#FF4FA3"),
            G([(45, 72), (55, 72), (50, 65)], "#FF4FA3"), E(39, 25, 6, 10, "#FF9CCB", rot=30)]


@art("obj_cup")
def _():
    return [P("M76,42 Q96,42 94,57 Q92,72 72,70", None, stroke="#35C3FF", sw=7),
            P("M16,34 L80,34 L74,82 Q72,90 62,90 L34,90 Q24,90 22,82 Z", "#35C3FF"),
            E(48, 35, 32, 6, "#6B3D14"), P("M36,24 Q30,16 36,8 M50,24 Q44,16 50,8 M64,24 Q58,16 64,8",
                                             None, stroke="#D8D4F0", sw=3)]


@art("obj_bicycle")
def _():
    f = "#FF4D8D"
    return [C(22, 68, 19, None, stroke="#EAF0FF", sw=4), C(78, 68, 19, None, stroke="#EAF0FF", sw=4),
            L([(22, 68), (40, 40), (66, 40), (50, 68), (22, 68)], f, 4.5), L([(40, 40), (50, 68)], f, 4.5),
            L([(66, 40), (78, 68)], f, 4.5), L([(40, 40), (37, 31)], f, 4), L([(30, 30), (44, 30)], "#FFC530", 5),
            L([(66, 40), (62, 26), (72, 24)], "#FFC530", 4), C(50, 68, 5, "#FFC530")]


@art("obj_glasses")
def _():
    k = "#FFC530"
    return [C(28, 54, 18, "#8FE3FF", a=0.55), C(72, 54, 18, "#8FE3FF", a=0.55), C(28, 54, 18, None, stroke=k, sw=6),
            C(72, 54, 18, None, stroke=k, sw=6), P("M46,52 Q50,44 54,52", None, stroke=k, sw=5),
            P("M10,52 L3,38 M90,52 L97,38", None, stroke=k, sw=5)]


@art("obj_drum")
def _():
    return [R(14, 40, 72, 42, "#E5484D"), E(50, 82, 36, 11, "#E5484D"), E(50, 40, 36, 12, "#FFF1D6", stroke="#FFC530", sw=3),
            P("M16,46 L32,86 L50,52 L68,86 L84,46", None, stroke="#FFC530", sw=3),
            L([(20, 10), (46, 36)], "#E0903A", 5), L([(80, 10), (54, 36)], "#E0903A", 5), C(20, 10, 5, "#FFF1D6"), C(80, 10, 5, "#FFF1D6")]


@art("obj_football")
def _():
    out = [C(50, 50, 40, "#FFFFFF"), G(ngon(50, 50, 13, 5), "#221E36")]
    for (x, y) in ngon(50, 50, 13, 5):
        dx, dy = x - 50, y - 50
        out.append(L([(x, y), (50 + dx * 2.2, 50 + dy * 2.2)], "#221E36", 2.5))
        out.append(G(ngon(50 + dx * 2.75, 50 + dy * 2.75, 6.5, 5, 90), "#221E36"))
    return out


@art("obj_scissors")
def _():
    s = "#D7DCEB"
    return [G([(24, 10), (58, 56), (50, 62)], s), G([(76, 10), (42, 56), (50, 62)], s), C(50, 58, 3, "#3A2A6A"),
            C(30, 76, 13, None, stroke="#FF4D8D", sw=7), C(70, 76, 13, None, stroke="#FF4D8D", sw=7),
            L([(38, 66), (48, 58)], "#FF4D8D", 7), L([(62, 66), (52, 58)], "#FF4D8D", 7)]


@art("obj_lightbulb")
def _():
    return [C(50, 40, 29, "#FFE14D"), P("M34,58 Q42,66 40,72 L60,72 Q58,66 66,58 Z", "#FFE14D"),
            R(39, 72, 22, 18, "#B9BED4", r=4), L([(39, 78), (61, 78)], "#7C819C", 2), L([(39, 84), (61, 84)], "#7C819C", 2),
            R(45, 90, 10, 6, "#7C819C", r=3), P("M42,44 L46,56 L50,46 L54,56 L58,44", None, stroke="#C98A00", sw=2.6),
            E(36, 28, 5, 9, "#FFF7C2", rot=35)]


# ---- landmarks (160 x 120, drawn against a dusk sky) -------------------------------------------

def sky(ground="#1E1446"):
    return [R(0, 0, 160, 120, grad("#2A1B6B", "#E36BAE", 0, 0, 0, 120)), C(130, 28, 11, "#FFE9A8"),
            R(0, 106, 160, 14, ground)]


def land(name, el, ground="#1E1446"):
    ART["land_" + name] = (160, 120, sky(ground) + el)


K = "#140C30"
land("eiffel", [P("M80,8 L84,40 Q88,70 114,106 L100,106 Q92,84 80,84 Q68,84 60,106 L46,106 Q72,70 76,40 Z", K),
                R(68, 52, 24, 5, K), R(60, 76, 40, 5, K), R(78, 4, 4, 10, K),
                L([(74, 56), (86, 74)], "#E36BAE", 1.2), L([(86, 56), (74, 74)], "#E36BAE", 1.2)])
land("bigben", [R(66, 34, 28, 72, "#C99A4A"), R(62, 26, 36, 26, "#E0B666"), C(80, 39, 10, "#FFF8E0"),
                L([(80, 39), (80, 32)], K, 1.8), L([(80, 39), (86, 39)], K, 1.8), G([(62, 26), (80, 6), (98, 26)], "#5B6E7A"),
                L([(80, 2), (80, 10)], "#FFC530", 2),
                *[R(x, 58, 4, 44, "#8F6A2C") for x in (70, 78, 86)], R(14, 80, 48, 26, "#8F6A2C"),
                *[G([(x, 80), (x + 4, 70), (x + 8, 80)], "#8F6A2C") for x in range(14, 62, 12)]])
land("pyramids", [G([(8, 106), (56, 34), (104, 106)], "#E8B25A"), G([(56, 34), (104, 106), (70, 106)], "#B9823A"),
                  G([(78, 106), (118, 52), (158, 106)], "#D9A04C"), G([(118, 52), (158, 106), (128, 106)], "#A66F2E"),
                  G([(0, 106), (20, 80), (40, 106)], "#C78F3F")], ground="#8A5A2A")
T = "#63D0B4"
land("liberty", [R(62, 88, 36, 18, "#B9A58F"), R(68, 80, 24, 10, "#A28D76"),
                 P("M70,80 L74,48 Q80,42 86,48 L92,80 Z", T), C(80, 40, 7, T),
                 *[L([(80, 36), (80 + 13 * math.cos(math.radians(a)), 36 + 13 * math.sin(math.radians(a)))], T, 2)
                   for a in (-150, -120, -90, -60, -30)],
                 L([(86, 52), (96, 36), (96, 24)], T, 5), R(92, 18, 8, 5, T), P("M96,6 Q103,12 96,18 Q90,12 96,6 Z", "#FFC530"),
                 R(68, 52, 8, 11, "#4FAE96", r=1)], ground="#1D4E7A")
W = "#F6EEF6"
land("tajmahal", [R(34, 66, 92, 40, W), P("M58,66 Q52,40 80,22 Q108,40 102,66 Z", W), L([(80, 12), (80, 24)], "#FFC530", 2),
                  P("M38,66 Q36,54 48,48 Q60,54 58,66 Z", W), P("M102,66 Q100,54 112,48 Q124,54 122,66 Z", W),
                  *[R(x, 36, 6, 70, W) for x in (14, 140)], *[C(x + 3, 35, 5, W) for x in (14, 140)],
                  P("M70,106 L70,84 Q80,70 90,84 L90,106 Z", "#8E6B9E"),
                  *[P(f"M{x},106 L{x},90 Q{x + 6},82 {x + 12},90 L{x + 12},106 Z", "#8E6B9E") for x in (42, 106)]])


def _pisa():
    def tilt(x, y):
        a = math.radians(8)
        dx, dy = x - 80, y - 106
        return (80 + dx * math.cos(a) - dy * math.sin(a), 106 + dx * math.sin(a) + dy * math.cos(a))
    out = []
    for floor in range(7):
        top, bot = 106 - (floor + 1) * 12, 106 - floor * 12
        out.append(G([tilt(66, top), tilt(94, top), tilt(94, bot), tilt(66, bot)], "#F2E3C8"))
        out.append(L([tilt(63, top), tilt(97, top)], "#C9AE84", 2.4))
        for x in (70, 76, 82, 88):
            out.append(G([tilt(x, top + 4), tilt(x + 3, top + 4), tilt(x + 3, bot - 1), tilt(x, bot - 1)], "#7A5F8A"))
    out.append(G([tilt(70, 12), tilt(90, 12), tilt(90, 22), tilt(70, 22)], "#E4CFA8"))
    return out


land("pisa", _pisa(), ground="#24573A")
S = "#FBF7FF"
land("opera", [R(16, 92, 128, 14, "#B08A80"), P("M28,92 Q34,56 70,44 Q60,70 66,92 Z", S),
               P("M52,92 Q60,40 100,26 Q86,62 92,92 Z", "#E9E2F5"), P("M80,92 Q92,50 124,42 Q112,68 116,92 Z", S),
               P("M118,92 Q130,70 100,62 Q112,78 104,92 Z", "#DCD3EE"), R(0, 106, 160, 14, "#17427A"),
               L([(10, 112), (50, 112)], "#4F8DD0", 2), L([(90, 115), (140, 115)], "#4F8DD0", 2)], ground="#17427A")


def _colosseum():
    out = [P("M20,106 L20,52 Q50,40 80,40 L104,40 L104,52 L124,56 L124,70 L140,72 L140,106 Z", "#E2BC86")]
    for row, (y, xs) in enumerate([(50, range(26, 100, 13)), (68, range(26, 118, 13)), (87, range(26, 132, 13))]):
        for x in xs:
            out.append(P(f"M{x},{y + 13} L{x},{y + 5} Q{x + 4},{y - 1} {x + 8},{y + 5} L{x + 8},{y + 13} Z", "#5A3550"))
    out += [L([(20, 64), (112, 64)], "#B98F58", 2), L([(20, 84), (140, 84)], "#B98F58", 2)]
    return out


land("colosseum", _colosseum())
ST, SD = "#A9A6B8", "#86839A"
land("stonehenge", [*[R(x, 62, 13, 44, ST, r=3) for x in (14, 36, 62, 84, 112, 132)],
                    R(12, 52, 40, 11, SD, r=3), R(59, 52, 41, 11, SD, r=3), R(110, 52, 37, 11, SD, r=3),
                    R(52, 88, 8, 18, SD, r=2)], ground="#2E6B3A")
land("towerbridge", [R(0, 88, 160, 7, "#4A78B8"), *[R(x, 34, 22, 72, "#C7B59A") for x in (38, 100)],
                     *[G([(x - 2, 34), (x + 11, 14), (x + 24, 34)], "#5B6E7A") for x in (38, 100)],
                     R(60, 40, 40, 5, "#4A78B8"), R(60, 52, 40, 4, "#4A78B8"),
                     P("M38,52 Q22,82 0,86 M122,52 Q138,82 160,86", None, stroke="#8FC3FF", sw=3),
                     *[R(x + 7, y, 8, 11, "#4A2E5E", r=4) for x in (38, 100) for y in (44, 64)]], ground="#17427A")
land("fuji", [P("M6,106 L64,32 Q80,26 96,32 L154,106 Z", "#3B3F8F"),
              P("M64,32 Q80,26 96,32 L110,50 L98,46 L90,56 L80,46 L70,56 L62,46 L50,50 Z", "#FFFFFF"),
              E(30, 100, 14, 8, "#FF8FC0"), E(136, 100, 16, 9, "#FF8FC0"), R(28, 102, 4, 6, K), R(134, 102, 4, 6, K)])
land("sphinx", [G([(96, 106), (130, 46), (160, 90), (160, 106)], "#C78F3F"),
                P("M18,106 L18,92 L40,92 L40,66 Q40,58 48,56 L52,38 Q66,26 80,38 L84,56 Q92,60 92,74 L126,78 Q140,82 138,106 Z", "#E8B25A"),
                P("M52,38 Q66,26 80,38 L88,62 L74,58 L72,46 L60,46 L58,58 L44,62 Z", "#A66F2E"),
                C(61, 49, 1.8, K), C(71, 49, 1.8, K), L([(61, 56), (71, 56)], K, 1.5)], ground="#8A5A2A")


# ---- flags (150 x 100) ---------------------------------------------------------------------------

def flag(name, el):
    ART["flag_" + name] = (150, 100, el)


def vbands(*c):
    w = 150 / len(c)
    return [R(i * w, 0, w + (0.2 if i < len(c) - 1 else 0), 100, col) for i, col in enumerate(c)]


def hbands(*c):
    h = 100 / len(c)
    return [R(0, i * h, 150, h + (0.2 if i < len(c) - 1 else 0), col) for i, col in enumerate(c)]


def nordic(bg, cross, inner=None):
    out = [R(0, 0, 150, 100, bg), R(42, 0, 20, 100, cross), R(0, 40, 150, 20, cross)]
    if inner:
        out += [R(47, 0, 10, 100, inner), R(0, 45, 150, 10, inner)]
    return out


flag("france", vbands("#0055A4", "#FFFFFF", "#EF4135"))
flag("italy", vbands("#009246", "#FFFFFF", "#CE2B37"))
flag("ireland", vbands("#169B62", "#FFFFFF", "#FF883E"))
flag("belgium", vbands("#000000", "#FDDA24", "#EF3340"))
flag("nigeria", vbands("#008751", "#FFFFFF", "#008751"))
flag("romania", vbands("#002B7F", "#FCD116", "#CE1126"))
flag("germany", hbands("#000000", "#DD0000", "#FFCE00"))
flag("netherlands", hbands("#AE1C28", "#FFFFFF", "#21468B"))
flag("austria", hbands("#C8102E", "#FFFFFF", "#C8102E"))
flag("poland", hbands("#FFFFFF", "#DC143C"))
flag("ukraine", hbands("#0057B7", "#FFD700"))
flag("japan", [R(0, 0, 150, 100, "#FFFFFF"), C(75, 50, 30, "#BC002D")])
flag("bangladesh", [R(0, 0, 150, 100, "#006A4E"), C(68, 50, 30, "#F42A41")])
flag("sweden", nordic("#006AA7", "#FECC02"))
flag("denmark", nordic("#C8102E", "#FFFFFF"))
flag("finland", nordic("#FFFFFF", "#003580"))
flag("norway", nordic("#BA0C2F", "#FFFFFF", "#00205B"))
flag("iceland", nordic("#02529C", "#FFFFFF", "#DC1E35"))
flag("switzerland", [R(0, 0, 150, 100, "#DA291C"), R(65, 20, 20, 60, "#FFFFFF"), R(45, 40, 60, 20, "#FFFFFF")])
flag("canada", [R(0, 0, 150, 100, "#FFFFFF"), R(0, 0, 37.5, 100, "#D80621"), R(112.5, 0, 37.5, 100, "#D80621"),
                G([(75, 15), (81, 27), (88, 24), (85, 44), (95, 34), (97, 40), (108, 38), (103, 52), (108, 55), (90, 68),
                   (92, 74), (77, 72), (78, 87), (72, 87), (73, 72), (58, 74), (60, 68), (42, 55), (47, 52), (42, 38),
                   (53, 40), (55, 34), (65, 44), (62, 24), (69, 27)], "#D80621")])
flag("uk", [R(0, 0, 150, 100, "#012169"), L([(0, 0), (150, 100)], "#FFFFFF", 20, cap="butt"), L([(150, 0), (0, 100)], "#FFFFFF", 20, cap="butt"),
            G([(0, 0), (75, 50), (71.3, 55.5), (-3.7, 5.5)], "#C8102E"), G([(75, 50), (150, 100), (146.3, 105.5), (71.3, 55.5)], "#C8102E"),
            G([(150, 0), (75, 50), (71.3, 44.5), (146.3, -5.5)], "#C8102E"), G([(75, 50), (0, 100), (-3.7, 94.5), (71.3, 44.5)], "#C8102E"),
            R(58, 0, 34, 100, "#FFFFFF"), R(0, 33, 150, 34, "#FFFFFF"), R(65, 0, 20, 100, "#C8102E"), R(0, 40, 150, 20, "#C8102E")])
flag("usa", [*[R(0, i * 100 / 13, 150, 100 / 13 + 0.2, "#B22234" if i % 2 == 0 else "#FFFFFF") for i in range(13)],
             R(0, 0, 66, 53.8, "#3C3B6E"),
             *[G(star_points(5.5 + col * 11 + (0 if row % 2 == 0 else 5.5), 5.4 + row * 5.4, 2.6, 1.1), "#FFFFFF")
               for row in range(9) for col in range(6 if row % 2 == 0 else 5)]])
flag("china", [R(0, 0, 150, 100, "#EE1C25"), G(star_points(25, 25, 15, 6), "#FFFF00"),
               *[G(star_points(x, y, 5, 2, start=rot), "#FFFF00") for x, y, rot in ((50, 10, 160), (60, 20, 190), (60, 35, -90), (50, 45, -60))]])
flag("india", [*hbands("#FF9933", "#FFFFFF", "#138808"), C(75, 50, 14, None, stroke="#000080", sw=2.4), C(75, 50, 3, "#000080"),
               *[L([(75, 50), (75 + 14 * math.cos(math.radians(i * 15)), 50 + 14 * math.sin(math.radians(i * 15)))], "#000080", 0.8) for i in range(24)]])
flag("greece", [*[R(0, i * 100 / 9, 150, 100 / 9 + 0.2, "#0D5EAF" if i % 2 == 0 else "#FFFFFF") for i in range(9)],
                R(0, 0, 55.6, 55.6, "#0D5EAF"), R(22.2, 0, 11.2, 55.6, "#FFFFFF"), R(0, 22.2, 55.6, 11.2, "#FFFFFF")])
flag("jamaica", [R(0, 0, 150, 100, "#009B3A"), G([(0, 0), (75, 50), (0, 100)], "#000000"), G([(150, 0), (75, 50), (150, 100)], "#000000"),
                 L([(0, 0), (150, 100)], "#FED100", 14, cap="butt"), L([(150, 0), (0, 100)], "#FED100", 14, cap="butt")])


# Harder flags for the grown-ups.
def disc_star(x, y, r, colour, rot=-90):
    return G(star_points(x, y, r, r * 0.4, start=rot), colour)


flag("estonia", hbands("#0072CE", "#000000", "#FFFFFF"))
flag("latvia", [R(0, 0, 150, 100, "#9E3039"), R(0, 40, 150, 20, "#FFFFFF")])
flag("lithuania", hbands("#FDB913", "#006A44", "#C1272D"))
flag("hungary", hbands("#CD2A3E", "#FFFFFF", "#436F4D"))
flag("bulgaria", hbands("#FFFFFF", "#00966E", "#D62612"))
flag("colombia", [R(0, 0, 150, 100, "#FCD116"), R(0, 50, 150, 25, "#003893"), R(0, 75, 150, 25, "#CE1126")])
flag("thailand", [R(0, 0, 150, 100, "#A51931"), R(0, 16.7, 150, 66.6, "#F4F5F8"), R(0, 33.3, 150, 33.4, "#2D2A4A")])
flag("vietnam", [R(0, 0, 150, 100, "#DA251D"), disc_star(75, 51, 30, "#FFFF00")])
flag("chile", [*hbands("#FFFFFF", "#D52B1E"), R(0, 0, 50, 50, "#0039A6"), disc_star(25, 26, 14, "#FFFFFF")])
flag("cuba", [*[R(0, i * 20, 150, 20.2 if i < 4 else 20, "#002A8F" if i % 2 == 0 else "#FFFFFF") for i in range(5)],
              G([(0, 0), (75, 50), (0, 100)], "#CF142B"), disc_star(25, 51, 13, "#FFFFFF")])
flag("czech", [*hbands("#FFFFFF", "#D7141A"), G([(0, 0), (75, 50), (0, 100)], "#11457E")])
flag("turkey", [R(0, 0, 150, 100, "#E30A17"), C(52, 50, 25, "#FFFFFF"), C(58.5, 50, 20, "#E30A17"),
                disc_star(85, 50, 12.5, "#FFFFFF", rot=180)])
flag("somalia", [R(0, 0, 150, 100, "#4189DD"), disc_star(75, 52, 28, "#FFFFFF")])
flag("ghana", [*hbands("#CE1126", "#FCD116", "#006B3F"), disc_star(75, 51, 17, "#000000")])
flag("senegal", [*vbands("#00853F", "#FDEF42", "#E31B23"), disc_star(75, 51, 16, "#00853F")])
flag("cameroon", [*vbands("#007A5E", "#CE1126", "#FCD116"), disc_star(75, 51, 16, "#FCD116")])
flag("mali", vbands("#14B53A", "#FCD116", "#CE1126"))
flag("peru", vbands("#D91023", "#FFFFFF", "#D91023"))
flag("luxembourg", hbands("#ED2939", "#FFFFFF", "#00A1DE"))
flag("gabon", hbands("#009E60", "#FCD116", "#3A75C4"))
flag("sierraleone", hbands("#1EB53A", "#FFFFFF", "#0072C6"))
flag("armenia", hbands("#D90012", "#0033A0", "#F2A800"))
flag("panama", [R(0, 0, 150, 100, "#FFFFFF"), R(75, 0, 75, 50, "#DA121A"), R(0, 50, 75, 50, "#072357"),
                disc_star(37.5, 26, 14, "#072357"), disc_star(112.5, 76, 14, "#DA121A")])
flag("morocco", [R(0, 0, 150, 100, "#C1272D"),
                 G([(75 + 24 * math.cos(math.radians(-90 + i * 144)), 52 + 24 * math.sin(math.radians(-90 + i * 144))) for i in range(5)],
                   None, stroke="#006233", sw=3.4)])
flag("pakistan", [R(0, 0, 150, 100, "#01411C"), R(0, 0, 37.5, 100, "#FFFFFF"), C(92, 50, 26, "#FFFFFF"), C(100, 44, 23, "#01411C"),
                  disc_star(108, 33, 10, "#FFFFFF", rot=-50)])
flag("botswana", [R(0, 0, 150, 100, "#6DA9D2"), R(0, 37, 150, 26, "#FFFFFF"), R(0, 42, 150, 16, "#000000")])
flag("qatar", [R(0, 0, 150, 100, "#8A1538"),
               G([(0, 0), (42, 0)] + [pt for i in range(9) for pt in ((60, (i + 0.5) * 100 / 9), (42, (i + 1) * 100 / 9))] + [(0, 100)], "#FFFFFF")])
flag("bahamas", [*hbands("#00ABC9", "#FAE042", "#00ABC9"), G([(0, 0), (68, 50), (0, 100)], "#000000")])
flag("argentina", [*hbands("#74ACDF", "#FFFFFF", "#74ACDF"), G(star_points(75, 50, 15, 8, 16), "#F6B40E"), C(75, 50, 8, "#F6B40E")])
flag("brazil", [R(0, 0, 150, 100, "#009C3B"), G([(75, 10), (138, 50), (75, 90), (12, 50)], "#FFDF00"), C(75, 50, 22, "#002776"),
                P("M54,44 Q76,40 97,57", None, stroke="#FFFFFF", sw=4, cap="butt")])
flag("southafrica", [R(0, 0, 150, 50, "#E03C31"), R(0, 50, 150, 50, "#001489"),
                     L([(0, 0), (60, 50), (0, 100)], "#FFFFFF", 33, cap="butt"), L([(58, 50), (150, 50)], "#FFFFFF", 33, cap="butt"),
                     L([(0, 0), (60, 50), (0, 100)], "#007749", 20, cap="butt"), L([(58, 50), (150, 50)], "#007749", 20, cap="butt"),
                     G([(0, 14), (43, 50), (0, 86)], "#FFB81C"), G([(0, 24), (31, 50), (0, 76)], "#000000")])


# More flags from around the world.
flag("russia", hbands("#FFFFFF", "#0039A6", "#D52B1E"))
flag("indonesia", hbands("#CE1126", "#FFFFFF"))
flag("guinea", vbands("#CE1126", "#FCD116", "#009460"))
flag("ivorycoast", vbands("#FF8200", "#FFFFFF", "#009A44"))
flag("gambia", [R(0, 0, 150, 100, "#CE1126"), R(0, 33.3, 150, 33.4, "#FFFFFF"), R(0, 38.9, 150, 22.2, "#0C1C8C"),
                R(0, 66.7, 150, 33.3, "#3A7728")])
flag("costarica", [R(0, 0, 150, 100, "#002B7F"), R(0, 16.7, 150, 66.6, "#FFFFFF"), R(0, 33.3, 150, 33.4, "#CE1126")])
flag("laos", [R(0, 0, 150, 100, "#CE1126"), R(0, 25, 150, 50, "#002868"), C(75, 50, 20, "#FFFFFF")])
flag("palau", [R(0, 0, 150, 100, "#4AADD6"), C(66, 50, 30, "#FFDE00")])
flag("madagascar", [R(0, 0, 150, 50, "#FC3D32"), R(0, 50, 150, 50, "#007E3A"), R(0, 0, 50, 100, "#FFFFFF")])
flag("benin", [R(0, 0, 150, 50, "#FCD116"), R(0, 50, 150, 50, "#E8112D"), R(0, 0, 60, 100, "#008751")])
flag("uae", [*hbands("#00732F", "#FFFFFF", "#000000"), R(0, 0, 40, 100, "#FF0000")])
flag("kuwait", [*hbands("#007A3D", "#FFFFFF", "#CE1126"), G([(0, 0), (40, 33.3), (40, 66.7), (0, 100)], "#000000")])
flag("jordan", [*hbands("#000000", "#FFFFFF", "#007A3D"), G([(0, 0), (75, 50), (0, 100)], "#CE1126"),
                G(star_points(26, 50, 9, 4.5, 7), "#FFFFFF")])
flag("sudan", [*hbands("#D21034", "#FFFFFF", "#000000"), G([(0, 0), (52, 50), (0, 100)], "#007229")])
flag("bolivia", hbands("#D52B1E", "#F9E300", "#007934"))
flag("yemen", hbands("#CE1126", "#FFFFFF", "#000000"))
flag("mauritius", hbands("#EA2839", "#1A206D", "#FFD500", "#00A551"))
flag("scotland", [R(0, 0, 150, 100, "#005EB8"),
                  G([(0, 0), (16, 0), (150, 89), (150, 100), (134, 100), (0, 11)], "#FFFFFF"),
                  G([(150, 0), (150, 11), (16, 100), (0, 100), (0, 89), (134, 0)], "#FFFFFF")])
flag("england", [R(0, 0, 150, 100, "#FFFFFF"), R(65, 0, 20, 100, "#CE1124"), R(0, 40, 150, 20, "#CE1124")])
flag("greenland", [*hbands("#FFFFFF", "#D00C33"), P("M26,50 A33,33 0 0,1 92,50 Z", "#D00C33"),
                   P("M26,50 A33,33 0 0,0 92,50 Z", "#FFFFFF")])
flag("micronesia", [R(0, 0, 150, 100, "#75B2DD"),
                    *[disc_star(x, y, 9, "#FFFFFF") for x, y in ((75, 22), (75, 78), (47, 50), (103, 50))]])
flag("maldives", [R(0, 0, 150, 100, "#D21034"), R(36, 24, 78, 52, "#007E3A"), C(74, 50, 17, "#FFFFFF"), C(81, 50, 15, "#007E3A")])
flag("djibouti", [*hbands("#6AB2E7", "#12AD2B"), G([(0, 0), (86, 50), (0, 100)], "#FFFFFF"), disc_star(30, 51, 14, "#D7141A")])
flag("trinidad", [R(0, 0, 150, 100, "#CE1126"), G([(0, 0), (40, 0), (150, 100), (110, 100)], "#FFFFFF"),
                  G([(6, 0), (34, 0), (144, 100), (116, 100)], "#000000")])
flag("tanzania", [R(0, 0, 150, 100, "#1EB53A"), G([(0, 100), (150, 0), (150, 100)], "#00A3DD"),
                  G([(0, 100), (0, 70), (105, 0), (150, 0), (150, 30), (45, 100)], "#FCD116"),
                  G([(0, 100), (0, 80), (120, 0), (150, 0), (150, 20), (30, 100)], "#000000")])
flag("seychelles", [G([(0, 100), (0, 0), (50, 0)], "#003F87"), G([(0, 100), (50, 0), (100, 0)], "#FCD856"),
                    G([(0, 100), (100, 0), (150, 0), (150, 33.3)], "#D62828"), G([(0, 100), (150, 33.3), (150, 66.6)], "#FFFFFF"),
                    G([(0, 100), (150, 66.6), (150, 100)], "#007A3D")])
flag("nepal", [G([(36, 3), (114, 52), (70, 52), (118, 97), (36, 97)], "#DC143C", stroke="#003893", sw=4),
               C(58, 32, 10, "#FFFFFF"), C(58, 26, 11, "#DC143C"), G(star_points(58, 34, 5, 2.5, 8), "#FFFFFF"),
               G(star_points(61, 74, 14, 8, 12), "#FFFFFF")])
flag("guyana", [R(0, 0, 150, 100, "#009E49"), G([(0, 0), (150, 50), (0, 100)], "#FFFFFF"), G([(0, 5), (138, 50), (0, 95)], "#FCD116"),
                G([(0, 0), (76, 50), (0, 100)], "#000000"), G([(0, 8), (65, 50), (0, 92)], "#CE1126")])
flag("suriname", [R(0, 0, 150, 100, "#377E3F"), R(0, 20, 150, 60, "#FFFFFF"), R(0, 30, 150, 40, "#B40A2D"),
                  disc_star(75, 51, 17, "#ECC81D")])
flag("bahrain", [R(0, 0, 150, 100, "#CE1126"),
                 G([(0, 0), (42, 0)] + [pt for i in range(5) for pt in ((62, (i + 0.5) * 20), (42, (i + 1) * 20))] + [(0, 100)], "#FFFFFF")])


# ---- avatars (on a coloured disc supplied by the app) -----------------------------------------

def avatar(name, el):
    ART["avatar_" + name] = (100, 100, el)


for who in ("fox", "cat", "panda", "lion", "owl", "penguin", "frog", "octopus"):
    avatar(who, ART["animal_" + who][2])

avatar("robot", [L([(50, 6), (50, 20)], "#C9D2F0", 4), C(50, 7, 5.5, "#FF4D8D"), R(6, 42, 10, 24, "#8A93C0", r=4),
                 R(84, 42, 10, 24, "#8A93C0", r=4), R(14, 20, 72, 64, "#C9D2F0", r=18), R(22, 32, 56, 30, "#1B1F4A", r=13),
                 C(38, 47, 7.5, "#41F0FF"), C(62, 47, 7.5, "#41F0FF"), C(40, 44.5, 2.4, "#FFFFFF"), C(64, 44.5, 2.4, "#FFFFFF"),
                 R(36, 68, 28, 8, "#5A6390", r=4), L([(43, 68), (43, 76)], "#C9D2F0", 1.6), L([(50, 68), (50, 76)], "#C9D2F0", 1.6),
                 L([(57, 68), (57, 76)], "#C9D2F0", 1.6), R(38, 86, 24, 10, "#8A93C0", r=3)])
avatar("alien", [L([(36, 20), (26, 5)], "#7CF06A", 4), L([(64, 20), (74, 5)], "#7CF06A", 4), C(26, 5, 5, "#FFE14D"),
                 C(74, 5, 5, "#FFE14D"), P("M50,14 Q92,16 88,50 Q82,80 50,94 Q18,80 12,50 Q8,16 50,14 Z", "#7CF06A"),
                 E(33, 48, 12, 16, "#160F33", rot=-30), E(67, 48, 12, 16, "#160F33", rot=30), C(36, 43, 4, "#FFFFFF"),
                 C(64, 43, 4, "#FFFFFF"), smile(50, 72, 9, 3, "#1C5E1A")])
avatar("astronaut", [E(50, 90, 33, 18, "#E8ECFA"), R(40, 80, 20, 12, "#FF7A29", r=3), C(50, 46, 38, "#F4F6FF"),
                     R(8, 36, 10, 22, "#B8C0DD", r=4), R(82, 36, 10, 22, "#B8C0DD", r=4),
                     E(50, 48, 28, 25, "#27306E"), E(50, 54, 19, 17, "#C98A5E"), *eyes(43, 57, 51, 3.2), smile(50, 61, 6, 2.2),
                     P("M32,42 Q34,30 46,28", None, stroke="#8FE3FF", sw=3.5)])
avatar("unicorn", [G([(50, -2), (42, 32), (58, 32)], "#FFD23F"), L([(46, 18), (55, 14)], "#E8A200", 2), L([(44, 26), (57, 22)], "#E8A200", 2),
                   G([(20, 40), (20, 14), (40, 28)], "#F7F2FF"), G([(80, 40), (80, 14), (60, 28)], "#F7F2FF"),
                   C(22, 46, 13, "#FF6FB1"), C(16, 62, 12, "#B27CFF"), C(20, 78, 11, "#41C9FF"),
                   E(52, 56, 29, 34, "#F7F2FF"), E(52, 76, 20, 15, "#FFC4DE"), C(45, 76, 2.4, "#B0487A"), C(59, 76, 2.4, "#B0487A"),
                   smile(52, 82, 6, 2), C(40, 30, 9, "#FF6FB1"), C(52, 28, 8, "#B27CFF"), *eyes(40, 66, 54, 4)])
avatar("dragon", [G([(22, 34), (10, 6), (40, 22)], "#FFC530"), G([(78, 34), (90, 6), (60, 22)], "#FFC530"),
                  G([(14, 50), (0, 40), (6, 64)], "#1FA66A"), G([(86, 50), (100, 40), (94, 64)], "#1FA66A"),
                  E(50, 52, 37, 34, "#2FD38A"), E(50, 70, 27, 19, "#7BEBB5"), E(41, 66, 3.4, 4.4, "#14603F"),
                  E(59, 66, 3.4, 4.4, "#14603F"), smile(50, 76, 11, 2.6), G([(40, 80), (43, 88), (47, 81)], "#FFFFFF"),
                  G([(53, 81), (57, 88), (60, 80)], "#FFFFFF"), *eyes(34, 66, 44, 5),
                  G([(42, 20), (50, 6), (58, 20)], "#FFC530")])


# ---- logo and interface marks ----------------------------------------------------------------------

def logo():
    # Two brain hemispheres split by a lightning bolt.
    left = ("M46,14 C38,8 26,11 24,20 C14,20 8,29 12,38 C4,43 4,56 12,61 C9,71 17,80 27,78 "
            "C29,87 40,90 47,84 Z")
    right = ("M54,14 C62,8 74,11 76,20 C86,20 92,29 88,38 C96,43 96,56 88,61 C91,71 83,80 73,78 "
             "C71,87 60,90 53,84 Z")
    folds = dict(stroke="#FFFFFF", sw=2.4, a=0.75)
    return [P(left, grad("#38D6FF", "#4C63FF", 0, 10, 50, 90)), P(right, grad("#B56BFF", "#FF4FB0", 50, 10, 100, 90)),
            P("M24,22 Q34,24 33,34 M13,40 Q24,38 27,47 Q30,55 22,58 M28,76 Q28,66 39,66 M38,18 Q36,26 44,30", None, **folds),
            P("M76,22 Q66,24 67,34 M87,40 Q76,38 73,47 Q70,55 78,58 M72,76 Q72,66 61,66 M62,18 Q64,26 56,30", None, **folds),
            G([(60, 2), (31, 55), (47, 55), (38, 98), (71, 41), (53, 41)], grad("#FFF27A", "#FF9D1E", 40, 0, 60, 100),
              stroke="#1B0B45", sw=3)]


ART["logo"] = (100, 100, logo())
ART["icon_crown"] = (100, 100, [G([(8, 30), (30, 52), (50, 18), (70, 52), (92, 30), (82, 78), (18, 78)], "#FFD23F", stroke="#B57E00", sw=2),
                                R(18, 80, 64, 10, "#FFB400", r=3), C(8, 28, 6, "#FF5D8F"), C(50, 16, 6, "#41E0FF"), C(92, 28, 6, "#FF5D8F")])
ART["icon_bolt"] = (100, 100, [G([(60, 2), (20, 58), (46, 58), (36, 98), (80, 40), (54, 40)], grad("#FFF27A", "#FF9D1E", 40, 0, 60, 100))])
ART["icon_trophy"] = (100, 100, [P("M24,14 Q6,14 10,32 Q14,46 30,46 M76,14 Q94,14 90,32 Q86,46 70,46", None, stroke="#FFB400", sw=7),
                                 P("M24,8 L76,8 L74,38 Q72,62 50,62 Q28,62 26,38 Z", "#FFD23F"), R(44, 60, 12, 18, "#FFB400"),
                                 R(30, 76, 40, 10, "#FFD23F", r=3), R(24, 86, 52, 10, "#7A4FD6", r=3),
                                 G(star_points(50, 32, 13, 5.5), "#FFF6C2")])


# Where the close-up pictures look: (x, y, how many times bigger).
ZOOM = {
    "obj_football": (62, 38, 3.2), "obj_clock": (64, 46, 3.0), "obj_banana": (30, 24, 3.0), "obj_guitar": (50, 64, 3.0),
    "obj_lightbulb": (50, 50, 3.0), "obj_bicycle": (42, 46, 3.2), "obj_scissors": (50, 58, 3.0), "obj_key": (78, 52, 3.0),
    "obj_umbrella": (40, 48, 2.6), "obj_drum": (50, 62, 3.0), "obj_glasses": (50, 52, 3.0), "obj_rocket": (50, 40, 3.0),
    "obj_cup": (74, 54, 2.8), "obj_house": (34, 60, 2.8), "obj_tree": (46, 62, 2.8), "animal_zebra": (38, 48, 3.0),
    "animal_giraffe": (48, 76, 3.0), "animal_snail": (42, 50, 2.6), "animal_butterfly": (40, 30, 2.6),
    "animal_bee": (64, 58, 3.0), "animal_turtle": (55, 50, 3.0),
    "animal_fish": (50, 50, 2.8), "animal_owl": (36, 40, 2.8), "animal_snake": (48, 62, 2.8),
}


# ---- writing ---------------------------------------------------------------------------------------

def svg_paint(value, gid, defs):
    if isinstance(value, tuple):
        _, c1, c2, x1, y1, x2, y2 = value
        defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">'
                    f'<stop offset="0" stop-color="{c1}"/><stop offset="1" stop-color="{c2}"/></linearGradient>')
        return f"url(#{gid})"
    return value or "none"


def to_svg(name):
    w, h, els = ART[name]
    defs, body = [], []
    for i, e in enumerate(els):
        fill = svg_paint(e["fill"], f"{name}{i}", defs)
        attrs = f'd="{e["d"]}" fill="{fill}" fill-opacity="{e["a"]}"'
        if e["stroke"]:
            attrs += (f' stroke="{e["stroke"]}" stroke-width="{n(e["sw"])}" stroke-opacity="{e["a"]}" '
                      f'stroke-linecap="{e["cap"]}" stroke-linejoin="round"')
        body.append(f"<path {attrs}/>")
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">'
            f'<defs>{"".join(defs)}</defs>{"".join(body)}</svg>')


def to_vector(name):
    w, h, els = ART[name]
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- Drawn by tools/art.py. Do not edit by hand. -->',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"',
           f'    android:width="{w}dp" android:height="{h}dp" android:viewportWidth="{w}" android:viewportHeight="{h}">']
    for e in els:
        attrs = [f'android:pathData="{e["d"]}"']
        g = None
        if isinstance(e["fill"], tuple):
            g = e["fill"]
        elif e["fill"]:
            attrs.append(f'android:fillColor="{e["fill"]}"')
        if e["a"] < 1:
            attrs.append(f'android:fillAlpha="{e["a"]}"')
        if e["stroke"]:
            attrs += [f'android:strokeColor="{e["stroke"]}"', f'android:strokeWidth="{n(e["sw"])}"',
                      f'android:strokeLineCap="{e["cap"]}"', 'android:strokeLineJoin="round"']
            if e["a"] < 1:
                attrs.append(f'android:strokeAlpha="{e["a"]}"')
        if g:
            _, c1, c2, x1, y1, x2, y2 = g
            out.append(f'    <path {" ".join(attrs)}>')
            out.append('        <aapt:attr name="android:fillColor">')
            out.append(f'            <gradient android:type="linear" android:startX="{x1}" android:startY="{y1}" '
                       f'android:endX="{x2}" android:endY="{y2}" android:startColor="{c1}" android:endColor="{c2}" />')
            out.append('        </aapt:attr>')
            out.append('    </path>')
        else:
            out.append(f'    <path {" ".join(attrs)} />')
    out.append("</vector>")
    return "\n".join(out) + "\n"


# Avatars that are earned by playing.
avatar("tiger", [
    C(24, 26, 13, "#F6921E"), C(76, 26, 13, "#F6921E"), C(24, 27, 6.5, "#FFD9C2"), C(76, 27, 6.5, "#FFD9C2"),
    E(50, 55, 39, 36, "#F6921E"),
    G([(43, 19), (50, 37), (57, 19)], "#2B1A10"), G([(30, 23), (38, 36), (42, 21)], "#2B1A10"), G([(70, 23), (62, 36), (58, 21)], "#2B1A10"),
    G([(11, 48), (27, 53), (11, 58)], "#2B1A10"), G([(89, 48), (73, 53), (89, 58)], "#2B1A10"),
    G([(13, 64), (28, 66), (17, 73)], "#2B1A10"), G([(87, 64), (72, 66), (83, 73)], "#2B1A10"),
    E(50, 71, 22, 17, "#FFF3E0"), *eyes(36, 64, 50),
    G([(43, 63), (57, 63), (50, 71)], "#FF6FA5"), L([(50, 71), (50, 75)], "#2B1A10", 2.2), smile(43, 75, 7, 2.2), smile(57, 75, 7, 2.2),
])

avatar("wizard", [
    E(50, 62, 26, 24, "#FFD3AE"),
    P("M24,62 Q22,92 50,98 Q78,92 76,62 Q66,74 50,73 Q34,74 24,62 Z", "#F1F1FA"),
    P("M36,73 Q50,66 64,73 Q50,80 36,73 Z", "#FFFFFF"), *eyes(40, 60, 57, 3.6),
    C(50, 66, 4.2, "#F4B183"), *cheeks(32, 68, 66),
    P("M52,1 Q60,22 78,46 L22,46 Q38,26 52,1 Z", "#5B3FC4"), E(50, 46, 38, 8, "#7A4DFF"),
    G(star_points(47, 28, 7.5, 3.2), "#FFD23F"), G(star_points(62, 39, 4, 1.7), "#FFD23F"), G(star_points(36, 39, 3.2, 1.4), "#FFD23F"),
])

avatar("ghost", [
    P("M16,88 L16,46 Q16,8 50,8 Q84,8 84,46 L84,88 Q76,100 68,88 Q59,76 50,88 Q41,100 32,88 Q24,76 16,88 Z", "#F4F7FF"),
    E(37, 43, 7, 10, "#1B1035"), E(63, 43, 7, 10, "#1B1035"), C(39.5, 39, 2.6, "#FFFFFF"), C(65.5, 39, 2.6, "#FFFFFF"),
    E(50, 63, 7, 8, "#1B1035"), E(50, 66, 4, 3.5, "#FF6FA5"), *cheeks(26, 74, 57),
])

avatar("knight", [
    P("M50,20 Q44,2 66,3 Q86,6 82,24 Q70,12 50,20 Z", "#FF4D5E"),
    P("M18,52 Q18,16 50,16 Q82,16 82,52 L82,82 Q66,96 50,96 Q34,96 18,82 Z", "#C3CBE6"),
    L([(50, 17), (50, 40)], "#8A93C0", 5), R(22, 40, 56, 17, "#1B1F4A", r=8),
    C(38, 48.5, 4.2, "#41F0FF"), C(62, 48.5, 4.2, "#41F0FF"),
    R(46.5, 57, 7, 34, "#8A93C0", r=3),
    C(31, 68, 2.4, "#5A6390"), C(31, 77, 2.4, "#5A6390"), C(69, 68, 2.4, "#5A6390"), C(69, 77, 2.4, "#5A6390"),
    C(22, 61, 3.2, "#FFD23F"), C(78, 61, 3.2, "#FFD23F"),
])


def main():
    os.makedirs(RES, exist_ok=True)
    os.makedirs(os.path.dirname(REG), exist_ok=True)
    for name in ART:
        with open(os.path.join(RES, f"art_{name}.xml"), "w") as f:
            f.write(to_vector(name))
    with open(REG, "w") as f:
        f.write("package com.brainstorm.tv.ui\n\nimport com.brainstorm.tv.R\n\n")
        f.write("// Written by tools/art.py. Do not edit by hand.\n")
        f.write("object ArtRegistry {\n    private val art: Map<String, Int> = mapOf(\n")
        for name in sorted(ART):
            f.write(f'        "{name}" to R.drawable.art_{name},\n')
        f.write("    )\n\n    /** Centre (as fractions of the picture) and scale for close-up questions. */\n")
        f.write("    private val zoom: Map<String, Triple<Float, Float, Float>> = mapOf(\n")
        for name, (x, y, k) in sorted(ZOOM.items()):
            w, h, _ = ART[name]
            f.write(f'        "{name}" to Triple({x / w:.3f}f, {y / h:.3f}f, {k}f),\n')
        f.write("    )\n\n    fun get(name: String): Int? = art[name]\n\n")
        f.write("    fun zoomFor(name: String): Triple<Float, Float, Float> = zoom[name] ?: Triple(0.5f, 0.5f, 3f)\n}\n")
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        os.makedirs(out, exist_ok=True)
        for name in ART:
            with open(os.path.join(out, name + ".svg"), "w") as f:
                f.write(to_svg(name))
    print(f"{len(ART)} pictures written")


if __name__ == "__main__":
    main()
