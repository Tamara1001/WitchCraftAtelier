package dev.tamara1001.witchcraft.client.grimoire;

import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.seal.SpellBook;

import java.util.HashMap;
import java.util.Map;

/** Drawings of the recipes, kept so they are only built once. */
public final class SpellGuides {
	private static final Map<String, Ink> CACHE = new HashMap<>();

	private SpellGuides() {}

	/** The drawing to trace on a canvas, or null if there is no such spell. */
	public static Ink guide(String spell, CanvasStyle style) {
		var recipe = SpellBook.get(spell);
		return recipe == null ? null : CACHE.computeIfAbsent(spell + "/" + style.id, k -> SpellBook.draw(recipe, style, Pen.MEDIUM, 0));
	}
}
