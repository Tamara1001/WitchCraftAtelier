"""Draws Brushbuddy, his egg and the clothes of the apprentice. Run it from the project root.

The boxes are the ones of BrushbuddyModel and OutfitModel: each one unfolds from its corner (u, v) as the game expects,
so moving a box there means moving it here.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path("src/main/resources/assets/witchcraft")
OUTLINE = (58, 42, 51)
GOLD = [(138, 90, 40), (196, 140, 52), (226, 178, 78), (250, 220, 132)]
rng = random.Random(11)


def save(image, path):
    target = ASSETS / "textures" / f"{path}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


def write(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2) + "\n", encoding="utf8", newline="\n")


def faces(u, v, w, h, d):
    """Rectangles of a box. 'right' and 'left' are the sides of the creature."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}


def fill(im, rect, paint):
    x0, y0, w, h = rect
    for y in range(h):
        for x in range(w):
            c = paint(x, y, w, h)
            if c is not None:
                im.putpixel((x0 + x, y0 + y), tuple(max(0, min(255, round(k))) for k in c[:3]) + (255,))


def tone(c, k):
    return tuple(i * k for i in c[:3])


def noise(amount):
    return 1 + rng.uniform(-amount, amount)


# ------------------------------------------------------------------ Brushbuddy: cream and lumpy like modelling clay

CREAM = (246, 240, 226)
skin = Image.new("RGBA", (128, 64))


def clay(x, y, w, h):
    k = rng.random()
    return tone(CREAM, .93 if k < .14 else 1.035 if k > .84 else noise(.012))


def belly(x, y, w, h):
    return tone(CREAM, .92 * noise(.02))


for box in ((0, 0, 8, 5, 4), (24, 0, 5, 8, 4), (42, 0, 7, 7, 4), (64, 0, 8, 5, 4), (88, 0, 5, 8, 4), (106, 0, 7, 7, 4),
            (0, 12, 8, 8, 5), (26, 12, 5, 8, 8), (52, 12, 7, 8, 7), (80, 12, 6, 1, 4), (100, 12, 4, 1, 6), (120, 12, 2, 5, 2)):
    for name, rect in faces(*box).items():
        # The game lights the upper faces more: a darker top hides the steps between the boxes.
        fill(skin, rect, belly if name in ("bottom", "top") and box[1] == 0 else clay)
for rect in ((80, 20, 6, 4),):
    fill(skin, rect, lambda x, y, w, h: tone((62, 48, 46), noise(.12)))
fill(skin, (88, 20, 8, 4), lambda x, y, w, h: GOLD[3] if (x + y) % 3 == 0 else GOLD[2])

# Eyes: a big black pupil with a shine, and a white ring around it.
# Two crossed boxes cut its corners.
rows = [".wwww.", "wkkkkw", "wkskkw", "wkkkkw", "wkkkkw", ".wwww."]
for (u, v, w, h), (dx, dy) in (((100, 20, 6, 4), (0, 1)), ((32, 38, 4, 6), (1, 0))):
    for name, rect in faces(u, v, w, h, 2).items():
        fill(skin, rect, lambda x, y, a, b: (232, 230, 228))
    fill(skin, faces(u, v, w, h, 2)["front"], lambda x, y, a, b: {"w": (255, 255, 255), "k": (24, 20, 26), "s": (236, 240, 255)}[rows[y + dy][x + dx]])

