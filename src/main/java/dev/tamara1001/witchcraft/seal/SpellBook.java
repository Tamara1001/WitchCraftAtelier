package dev.tamara1001.witchcraft.seal;

import com.google.gson.JsonParser;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.math.Vec2;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The recipes of the grimoire, read from {@code witchcraft/spells.json}, and how to draw them. */
public final class SpellBook {
	/** A sign on the ring. {@code angle} is counterclockwise from the right; {@code turn} twists the glyph in place. */
	public record Sign(String id, float angle, float turn) {}

	public record Recipe(String id, int difficulty, String sigil, List<Sign> signs) {}

	/** Sizes in ring radii: where signs go, and how big a sigil and a sign are. */
	private static final float SIGN_DISTANCE = 0.714f, SIGIL_SIZE = 0.57f, SIGN_SIZE = 0.29f;
	private static final Vec2 MIDDLE = new Vec2(0.5f, 0.5f);
	private static final Map<String, Recipe> RECIPES = load();

	private SpellBook() {}

	public static Collection<Recipe> all() { return RECIPES.values(); }

	public static Recipe get(String id) { return RECIPES.get(id); }

	/** The recipe drawn as large as the canvas allows. */
	public static Ink draw(Recipe recipe, CanvasStyle style, Pen pen, int color) {
		Vec2 center = new Vec2(style.unitWidth() / 2, style.unitHeight() / 2);
		return Ink.of(strokes(recipe, center, Math.min(style.unitWidth(), style.unitHeight()) * 0.44f), pen, color);
	}

	public static DrawingSession strokes(Recipe recipe, Vec2 center, float radius) {
		var session = new DrawingSession();
		glyph(session, recipe.sigil, center, radius * SIGIL_SIZE, 0);
		for (Sign sign : recipe.signs) {
			double a = Math.toRadians(sign.angle);
			Vec2 at = center.plus(new Vec2((float) Math.cos(a), (float) Math.sin(a)).times(radius * SIGN_DISTANCE));
			// Templates are drawn as if they were at the bottom of the ring, pointing up at the sigil.
			glyph(session, sign.id, at, radius * SIGN_SIZE, sign.angle - 270 + sign.turn);
		}
		var ring = new ArrayList<Vec2>();
		for (int i = 0; i <= 96; i++) {
			double a = Math.PI / 2 + Math.PI * 2 * i / 96;
			ring.add(center.plus(new Vec2((float) Math.cos(a), (float) Math.sin(a)).times(radius)));
		}
		session.addStroke(new Stroke(ring));
		return session;
	}

	/** Adds the example strokes of a glyph with its centre at {@code at}, turned counterclockwise. */
	public static void glyph(DrawingSession into, String id, Vec2 at, float size, float degrees) {
		double a = Math.toRadians(degrees);
		float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
		for (List<Vec2> stroke : GlyphDictionary.bundled().get(id).templateStrokes) {
			var points = new ArrayList<Vec2>(stroke.size());
			for (Vec2 p : stroke) {
				Vec2 d = p.minus(MIDDLE).times(size);
				points.add(at.plus(new Vec2(d.x() * cos - d.y() * sin, d.x() * sin + d.y() * cos)));
			}
			into.addStroke(new Stroke(points));
		}
	}

	private static Map<String, Recipe> load() {
		try (var in = new InputStreamReader(SpellBook.class.getResourceAsStream("/witchcraft/spells.json"), StandardCharsets.UTF_8)) {
			var recipes = new LinkedHashMap<String, Recipe>();
			for (var element : JsonParser.parseReader(in).getAsJsonArray()) {
				var o = element.getAsJsonObject();
				var signs = new ArrayList<Sign>();
				for (var s : o.getAsJsonArray("signs")) {
					var sign = s.getAsJsonObject();
					signs.add(new Sign(sign.get("id").getAsString(), sign.get("angle").getAsFloat(), sign.get("turn").getAsFloat()));
				}
				String id = o.get("id").getAsString();
				recipes.put(id, new Recipe(id, o.get("difficulty").getAsInt(), o.get("sigil").getAsString(), List.copyOf(signs)));
			}
			return recipes;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
