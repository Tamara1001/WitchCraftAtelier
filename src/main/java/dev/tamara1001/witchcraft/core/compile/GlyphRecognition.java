package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.glyph.GlyphEntry;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;

public class GlyphRecognition {
	public SymbolCandidate candidate;
	public GlyphEntry entry;
	public float confidence;

	public float sameKindAlternateConfidence;

	public float competitorConfidence;
	public boolean recognized;

	public float rotationDeg = Float.NaN;

	public String rejectReason;

	public String id() { return entry.id; }
	public GlyphKind kind() { return entry.kind; }
	public boolean isAmbiguous() { return confidence - competitorConfidence < GlyphAstBuilder.AmbiguityMargin; }
}