BLUE = [(52, 82, 138), (64, 98, 158), (78, 114, 176), (92, 130, 192)]
PATCH = (226, 220, 206)
corner = {8: (0, 28), 7: (32, 28), 6: (60, 28), 5: (84, 28), 4: (104, 28), 3: (0, 38), 2: (12, 38), 1: (20, 38)}
for w, (u, v) in corner.items():
    level = 8 - w
    for name, rect in faces(u, v, w, 2, w).items():
        base = BLUE[min(3, level // 2)]
        fill(skin, rect, lambda x, y, fw, fh: tone(base, (.8 if level == 0 and y == 1 and name not in ("top", "bottom") else 1) * noise(.05)))
    patch = {8: 6, 7: 5, 6: 4, 5: 1}.get(w, 0)
    if patch:
        x0, y0, fw, fh = faces(u, v, w, 2, w)["front"]
        fill(skin, (x0 + (fw - patch) // 2, y0, patch, fh), lambda x, y, a, b: tone(PATCH, noise(.03)))
save(skin, "entity/brushbuddy")

egg = Image.new("RGBA", (16, 16))
d = ImageDraw.Draw(egg)
cream, dark, blue = (246, 240, 226, 255), (216, 205, 188, 255), (64, 98, 158, 255)
line = OUTLINE + (255,)
d.rounded_rectangle((0, 9, 9, 14), 2, cream, line)
d.rounded_rectangle((6, 5, 13, 14), 2, cream, line)
d.rectangle((3, 10, 9, 13), cream)
d.line((3, 13, 11, 13), dark)
d.polygon([(6, 5), (13, 5), (10, 0), (9, 0)], blue, line)
for q, c in (((9, 4), (226, 220, 206)), ((10, 4), GOLD[2]), ((11, 4), (226, 220, 206)), ((8, 7), (24, 20, 26)), ((8, 8), (24, 20, 26)), ((11, 7), (24, 20, 26)), ((11, 8), (24, 20, 26)),
             ((8, 11), OUTLINE), ((11, 11), OUTLINE), ((7, 15), OUTLINE), ((11, 15), OUTLINE)):
    egg.putpixel(q, c + (255,))
save(egg, "item/brushbuddy_spawn_egg")

# ------------------------------------------------------------------ the apprentice: night cloth, ochre lining, golden ink

NIGHT = [(42, 38, 76), (54, 49, 94), (66, 60, 112), (82, 75, 132)]
OCHRE = [(150, 88, 52), (172, 106, 62), (190, 124, 74)]
LINEN = [(204, 192, 166), (226, 216, 192), (240, 232, 212)]


def cloth(shades, stripe=.5):
    """Folds that fall straight down, with a bit of weave."""
    phase = rng.uniform(0, 6)

    def paint(x, y, w, h):
        k = math.sin(x * 1.7 + phase) + rng.uniform(-stripe, stripe)
        return shades[-1 if k > .95 and len(shades) > 3 else 2 if k > .1 else 1 if k > -.8 else 0]
    return paint


def box(im, b, shades, inside=None):
    for name, rect in faces(*b).items():
        fill(im, rect, cloth(inside if inside and name == "bottom" else shades))


def hem(im, b, row=1, names=("right", "front", "left", "back")):
    """A golden thread above the edge and a darker edge."""
    for name in names:
        x0, y0, w, h = faces(*b)[name]
        fill(im, (x0, y0 + h - 1 - row, w, 1), lambda x, y, a, c: GOLD[2] if (x + x0) % 4 else GOLD[3])
        if row:
            fill(im, (x0, y0 + h - row, w, row), lambda x, y, a, c: NIGHT[0])


hat = Image.new("RGBA", (128, 64))
box(hat, (0, 0, 12, 1, 12), NIGHT, OCHRE)
box(hat, (0, 13, 10, 4, 10), NIGHT)
for name, rect in faces(48, 0, 10, 2, 10).items():
    fill(hat, rect, lambda x, y, w, h: LINEN[1 + (y == 0)] if name not in ("top", "bottom") else LINEN[0])
for b, outer in (((0, 27, 10, 1, 4), "front"), ((0, 32, 10, 1, 4), "back"), ((28, 27, 4, 1, 10), "right"), ((56, 27, 4, 1, 10), "left")):
    box(hat, b, NIGHT, OCHRE)
    for name in ("front", "right", "left", "back"):
        fill(hat, faces(*b)[name], lambda x, y, w, h: GOLD[1] if (x % 3) else GOLD[2])
    # The thread runs near the edge on the upper face.
    x0, y0, w, h = faces(*b)["top"]
    if w > h:
        fill(hat, (x0, y0 + (0 if outer == "front" else h - 1), w, 1), lambda x, y, a, c: GOLD[2] if x % 4 else GOLD[3])
    else:
        fill(hat, (x0 + (0 if outer == "right" else w - 1), y0, 1, h), lambda x, y, a, c: GOLD[2] if y % 4 else GOLD[3])
for b in ((40, 13, 8, 4, 8), (72, 13, 6, 4, 6), (96, 13, 4, 4, 4), (112, 13, 2, 4, 2)):
    box(hat, b, NIGHT)
# A patch sewn on one side, because it has been worn by somebody before.
x0, y0, w, h = faces(40, 13, 8, 4, 8)["left"]
fill(hat, (x0 + 2, y0 + 1, 3, 3), lambda x, y, a, c: OCHRE[2] if (x + y) % 2 else OCHRE[1])
for b in ((88, 0, 2, 3, 1), (88, 4, 1, 1, 1), (96, 0, 1, 2, 1), (100, 0, 2, 2, 1)):
    for name, rect in faces(*b).items():
        fill(hat, rect, lambda x, y, w, h: GOLD[3 if y == 0 and x == 0 else 2 if x == 0 else 1])
nib = faces(88, 0, 2, 3, 1)["front"]
hat.putpixel((nib[0] + 1, nib[1] + 1), GOLD[0] + (255,))
save(hat, "entity/apprentice_hat")

robe = Image.new("RGBA", (128, 64))
box(robe, (0, 0, 8, 12, 4), NIGHT)
x0, y0, w, h = faces(0, 0, 8, 12, 4)["front"]
fill(robe, (x0 + 2, y0, 4, h), lambda x, y, a, c: LINEN[2 if x in (1, 2) else 1] if rng.random() > .1 else LINEN[0])
for y in (5, 7):
    robe.putpixel((x0 + 4, y0 + y), GOLD[1] + (255,))
box(robe, (0, 16, 8, 2, 4), OCHRE)
x0, y0, w, h = faces(0, 16, 8, 2, 4)["front"]
fill(robe, (x0 + 3, y0, 2, 2), lambda x, y, a, c: GOLD[2 + (x == y)])
box(robe, (24, 0, 9, 5, 6), NIGHT[1:] + [(94, 86, 146)])
hem(robe, (24, 0, 9, 5, 6))
x0, y0, w, h = faces(24, 0, 9, 5, 6)["front"]
fill(robe, (x0 + 4, y0, 1, h), lambda x, y, a, c: NIGHT[0])
for b in ((54, 0, 9, 3, 1), (74, 0, 1, 3, 4), (84, 0, 1, 3, 4)):
    box(robe, b, NIGHT[1:] + [(94, 86, 146)])
for b, name in (((54, 0, 9, 3, 1), "front"), ((74, 0, 1, 3, 4), "left"), ((84, 0, 1, 3, 4), "right")):
    fill(robe, faces(*b)[name], cloth(OCHRE))
for b in ((54, 0, 9, 3, 1), (74, 0, 1, 3, 4), (84, 0, 1, 3, 4)):
    fill(robe, faces(*b)["top"], lambda x, y, w, h: GOLD[2])
for b in ((94, 0, 2, 2, 1), (100, 0, 1, 2, 1)):
    for name, rect in faces(*b).items():
        fill(robe, rect, lambda x, y, w, h: GOLD[3 if x + y == 0 else 2 if x + y == 1 else 1])
box(robe, (0, 24, 4, 8, 4), NIGHT)
box(robe, (16, 24, 4, 4, 4), NIGHT, OCHRE)
box(robe, (32, 24, 4, 1, 4), LINEN)
for name in ("front", "right", "left", "back"):
    fill(robe, faces(32, 24, 4, 1, 4)[name], lambda x, y, w, h: GOLD[2] if x % 4 else GOLD[3])
box(robe, (48, 24, 4, 5, 4), NIGHT[1:] + [(94, 86, 146)])
hem(robe, (48, 24, 4, 5, 4))
for b in ((64, 24, 4, 9, 1), (74, 24, 1, 9, 5)):
    box(robe, b, NIGHT)
    hem(robe, b)
fill(robe, faces(64, 24, 4, 9, 1)["back"], cloth(OCHRE))
strips = ((0, 40, 10, 5, 1), (22, 40, 11, 5, 1), (46, 40, 12, 5, 1), (72, 40, 13, 6, 1))
for b in strips:
    box(robe, b, NIGHT)
    fill(robe, faces(*b)["front"], cloth(OCHRE))
hem(robe, strips[3], names=("back",))
# Embroidered on the back: a drop of ink that falls into a ring of dots, drawn over the two strips in the middle.
drop = ["....X....", "....X....", "...XxX...", "..Xx.xX..", "..X...X..", "..Xx.xX..", "...XXX...", ".........", "X..X.X..X", ".x.....x."]
for y, row in enumerate(drop):
    x0, y0, w, h = faces(*strips[1 + y // 5])["back"]
    for x, c in enumerate(row):
        if c != ".":
            robe.putpixel((x0 + (w - 9) // 2 + x, y0 + y % 5), GOLD[2 if c == "X" else 1] + (255,))
save(robe, "entity/apprentice_robe")

# ------------------------------------------------------------------ icons


def icon(rows, colors, name):
    im = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), colors[c] + (255,))
    save(im, f"item/{name}")
    write(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"witchcraft:item/{name}"}})
    write(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"witchcraft:item/{name}"}})


colors = {"o": (24, 20, 42), "0": NIGHT[0], "1": NIGHT[1], "2": NIGHT[2], "3": NIGHT[3], "g": GOLD[2], "G": GOLD[3], "b": GOLD[0], "l": LINEN[1], "L": LINEN[2], "k": OCHRE[1], "K": OCHRE[2]}
icon(["................",
      ".........ooo....",
      ".......oo321oo..",
      "......o32211o1o.",
      ".....o32211o.oG.",
      ".....o3221o..gG.",
      "....o32211o..bg.",
      "....o32211o.....",
      "...o3322111o....",
      "...oLLLLGlllo...",
      "...olLLlGblbo...",
      ".ooo322gG111ooo.",
      "o33322221111110o",
      "ogG22222211111go",
      ".oogggGgggGggoo.",
      "...ooooooooooo.."], colors, "apprentice_hat")
icon(["................",
      ".....oo..oo.....",
      "....ogKooKgo....",
      "...o33kggk22o...",
      "..o332oGgo221o..",
      ".o3322obgo2211o.",
      ".oggGgo0oggGgo..",
      "o332ooLLlo2o221o",
      "o32o2oLglo1o211o",
      "oggo2oLLlo1oggo.",
      ".oo32oLglo11oo..",
      "..o32kkGkk11o...",
      "..o32ok.ok11o...",
      ".o322ok.ok111o..",
      ".oggGok.okgGgo..",
      ".oooooo.oooooo.."], colors, "apprentice_robe")
