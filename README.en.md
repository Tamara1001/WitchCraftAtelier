# WitchCraft Atelier

**Draw a seal by hand and it becomes a spell.** A Fabric mod for Minecraft 26.2.

[Español](README.md) · [Credits](NOTICE.md)

![Drawing a fire seal on an easel and casting it](docs/img/draw.gif)

A port of [Glyph Atelier](https://github.com/Tamara1001/GlyphAtelier), a game we made in Unity. A neural network recognises the strokes, a compiler builds the spell from which signs are there and where, and the result acts on the blocks and creatures of the world.

![Fire twister ripping blocks out](docs/img/twister.gif)

## Features

- **Drawing recognition.** 26 glyphs (8 sigils and 18 signs) with an ONNX model running in plain Java, no native libraries.
- **Spells you compose.** The sigil picks the element; the signs pick the shape and direction.
- **Physics and destruction.** Fire spreads, wind pushes, earth raises walls. Torn blocks fly, collide and settle.
- **Pixel art particles** following the same path as the server physics.
- **Canvases** that float, rest on surfaces or hang on an easel, with several pens, eraser, undo and colours.
- **A grimoire** with 30 recipes. Any of them can be traced on the paper.
- **Brushbuddy**, a companion that reacts to drawing, spells, blasts, wind and water.
- **The valley of the original game**, built from code, with a command that repairs everything.

## Try it

1. Install [Fabric](https://fabricmc.net/use/installer/) for Minecraft 26.2 and [Fabric API](https://modrinth.com/mod/fabric-api), then put the mod's `.jar` in `mods`.
2. Create a **new** superflat creative world with commands on.
3. Run `/atelier build`. It replaces the terrain within 92 blocks of 0, 0 and sets the world to peaceful.
4. Look at an easel, press `TAB`, trace the guide and close the ring. `B` opens the grimoire.

`/atelier reset` repairs the map and `/atelier cast <spell>` casts a recipe without drawing it.

## Build

Java 25, then `./gradlew build`. The tests draw all 30 recipes and check that each one is read back correctly.

Unofficial fan project inspired by *Witch Hat Atelier* by Kamome Shirahama. See [NOTICE.md](NOTICE.md). [GPL v3](LICENSE).
