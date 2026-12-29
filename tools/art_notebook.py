"""The notebook: its dotted page, the parts of its cover and its icon. Run from the project folder."""
import random
from pathlib import Path

from PIL import Image, ImageDraw

TEXTURES = Path("src/main/resources/assets/witchcraft/textures")
PAGE = [(228, 211, 174), (235, 221, 189), (242, 231, 204)]
DOT, MARGIN = (205, 184, 146), (206, 138, 118)
LEATHER, DARK, LIGHT = (88, 44, 84), (58, 28, 60), (116, 64, 108)
GOLD, GOLD_DARK, GOLD_LIGHT = (222, 168, 70), (150, 100, 40), (250, 214, 126)
TABS = [(196, 66, 58), (226, 124, 48), (232, 184, 66), (112, 166, 84), (62, 152, 150), (74, 112, 190), (132, 88, 176), (196, 92, 142)]
DIGITS = ["010110010010111", "111001111100111", "111001011001111", "101101111001001", "111100111001111", "111100111101111", "111001010010010", "111101111101111"]
rng = random.Random(11)


def save(image, path):
    image.save(TEXTURES / f"{path}.png")


# One texel of the canvas each: 0.6 x 0.8 blocks at 160 texels per block.
W, H = 96, 128
page = Image.new("RGBA", (W, H))
for y in range(H):
    for x in range(W):
        tone = PAGE[2] if rng.random() < .93 else PAGE[1]
        if min(W - 1 - x, y, H - 1 - y) < 1:
            tone = PAGE[0]
        # The paper sinks a little towards the rings.
        if x < 3:
            tone = PAGE[0]
        elif x < 6:
            tone = PAGE[1]
        page.putpixel((x, y), tone + (255,))
for y in range(8, H - 4, 8):
    for x in range(16, W - 4, 8):
        page.putpixel((x, y), DOT + (255,))
for y in range(1, H - 1):
    if y % 4:
        page.putpixel((9, y), MARGIN + (255,))
d = ImageDraw.Draw(page)
for i in range(6):
    y = round(H * (i + .5) / 6)
    d.rectangle((2, y - 1, 4, y + 1), (96, 70, 62, 255))
save(page, "canvas/notebook")

# Parts: the cover (0, 0, 72, 92), the edge of the pages (72, 0, 16, 64), gold (88, 0, 8, 8), leather (96, 0, 16, 16),
# ribbon (112, 0, 6, 24) and the tabs, eight of 12 x 14, at (0, 96).
parts = Image.new("RGBA", (128, 128))
d = ImageDraw.Draw(parts)


def leather(x0, y0, w, h):
    for y in range(h):
        for x in range(w):
            n = rng.random()
            parts.putpixel((x0 + x, y0 + y), (DARK if n < .06 else LIGHT if n > .95 else LEATHER) + (255,))


leather(0, 0, 72, 92)
d.rectangle((0, 0, 71, 91), None, DARK + (255,))
d.rectangle((4, 4, 67, 87), None, GOLD_DARK + (255,))
for cx, sx in ((0, 1), (71, -1)):
    for cy, sy in ((0, 1), (91, -1)):
        d.polygon([(cx, cy), (cx + 11 * sx, cy), (cx, cy + 11 * sy)], GOLD + (255,), GOLD_DARK + (255,))
d.ellipse((16, 26, 55, 65), None, GOLD + (255,), 2)
d.ellipse((20, 30, 51, 61), None, GOLD_DARK + (255,))
d.polygon([(36, 34), (46, 52), (26, 52)], None, GOLD_LIGHT + (255,))
d.ellipse((33, 43, 38, 48), GOLD + (255,))
for y in range(64):
    d.line((72, y, 87, y), (PAGE[y % 3] if y % 3 else (190, 166, 124)) + (255,))
for y in range(8):
    d.line((88, y, 95, y), (GOLD_LIGHT if y < 2 else GOLD if y < 5 else GOLD_DARK) + (255,))
leather(96, 0, 16, 16)
d.rectangle((112, 0, 117, 23), (176, 40, 62, 255))
d.line((112, 0, 112, 23), (206, 72, 86, 255))
d.polygon([(114, 23), (115, 20), (116, 23)], (0, 0, 0, 0))
for i, colour in enumerate(TABS):
    x0 = i * 12
    d.rectangle((x0, 96, x0 + 11, 109), colour + (255,))
    d.line((x0, 96, x0 + 11, 96), tuple(min(255, c + 34) for c in colour) + (255,))
    d.line((x0, 109, x0 + 11, 109), tuple(int(c * .68) for c in colour) + (255,))
    for k, bit in enumerate(DIGITS[i]):
        if bit == "1":
            parts.putpixel((x0 + 5 + k % 3, 100 + k // 3), (255, 248, 226, 255))
save(parts, "canvas/notebook_parts")

# The icon: closed, with its tabs showing.
icon = Image.new("RGBA", (16, 16))
d = ImageDraw.Draw(icon)
d.rectangle((12, 2, 13, 13), PAGE[2] + (255,))
for i, c in enumerate((0, 2, 4, 6)):
    d.rectangle((13, 2 + i * 3, 14, 3 + i * 3), TABS[c] + (255,))
d.rectangle((2, 1, 12, 14), LEATHER + (255,), DARK + (255,))
d.line((3, 2, 11, 2), LIGHT + (255,))
for y in (3, 6, 9, 12):
    d.line((1, y, 3, y), GOLD + (255,))
d.ellipse((5, 5, 10, 10), None, GOLD + (255,))
d.point((7, 7), GOLD_LIGHT + (255,)), d.point((8, 8), GOLD_LIGHT + (255,))
d.point((11, 2), GOLD + (255,)), d.point((11, 13), GOLD + (255,))
d.line((6, 15, 7, 15), (176, 40, 62, 255))
save(icon, "item/notebook")
