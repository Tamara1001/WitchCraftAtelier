"""Pens as real 3D models, and the arrows that show where a spell leaves the paper. Run from the project folder."""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path("src/main/resources/assets/witchcraft")
COLOURS = {
    "gold": (226, 166, 58), "gold_dark": (164, 104, 38), "nib": (205, 209, 218), "nib_dark": (140, 146, 160), "lapis": (30, 42, 140),
    "quill": (244, 234, 208), "quill_dark": (216, 200, 166), "quill_tip": (170, 160, 146),
    "fine": (72, 34, 112), "fine_dark": (44, 20, 74), "fine_ring": (74, 108, 214),
    "medium": (104, 58, 40), "medium_dark": (66, 34, 24), "medium_ring": (44, 138, 92),
    "broad": (30, 104, 118), "broad_dark": (18, 66, 80), "broad_ring": (196, 48, 62),
    "chisel": (36, 56, 158), "chisel_dark": (22, 32, 102), "chisel_ring": (232, 134, 40),
    "poster": (156, 34, 48), "poster_dark": (98, 18, 32), "poster_ring": (124, 62, 190)}
NAMES = list(COLOURS)


def write(path, data):
    path = ASSETS / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=1) + "\n", "utf-8")


# One 4x4 swatch per colour, with a lighter edge so flat faces don't look like plastic.
swatches = Image.new("RGBA", (32, 32))
for i, colour in enumerate(COLOURS.values()):
    for y in range(4):
        for x in range(4):
            k = 1.14 if x == 0 else .9 if x == 3 else 1
            swatches.putpixel((i % 8 * 4 + x, i // 8 * 4 + y), tuple(min(255, int(c * k)) for c in colour) + (255,))
(ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)
swatches.save(ASSETS / "textures/item/pens.png")


def box(colour, x0, y0, z0, x1, y1, z1):
    i = NAMES.index(colour)
    u, v = i % 8 * 2, i // 8 * 2
    face = {"uv": [u, v, u + 2, v + 2], "texture": "#pens"}
    r = lambda *n: [round(a, 3) for a in n]
    return {"from": r(x0, y0, z0), "to": r(x1, y1, z1), "faces": {f: face for f in ("north", "south", "east", "west", "up", "down")}}


def ring(colour, y0, y1, r):
    """Two crossed boxes: an octagon seen from above."""
    n = r * .55
    return [box(colour, 8 - r, y0, 8 - n, 8 + r, y1, 8 + n), box(colour, 8 - n, y0, 8 - r, 8 + n, y1, 8 + r)]


def pen(name, nib, body, quill):
    dark, accent, y, out = name + "_dark", name + "_ring", 0, []

    def add(colour, height, r):
        nonlocal y
        out.extend(ring(colour, y, y + height, r))
        y += height

    if nib == "point":
        for h, r in ((.8, .22), (.9, .42), (.9, .6)):
            add("nib", h, r)
    else:
        for h, w in ((.7, nib), (.8, nib * .86), (.9, nib * .6)):
            out.append(box("nib", 8 - w, y, 7.72, 8 + w, y + h, 8.28))
            y += h
        for x in (-.5, 0, .5):
            out.append(box("nib_dark", 8 + x * nib - .08, .3, 7.68, 8 + x * nib + .08, 1.5, 8.32))
    add("gold", .5, .95), add("gold_dark", .25, .85), add("gold", .5, 1), add("gold_dark", .25, .9), add("gold", .4, 1.05)
    add(name, 1.4 * body, .82), add(name, 1.6 * body, .92), add(name, 1.2 * body, 1)
    add(accent, .5, 1.12), add("gold", .6, 1.22)
    lapis = y
    add("lapis", 2.6 * body, .92)
    for x, z in ((-.35, -1), (.35, -1), (-.35, 1), (.35, 1)):
        out.append(box("gold", 8 + x - .1, lapis, 8 + z * .95 - .1, 8 + x + .1, y, 8 + z * .95 + .1))
    add("gold_dark", .4, 1.1), add(name, .7, 1.12), add("gold", .3, 1.3), add(name, 2.6 * body, 1.22), add(dark, .4, 1.26), add("gold", .3, 1.28)
    add(name, 1.5 * body, 1.05), add(accent, .3, 1), add("gold", .5, .95), add("gold", .5, .6)
    if quill:
        add("quill", .8 * quill, .2)
        widths = (.7, 1.3, 1.7, 1.85, 1.8, 1.5, 1.05, .6)
        for i, w in enumerate(widths):
            bend = -(i / 7) ** 2 * 2.6 * quill
            h = .95 * quill
            colour = "quill_tip" if i > 5 else "quill"
            out.append(box(colour, 8 + bend - w * .75 * quill, y, 7.85, 8 + bend + w * .75 * quill, y + h, 8.15))
            out.append(box("quill_dark", 8 + bend - .13, y, 7.78, 8 + bend + .13, y + h, 8.22))
            y += h
    else:
        add("gold", .7, .85), add("gold", .5, .5), add("gold_dark", .4, .22)
    return out, y


def display(length):
    """The icon lies along the diagonal of the slot; in the hand the nib points down and forward."""
    s = min(1.0, 19 / length)
    off = (length / 2 - 8) * s
    a = math.radians(-45)
    gui = [round(off * math.sin(a), 2), round(-off * math.cos(a), 2), 0]
    third = {"rotation": [-35, 0, 0], "translation": [0, 1.5, 1.5], "scale": [.62] * 3}
    # The way a right hand writes: the nib down and to the left, the other end over the shoulder. The game mirrors it for the left one.
    first = {"rotation": [25, 0, -42], "translation": [-1, 2.6, -1], "scale": [.4] * 3}
    # Fatter than it is, or the icon would be two pixels wide.
    return {"gui": {"rotation": [0, 0, -45], "translation": gui, "scale": [1.35, round(s, 3), 1.35]},
            "fixed": {"rotation": [0, 180, -45], "translation": gui, "scale": [round(s, 3)] * 3},
            "ground": {"rotation": [0, 0, 90], "translation": [0, 2, 0], "scale": [.5] * 3},
            "thirdperson_righthand": third, "thirdperson_lefthand": third,
            "firstperson_righthand": first, "firstperson_lefthand": first}


for name, nib, body, quill in (("fine", "point", 1, 0), ("medium", "point", 1.1, 0), ("broad", .75, 1.15, .75), ("chisel", 1.35, 1.25, .85), ("poster", 1.9, 1.38, .92)):
    elements, length = pen(name, nib, body, quill)
    write(f"models/item/{name}_pen.json", {"textures": {"pens": "witchcraft:item/pens", "particle": "witchcraft:item/pens"}, "gui_light": "front",
                                           "display": display(length), "elements": elements})
    write(f"items/{name}_pen.json", {"model": {"type": "minecraft:model", "model": f"witchcraft:item/{name}_pen"}})
    print(name, "elements", len(elements), "length", round(length, 1))

# Corners and arrowheads around the paper, white so the game can tint them.
flow = Image.new("RGBA", (64, 64))
d = ImageDraw.Draw(flow)
for turn in range(4):
    layer = Image.new("RGBA", (64, 64))
    e = ImageDraw.Draw(layer)
    e.line((1, 1, 12, 1), (255,) * 4, 2)
    e.line((1, 1, 1, 12), (255,) * 4, 2)
    e.polygon([(27, 5), (32, 0), (37, 5), (32, 3)], (255,) * 4)
    flow.alpha_composite(layer.rotate(90 * turn))
flow.save(ASSETS / "textures/canvas/flow.png")
