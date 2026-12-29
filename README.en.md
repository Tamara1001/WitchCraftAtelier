# WitchCraft Atelier

**Draw a seal by hand and it becomes a spell.** A Fabric mod for Minecraft 26.2.

[Español](README.md) · [Credits](NOTICE.md)

![Drawing a fire seal with the pen and casting it](docs/img/draw.gif)

A port of [Glyph Atelier](https://github.com/Tamara1001/GlyphAtelier), a game we made in Unity. A neural network recognises the strokes, a compiler builds the spell from which signs are there and where, and the result acts on the blocks and creatures of the world.

| | |
|---|---|
| ![Fire twister ripping blocks out of the castle](docs/img/twister.gif) | ![Water jet filling the cistern](docs/img/water.gif) |
| ![A castle house breaking apart](docs/img/earth.jpg) | ![The valley](docs/img/valley.jpg) |
| ![A fire seal glowing on a page of the notebook](docs/img/notebook.jpg) | ![Fire twister with shaders](docs/img/shaders.jpg) |
| ![The crystal cave](docs/img/cave.jpg) | ![The tower](docs/img/tower.jpg) |
| ![An apprentice in hat and robe with several Brushbuddies](docs/img/outfit.jpg) | ![Grimoire](docs/img/grimoire.jpg) |

## Features

- **Drawing recognition.** 26 glyphs (8 sigils and 18 signs) with an ONNX model running in plain Java, no native libraries.
- **Spells you compose.** The sigil picks the element; the signs pick the shape and direction.
- **Finite volume water.** Jets fall in an arc and leave real water: it runs, levels out, fills holes, overflows, drags things and puts out fire. Then it dries.
- **Fire with its own rules.** It spreads a couple of times and burns out before it takes the valley.
- **Physics and destruction.** Wind pushes, earth raises walls. Torn blocks fly, collide and settle.
- **Pixel art particles** following the same path as the server physics.
- **Pens and canvases.** Five 3D pens and four canvases: sheet, large sheet, poster and an eight page notebook with tabs. A canvas stays in your hand, or you can leave it floating, lay it on a block or put it on an easel.
- **A grimoire** with 30 recipes. Any of them can be traced on the paper.
- **Brushbuddy**, a companion that reacts to drawing, spells, blasts, wind and water.
- **An apprentice outfit**: a hat and a robe over any skin.
- **A valley built from code**, with a tutorial tower, five challenges and a castle to break. One command repairs everything.

## Try it

1. Install [Fabric](https://fabricmc.net/use/installer/) for Minecraft 26.2 and [Fabric API](https://modrinth.com/mod/fabric-api), then put the mod's `.jar` in `mods`.
2. Create a **new** superflat creative world with commands on.
3. Run `/atelier build`. In a few seconds the valley appears and you are inside the tower.
4. Take the pen and the canvas from the pedestals, one in each hand. Right-click, trace the seal and close the ring to open the door.
5. Outside there is one challenge per element: light the beacon, fill the cistern, turn the windmill, break open the giant's mouth and wake the crystals of the cave. There are blank canvases too, for your own spells.
6. `/atelier kit` gives you two pens and three canvases. The rest is in the chests and barrels of the valley.

> `/atelier build` replaces the terrain within 92 blocks of 0, 0, sets the world to peaceful and turns mob spawning off. Don't use it in a world you want to keep.

| Control | Action |
|---|---|
| Right-click or `TAB` | Draw on the canvas in hand, or the one you look at (you need a pen in one hand) |
| Hold `E` for a second | Leave the canvas in hand floating |
| Sneak and right-click | Cast what is already drawn, or lay the canvas on a block |
| `B` | Grimoire |
| `1` to `5`, `E`, `Z`, `Del` | While drawing: pens, eraser, undo, clear |
| `1` to `8` | In a notebook: open that page (or click its tab). Pens need `Shift` there |
| `F`, `R` | While drawing: flip the canvas, cast again |
| `/atelier kit` | Get two pens, three canvases and the outfit |
| `/atelier cast <spell>` | Cast a recipe without drawing it |
| `/atelier reset` | Repair the map |

Works with Sodium and Iris. Tested with the Complementary Reimagined shader pack.

## Build

Java 25, then `./gradlew build`. The tests draw all 30 recipes and check that each one is read back correctly, and that water is never created or lost.

Unofficial fan project inspired by *Witch Hat Atelier* by Kamome Shirahama. See [NOTICE.md](NOTICE.md). [GPL v3](LICENSE).
