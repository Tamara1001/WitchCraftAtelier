package dev.tamara1001.witchcraft.client.grimoire;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.client.draw.InkPainter;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.seal.SpellBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Seals and glyphs painted as small textures, with the same ink as the canvases, for the pages of the grimoire. */
final class SealPictures {
	private static final CanvasStyle STYLE = CanvasStyle.SHEET;
	static final int SIZE = STYLE.pixelWidth();
	private static final Map<String, Identifier> PICTURES = new HashMap<>();

	private SealPictures() {}

	static void spell(GuiGraphicsExtractor g, SpellBook.Recipe recipe, int x, int y, int size, int color) {
		draw(g, "spell/" + recipe.id() + "/" + Integer.toHexString(color), x, y, size, () -> SpellBook.draw(recipe, STYLE, Pen.FINE, color));
	}

	static void glyph(GuiGraphicsExtractor g, String id, int x, int y, int size, int color) {
		draw(g, "glyph/" + id + "/" + Integer.toHexString(color), x, y, size, () -> {
			var session = new DrawingSession();
			SpellBook.glyph(session, id, new Vec2(0.5f, 0.5f), 0.9f, 0);
			return Ink.of(session, Pen.BROAD, color);
		});
	}

	private static void draw(GuiGraphicsExtractor g, String key, int x, int y, int size, java.util.function.Supplier<Ink> ink) {
		Identifier id = PICTURES.computeIfAbsent(key, k -> {
			var texture = new DynamicTexture(k, SIZE, SIZE, true);
			NativeImage image = texture.getPixels();
			InkPainter.paint(image, STYLE, ink.get());
			texture.upload();
			Identifier location = WitchCraft.id("picture/" + k);
			Minecraft.getInstance().getTextureManager().register(location, texture);
			return location;
		});
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, size, size, SIZE, SIZE, SIZE, SIZE);
	}
}
