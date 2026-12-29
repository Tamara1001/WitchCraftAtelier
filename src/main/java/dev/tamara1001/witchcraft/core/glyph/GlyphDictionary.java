package dev.tamara1001.witchcraft.core.glyph;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every known sigil and sign, addressable by id or by the class index the network outputs. */
public class GlyphDictionary {
	private static final String ROOT = "/witchcraft/";
	private final Map<String, GlyphEntry> byId = new LinkedHashMap<>();
	private final String[] idByIndex;

	private GlyphDictionary(String[] idByIndex) { this.idByIndex = idByIndex; }

	/** Holder so the files are read once, on first use. */
	private static final class Bundled { static final GlyphDictionary INSTANCE = load(); }

	public static GlyphDictionary bundled() { return Bundled.INSTANCE; }

	public int classCount() { return idByIndex.length; }

	public Collection<GlyphEntry> entries() { return byId.values(); }

	public GlyphEntry get(int classIndex) {
		return classIndex < 0 || classIndex >= idByIndex.length ? GlyphEntry.unknown("class:" + classIndex) : get(idByIndex[classIndex]);
	}

	public GlyphEntry get(String id) {
		GlyphEntry entry = byId.get(id);
		return entry != null ? entry : GlyphEntry.unknown(id);
	}

	public int indexOf(String id) { return Arrays.asList(idByIndex).indexOf(id); }

	/** One example session per class, in class order. Null where a glyph has no template. */
	public DrawingSession[] templateSessions() {
		DrawingSession[] sessions = new DrawingSession[idByIndex.length];
		for (int i = 0; i < sessions.length; i++) {
			GlyphEntry entry = get(i);
			if (entry.templateStrokes.isEmpty()) continue;
			sessions[i] = new DrawingSession();
			for (List<Vec2> points : entry.templateStrokes) sessions[i].addStroke(new Stroke(new ArrayList<>(points)));
		}
		return sessions;
	}

	private static GlyphDictionary load() {
		JsonObject map = JsonParser.parseString(read("model/glyph-class-to-idx.json")).getAsJsonObject();
		String[] ids = new String[map.size()];
		for (Map.Entry<String, JsonElement> e : map.entrySet()) ids[e.getValue().getAsInt()] = e.getKey();
		GlyphDictionary dictionary = new GlyphDictionary(ids);
		for (String file : read("dictionary/index.txt").lines().toList()) {
			if (file.isBlank()) continue;
			GlyphEntry entry = parse(read("dictionary/" + file.trim()), file.startsWith("sigils") ? GlyphKind.SIGIL : GlyphKind.SIGN);
			dictionary.byId.put(entry.id, entry);
		}
		return dictionary;
	}

	private static GlyphEntry parse(String json, GlyphKind kind) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		GlyphEntry entry = GlyphEntry.unknown(o.get("id").getAsString());
		entry.kind = kind;
		if (o.has("displayName")) entry.displayName = o.get("displayName").getAsString();
		if (o.has("element") && !o.get("element").isJsonNull()) entry.element = o.get("element").getAsString();
		if (o.has("referenceSizeNorm")) entry.referenceSizeNorm = o.get("referenceSizeNorm").getAsFloat();
		Gson gson = new Gson();
		if (o.has("allowedLayers")) entry.allowedLayers = gson.fromJson(o.get("allowedLayers"), String[].class);
		if (o.has("semantic")) entry.semantic = gson.fromJson(o.get("semantic"), GlyphSemantic.class);
		if (o.has("strokeTemplate")) {
			JsonArray strokes = o.getAsJsonObject("strokeTemplate").getAsJsonArray("strokes");
			for (JsonElement stroke : strokes) {
				List<Vec2> points = new ArrayList<>();
				// Templates come in screen space (Y down).
				for (JsonElement p : stroke.getAsJsonArray())
					points.add(new Vec2(p.getAsJsonObject().get("x").getAsFloat(), 1f - p.getAsJsonObject().get("y").getAsFloat()));
				entry.templateStrokes.add(points);
			}
		}
		return entry;
	}

	private static String read(String path) {
		try (InputStream in = GlyphDictionary.class.getResourceAsStream(ROOT + path)) {
			if (in == null) throw new IOException("Missing resource " + path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
