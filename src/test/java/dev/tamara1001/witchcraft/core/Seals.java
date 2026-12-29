package dev.tamara1001.witchcraft.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.draw.StrokeCleaner;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.read.SealReader;
import dev.tamara1001.witchcraft.core.read.SealReading;
import dev.tamara1001.witchcraft.core.recognize.GlyphClassifier;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Drawings the tests share: recorded by hand in the original game, or built from the dictionary templates. */
final class Seals {
	private Seals() {}

	static final Vec2 CENTER = new Vec2(0.5f, 0.5f);

	static JsonObject fixture(String name) throws Exception {
		try (InputStream in = Seals.class.getResourceAsStream("/fixtures/" + name + ".json")) {
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	static DrawingSession strokesOf(JsonObject fixture) {
		JsonArray iso = fixture.getAsJsonArray("iso");
		float sx = iso.get(0).getAsFloat(), sy = iso.get(1).getAsFloat();
		var session = new DrawingSession();
		for (var stroke : fixture.getAsJsonArray("strokes")) {
			var points = new ArrayList<Vec2>();
			for (var p : stroke.getAsJsonArray())
				points.add(new Vec2(p.getAsJsonArray().get(0).getAsFloat() * sx, p.getAsJsonArray().get(1).getAsFloat() * sy));
			session.addStroke(new Stroke(points));
		}
		return session;
	}

	/** A circle drawn as one stroke. Below 360 degrees it stays open. */
	static Stroke circle(Vec2 center, float radius, float degrees) {
		var points = new ArrayList<Vec2>();
		int steps = 72;
		for (int i = 0; i <= steps; i++) {
			double a = Math.toRadians(degrees * i / steps);
			points.add(center.plus(new Vec2((float) Math.cos(a), (float) Math.sin(a)).times(radius)));
		}
		return new Stroke(points);
	}

	/** Adds a glyph from the dictionary with its centre at {@code at} and the given height, turned counterclockwise. */
	static void glyph(DrawingSession into, String id, Vec2 at, float size, float degrees) {
		double a = Math.toRadians(degrees);
		float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
		for (List<Vec2> stroke : GlyphDictionary.bundled().get(id).templateStrokes) {
			var points = new ArrayList<Vec2>();
			for (Vec2 p : stroke) {
				Vec2 d = p.minus(CENTER).times(size);
				points.add(at.plus(new Vec2(d.x() * cos - d.y() * sin, d.x() * sin + d.y() * cos)));
			}
			into.addStroke(new Stroke(points));
		}
	}

	static SealReading read(DrawingSession session) {
		var cleaned = StrokeCleaner.cleanSession(session, StrokeCleaner.DefaultTolerance, StrokeCleaner.DefaultSplineResolution);
		return SealReader.read(cleaned, GlyphClassifier.bundled(), GlyphDictionary.bundled(), 0f);
	}
}
