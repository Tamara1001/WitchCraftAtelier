"""Tiling textures of the spell water: the animated surface and the streaks of a jet. Run from the project folder."""
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path("src/main/resources/assets/witchcraft/textures/effect")
OUT.mkdir(parents=True, exist_ok=True)
SIZE, FRAMES = 32, 8
RAMP = [(64, 150, 226, 165), (88, 178, 240, 170), (128, 210, 250, 182), (188, 238, 255, 210), (246, 254, 255, 240)]
# The surface is calmer than the jet: the light nets only show a little.
STILL = [(42, 132, 228, 205), (50, 142, 232, 205), (62, 155, 237, 205), (100, 184, 246, 210)]


def wrapped(a, b):
    d = abs(a - b) % SIZE
    return min(d, SIZE - d)


# Light nets on the water: the borders between moving cells. Everything repeats in space and in time.
r = random.Random(5)
cells = [(r.uniform(0, SIZE), r.uniform(0, SIZE), r.uniform(0, 6.28), r.uniform(1.5, 3)) for _ in range(9)]
surface = Image.new("RGBA", (SIZE, SIZE * FRAMES))
for f in range(FRAMES):
    turn = f / FRAMES * math.tau
    now = [(x + math.cos(turn + p) * k, y + math.sin(turn + p) * k) for x, y, p, k in cells]
    for y in range(SIZE):
        for x in range(SIZE):
            near = sorted(math.hypot(wrapped(x, a), wrapped(y, b)) for a, b in now)
            gap = near[1] - near[0]
            step = 3 if gap < .3 else 2 if gap < 1.6 else 1 if near[0] > 3 else 0
            surface.putpixel((x, y + f * SIZE), STILL[step])
surface.save(OUT / "water.png")

# Streaks that run along the jet, as a sum of waves that close on themselves.
waves = [(r.randint(1, 5), r.randint(1, 3), r.uniform(0, 6.28), r.uniform(.4, 1)) for _ in range(9)]
total = sum(w[3] for w in waves)
jet = Image.new("RGBA", (SIZE, SIZE))
for y in range(SIZE):
    for x in range(SIZE):
        v = sum(k * math.sin(math.tau * (x * a / SIZE + math.sin(math.tau * y * b / SIZE + p) * .12) + p) for a, b, p, k in waves) / total
        jet.putpixel((x, y), RAMP[4 if v > .42 else 3 if v > .22 else 2 if v > -.02 else 1 if v > -.25 else 0])
jet.save(OUT / "water_jet.png")
