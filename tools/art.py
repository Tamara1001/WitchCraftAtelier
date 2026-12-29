"""Draws the base art of the mod: papers, icons, particles and the grimoire. Run it from the project root.

Every picture is a plain PNG under src/main/resources/assets/witchcraft/textures, so any of them can be repainted by
hand. Running the script again overwrites them.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path("src/main/resources/assets/witchcraft")
PAPER = [(214, 193, 152), (228, 211, 174), (235, 221, 189), (242, 231, 204)]
EDGE = (176, 146, 101)
OUTLINE = (58, 42, 51)
rng = random.Random(7)


def save(image, path):
    target = ASSETS / "textures" / f"{path}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


def write(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2) + "\n", encoding="utf8", newline="\n")


def paper(w, h, wear=1.0, lines=False):
    """Paper with blotches of three tones, a worn border and dog-eared corners."""
    im = Image.new("RGBA", (w, h))
    waves = [(rng.uniform(.03, .16), rng.uniform(.03, .16), rng.uniform(0, 6)) for _ in range(5)]
    for y in range(h):
        for x in range(w):
            v = sum(math.sin(x * a + y * b + c) for a, b, c in waves) / 5 + rng.uniform(-.18, .18)
            tone = PAPER[3] if v > .3 else PAPER[2] if v > -.25 else PAPER[1]
            border = min(x, y, w - 1 - x, h - 1 - y)
            if border < 1 + rng.random() * 1.5 * wear:
                tone = EDGE
            elif border < 3 + rng.random() * 2 * wear:
                tone = PAPER[0]
            if lines and y % 8 == 7 and 5 < x < w - 5:
                tone = PAPER[0]
            im.putpixel((x, y), tone + (255,))
    return im


def sprite(rows, palette):
    im = Image.new("RGBA", (len(rows[0]), len(rows)))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in palette:
                im.putpixel((x, y), palette[c] + (255,))
    return im


# ------------------------------------------------------------------ canvases and their items

SIZES = {"small_sheet": (28, 28), "sheet": (44, 44), "large_sheet": (80, 80), "poster": (80, 112), "notebook": (28, 38)}
for name, (w, h) in SIZES.items():
    save(paper(w, h, lines=name == "notebook"), f"canvas/{name}")
save(paper(44, 44, 1.6).point(lambda v: v), "canvas/back")


def sheet_icon(w, h, seal, notebook=False, colour=(58, 42, 51)):
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    x, y = (16 - w) // 2, (16 - h) // 2
    d.rectangle((x, y, x + w - 1, y + h - 1), PAPER[2] + (255,), (122, 92, 58, 255))
    d.line((x + 1, y + h - 2, x + w - 2, y + h - 2), PAPER[0] + (255,))
    d.line((x + 1, y + 1, x + w - 2, y + 1), PAPER[3] + (255,))
    r = seal
    d.ellipse((8 - r, 8 - r, 7 + r, 7 + r), None, colour + (255,))
    im.putpixel((7, 7), (194, 66, 34, 255))
    im.putpixel((8, 8), (194, 66, 34, 255))
    if r > 3:
        for p in ((7, 6), (8, 7), (7, 8)):
            im.putpixel(p, (194, 66, 34, 255))
    if notebook:
        for i in range(y, y + h, 2):
            im.putpixel((x, i), (110, 60, 46, 255))
            im.putpixel((x + 1, i), (60, 34, 34, 255))
    return im


save(sheet_icon(9, 9, 2), "item/small_sheet")
save(sheet_icon(12, 12, 3), "item/sheet")
save(sheet_icon(15, 15, 5), "item/large_sheet")
save(sheet_icon(12, 16, 4), "item/poster")
save(sheet_icon(11, 14, 3, True), "item/notebook")
for name in SIZES:
    write(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"witchcraft:item/{name}"}})
    # In third person the paper faces forward, not sideways like a sword.
    held = {"rotation": [0, 90, 0], "translation": [0, 5, 1], "scale": [.95] * 3}
    write(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"witchcraft:item/{name}"},
                                       "display": {"thirdperson_righthand": held, "thirdperson_lefthand": held}})

# ------------------------------------------------------------------ particles: greys that the effects tint

W, L, M, D = 255, 226, 190, 150


def blob(size, holes, seed):
    """A puff shaded from its top left, more eaten away the older it is."""
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    bumps = [(r.uniform(0, 6.28), size * .55, size * r.uniform(.45, .6)) for _ in range(5)] + [(0, 0, size * .75)]
    for y in range(16):
        for x in range(16):
            inside = any(math.hypot(x - 7.5 - math.cos(a) * d, y - 7.5 - math.sin(a) * d) < k for a, d, k in bumps)
            if not inside or r.random() < holes:
                continue
            s = (x - 7.5 + (y - 7.5) * 1.3) / size
            g = W if s < -.5 else L if s < .35 else M if s < 1.1 else D
            im.putpixel((x, y), (g, g, g, 255))
    return im


frames = [blob(4.4, 0, 1), blob(5.6, 0, 2), blob(6.2, .12, 3), blob(6, .5, 4)]
G = {"#": (W,) * 3, "+": (L,) * 3, "-": (M,) * 3, ".": (D,) * 3}
frames.append(sprite(["   ##   ", "   ##   ", "  #++#  ", "  #++-  ", " #+++-- ", " #++--. ", " +---.. ", "  -...  "], G))
frames += [
    sprite(["        ", "        ", "        ", "        ", "   ##   ", "  ####  ", " #++++# ", "  ----  "], G),
    sprite(["        ", "        ", "  #  #  ", "        ", "#  ##  #", " #    # ", "#+    +#", " --++-- "], G),
    sprite(["        ", " #    # ", "        ", "#      #", "        ", "        ", "+      +", " -    - "], G)]
frames += [
    sprite(["  ####  ", " ##+++- ", "##+++---", "#+++--- ", "+++---. ", " +---.. ", "  --..  ", "        "], G),
    sprite(["    #   ", "   ##   ", "  ##+-  ", " ##++-- ", " #++--. ", "  +--.  ", "  --.   ", "   .    "], G),
    sprite(["        ", "  ###   ", " ##++-  ", " #++--. ", "  +--.. ", "   ...  ", "        ", "        "], G)]


def crescent(r, start, sweep, thick):
    im = Image.new("RGBA", (16, 16))
    for i in range(240):
        t = i / 239
        a = math.radians(start + sweep * t)
        for k in range(max(1, round(thick * math.sin(t * math.pi)))):
            x, y = round(7.5 + math.cos(a) * (r - k)), round(7.5 + math.sin(a) * (r - k))
            if 0 <= x < 16 and 0 <= y < 16:
                im.putpixel((x, y), ((W, L, M)[min(k, 2)],) * 3 + (255,))
    return im


frames += [crescent(7, 200, 150, 3), crescent(6, 180, 210, 2), crescent(7, 220, 110, 2)]
frames.append(sprite([" ## ", "####", "####", " ## "], G))
frames += [
    sprite(["   #   ", "   #   ", "  ###  ", "#######", "  ###  ", "   #   ", "   #   "], G),
    sprite(["       ", "   #   ", "   #   ", " ##### ", "   #   ", "   #   ", "       "], G),
    sprite(["       ", "       ", "   #   ", "  ###  ", "   #   ", "       ", "       "], G)]
# The glow falls off in flat rings with a dithered edge between them.
glow = Image.new("RGBA", (32, 32))
for y in range(32):
    for x in range(32):
        v = max(0, 1 - math.hypot(x - 15.5, y - 15.5) / 15.5) ** 1.5 * 7
        step = int(v) + (1 if v % 1 > .5 and (x + y) % 2 else 0)
        glow.putpixel((x, y), (255, 255, 255, min(255, step * 36)))
frames.append(glow)


def flame(stage, seed):
    """A tongue of fire, tip up: white inside, orange at the edge, and torn from below as it goes out."""
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    lean, width = r.uniform(-1.5, 1.5), 4.8 - stage * .25
    for y in range(16):
        t = y / 15
        # Narrow tip, belly below the middle, round foot.
        half = width * math.sin(math.pi * min(1, t ** .8 * .93 + .04)) ** .9
        middle = 7.5 + lean * math.sin(t * 5 + seed) * (1 - t)
        for x in range(16):
            edge = abs(x - middle) / max(.1, half)
            if edge > 1 or r.random() < (stage - 2) * .16 * (t + .3):
                continue
            heat = (1 - edge) * (1.15 - .13 * stage) * (.45 + .75 * t)
            im.putpixel((x, y), ((255, 252, 224) if heat > .58 else (255, 230, 120) if heat > .32 else (255, 186, 62) if heat > .12 else (255, 138, 40)) + (255,))
    return im


def haze(size, seed):
    """A soft cloud in four flat steps of transparency."""
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    bumps = [(7.5 + r.uniform(-3, 3), 7.5 + r.uniform(-3, 3), size * r.uniform(.5, .8)) for _ in range(6)]
    for y in range(16):
        for x in range(16):
            v = min(1, sum(max(0, 1 - math.hypot(x - a, y - b) / k) for a, b, k in bumps) * .7)
            v *= min(1, max(0, (7.8 - math.hypot(x - 7.5, y - 7.5)) / 2.5))
            shade = L if (y + r.random() * 2) < 8 else M
            im.putpixel((x, y), (shade, shade, shade, int(math.ceil(v * 4 - .25) / 4 * 235) if v > .06 else 0))
    return im


frames += [flame(i, i + 3) for i in range(6)]
frames += [haze(5 + i * .8, i + 20) for i in range(4)]
for i, frame in enumerate(frames):
    save(frame, f"particle/spell_{i:02}")
write("particles/spell.json", {"textures": [f"witchcraft:spell_{i:02}" for i in range(len(frames))]})

# ------------------------------------------------------------------ icons of the drawing tools

P = {"o": OUTLINE, "w": (242, 231, 204), "b": (138, 90, 52), "l": (189, 134, 82), "s": (150, 156, 170), "S": (208, 214, 224),
     "r": (194, 66, 34), "p": (226, 138, 150), "y": (240, 190, 80), "k": (43, 34, 51), "B": (74, 116, 190), "g": (110, 170, 90)}


def nib(width, flat=False):
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    d.line((14, 1, 7, 8), P["o"] + (255,), 4)
    d.line((14, 1, 7, 8), P["l"] + (255,), 2)
    d.line((8, 7, 5, 10), P["S"] + (255,), 2)
    if flat:
        d.line((1, 14 - width // 2, 1 + width * 2, 14 - width // 2), P["k"] + (255,), width)
    else:
        d.line((1, 13, 5, 13), P["k"] + (255,), width)
        d.line((5, 13, 9, 12), P["k"] + (255,), width)
    return im


icons = [nib(1), nib(2), nib(4), nib(2, True), nib(4, True)]


def icon(draw):
    im = Image.new("RGBA", (16, 16))
    draw(ImageDraw.Draw(im))
    return im


def c(k):
    return P[k] + (255,)


icons += [
    icon(lambda d: (d.polygon([(2, 10), (9, 3), (13, 7), (6, 14)], c("p"), c("o")), d.line((6, 7, 9, 10), c("o")))),
    icon(lambda d: (d.arc((3, 4, 13, 14), 200, 90, c("w"), 2), d.polygon([(1, 6), (7, 4), (4, 10)], c("w")))),
    icon(lambda d: (d.polygon([(2, 5), (8, 2), (14, 6), (12, 13), (5, 14)], c("B"), c("o")), d.line((5, 6, 10, 11), c("S")), d.line((8, 4, 11, 7), c("S")))),
    icon(lambda d: (d.rectangle((7, 2, 8, 13), c("w")), d.polygon([(5, 4), (5, 10), (1, 7)], c("y")), d.polygon([(10, 4), (10, 10), (14, 7)], c("r")))),
    icon(lambda d: (d.ellipse((2, 2, 13, 13), None, c("y"), 1), d.polygon([(8, 3), (5, 8), (7, 8), (6, 12), (11, 6), (8, 6)], c("r")))),
    icon(lambda d: (d.rectangle((3, 2, 12, 13), c("r"), c("o")), d.line((5, 3, 5, 12), c("o")), d.ellipse((7, 5, 10, 8), None, c("y")), d.line((4, 12, 11, 12), c("w")))),
    icon(lambda d: (d.line((3, 8, 6, 11), c("g"), 3), d.line((6, 11, 13, 4), c("g"), 3)))]
tools = Image.new("RGBA", (256, 16))
for i, im in enumerate(icons):
    tools.paste(im, (i * 16, 0))
save(tools, "gui/tools")

# ------------------------------------------------------------------ the open grimoire

book = Image.new("RGBA", (512, 256))
d = ImageDraw.Draw(book)
d.rounded_rectangle((0, 0, 339, 209), 5, (74, 43, 34, 255), (42, 26, 30, 255))
d.rounded_rectangle((2, 2, 337, 207), 4, (110, 62, 44, 255))
for side in (0, 1):
    page = paper(161, 196, 1.2)
    for y in range(196):
        for x in range(161):
            gutter = 160 - x if side == 0 else x
            if gutter < 14:
                r, g, b, _ = page.getpixel((x, y))
                k = 1 - (14 - gutter) // 3 * .055
                page.putpixel((x, y), (int(r * k), int(g * k), int(b * k), 255))
    book.paste(page, (8 + side * 163, 7))
d.line((169, 5, 169, 204), (74, 43, 34, 255), 3)
for cx, cy, sx, sy in ((3, 3, 1, 1), (336, 3, -1, 1), (3, 206, 1, -1), (336, 206, -1, -1)):
    d.polygon([(cx, cy), (cx + 12 * sx, cy), (cx, cy + 12 * sy)], (217, 166, 74, 255), (138, 90, 40, 255))
save(book, "gui/grimoire")

# ------------------------------------------------------------------ Brushbuddy: white fur, ink on the tail

FUR = [(214, 208, 206), (232, 228, 224), (246, 243, 238), (255, 254, 250)]
skin = Image.new("RGBA", (48, 40))
for y in range(40):
    for x in range(48):
        skin.putpixel((x, y), FUR[1 + (rng.random() < .75) + (rng.random() < .3)] + (255,))


def shade(x, y, w, h, tone):
    for py in range(y, y + h):
        for px in range(x, x + w):
            if rng.random() < .8:
                skin.putpixel((px, py), tone + (255,))


# Undersides are a bit darker: each box keeps its bottom face to the right of the top one.
shade(13, 0, 7, 6, FUR[0])
shade(11, 13, 6, 5, FUR[0])
face = (6, 6)
for ex in (1, 5):
    skin.putpixel((face[0] + ex, face[1] + 3), (43, 34, 51, 255))
    skin.putpixel((face[0] + ex, face[1] + 2), (43, 34, 51, 255))
for bx in (0, 6):
    skin.putpixel((face[0] + bx, face[1] + 4), (244, 190, 186, 255))
skin.putpixel((face[0] + 3, face[1] + 4), (212, 138, 138, 255))
for y in range(13, 17):
    for x in range(22, 30):
        skin.putpixel((x, y), (222, 190, 178, 255))
for y in range(24, 33):
    for x in range(18, 32):
        skin.putpixel((x, y), rng.choice([(43, 34, 51), (43, 34, 51), (66, 52, 82)]) + (255,))
save(skin, "entity/brushbuddy")
egg = Image.new("RGBA", (16, 16))
d = ImageDraw.Draw(egg)
d.ellipse((2, 5, 6, 11), FUR[2] + (255,), OUTLINE + (255,))
d.rounded_rectangle((3, 5, 11, 11), 2, FUR[2] + (255,), OUTLINE + (255,))
d.rectangle((4, 6, 10, 9), FUR[2] + (255,))
d.polygon([(11, 6), (15, 3), (13, 9)], (66, 52, 82, 255), OUTLINE + (255,))
for q in ((4, 7), (6, 7)):
    egg.putpixel(q, OUTLINE + (255,))
for q in ((4, 12), (5, 12), (9, 12), (10, 12)):
    egg.putpixel(q, OUTLINE + (255,))
save(egg, "item/brushbuddy_spawn_egg")

# ------------------------------------------------------------------ the easel, two blocks tall

wood = Image.new("RGBA", (16, 16))
for y in range(16):
    for x in range(16):
        k = (x * 5 + (y // 5)) % 4 + (rng.random() < .15)
        wood.putpixel((x, y), [(107, 70, 44), (122, 82, 52), (134, 91, 58), (117, 77, 48), (92, 58, 38)][k] + (255,))
save(wood, "block/easel")


def beam(a, b, angle=None):
    faces = {f: {"uv": [0, 0, 4, 16] if f not in ("up", "down") else [0, 0, 2, 2], "texture": "#wood"} for f in ("north", "south", "east", "west", "up", "down")}
    out = {"from": a, "to": b, "faces": faces}
    if angle:
        out["rotation"] = {"origin": [8, 14, 9], "axis": "x", "angle": angle}
    return out


# Faces north: the drawer stands there.
write("models/block/easel.json", {"parent": "minecraft:block/block", "textures": {"wood": "witchcraft:block/easel", "particle": "witchcraft:block/easel"}, "elements": [
    beam([1, 0, 8], [3, 32, 10], 7.5), beam([13, 0, 8], [15, 32, 10], 7.5), beam([1, 11, 6], [15, 13, 10], 7.5), beam([3, 28, 8.2], [13, 30, 9.8], 7.5), beam([7, 0, 12], [9, 29, 14], -15)],
    "display": {"gui": {"rotation": [20, 215, 0], "translation": [0, -3, 0], "scale": [0.45] * 3}, "thirdperson_righthand": {"scale": [0.35] * 3}, "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.35] * 3}, "ground": {"scale": [0.3] * 3}}})
write("blockstates/easel.json", {"variants": {f"facing={f}": {"model": "witchcraft:block/easel", **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
write("items/easel.json", {"model": {"type": "minecraft:model", "model": "witchcraft:block/easel"}})
write("items/brushbuddy_spawn_egg.json", {"model": {"type": "minecraft:model", "model": "witchcraft:item/brushbuddy_spawn_egg"}})
write("models/item/brushbuddy_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "witchcraft:item/brushbuddy_spawn_egg"}})

# ------------------------------------------------------------------ icon of the mod: a closed seal on paper

im = paper(64, 64, 1.5)
d = ImageDraw.Draw(im)
d.ellipse((8, 8, 55, 55), None, (255, 122, 26, 255), 4)
d.ellipse((10, 10, 53, 53), None, (255, 201, 60, 255), 1)
d.polygon([(32, 17), (42, 34), (38, 43), (26, 43), (22, 34)], None, OUTLINE + (255,))
d.line((32, 24, 32, 43), OUTLINE + (255,), 2)
target = ASSETS / "icon.png"
im.resize((256, 256), Image.NEAREST).save(target)
