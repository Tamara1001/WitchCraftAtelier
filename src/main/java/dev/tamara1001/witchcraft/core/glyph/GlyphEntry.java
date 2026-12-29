package dev.tamara1001.witchcraft.core.glyph;

import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.ArrayList;
import java.util.List;

/** A glyph of the dictionary: a sigil sets the element, a sign shapes the spell. */
public class GlyphEntry {
	public String id;
	public String displayName;
	public GlyphKind kind = GlyphKind.UNKNOWN;
	/** fire | water | wind | earth | light. Sigils only. */
	public String element;
	/** Regular size of the glyph as a fraction of the ring diameter. */
	public float referenceSizeNorm;
	public String[] allowedLayers = {};
	public GlyphSemantic semantic = new GlyphSemantic();
	/** Example strokes in 0..1, Y up. */
	public List<List<Vec2>> templateStrokes = new ArrayList<>();

	public static GlyphEntry unknown(String id) {
		GlyphEntry e = new GlyphEntry();
		e.id = id;
		e.displayName = id;
		return e;
	}
}
