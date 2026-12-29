package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.parse.RingInfo;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;

public final class DecompositionScorer {

	public static final float DominantSigilScore = 0.85f;
	public static final float CoverageFloor = 0.3f;
	public static final float CoverageFull = 0.8f;
	public static final float SizeRatioMin = 0.45f;
	public static final float SigilSizeRatioMax = 2.2f;
	public static final float SignSizeRatioMax = 1.5f;
	public static final float SizeRatioFade = 1f;
	public static final float DefaultReferenceSizeNorm = 0.3f;

	public static float wholeness(SymbolCandidate candidate, GlyphDictionary dictionary) {
		TemplateRecognizer.Plan sigilPlan = null, signPlan = null;
		float best = 0f;

		for (var entry : TemplateRecognizer.of(dictionary).entries()) {
			boolean sign = entry.glyph.kind == GlyphKind.SIGN;
			if (sign && best >= DominantSigilScore) break;
			float layer = TemplateRecognizer.layerScore(entry.glyph, candidate);
			if (layer < 0.5f) continue;

			float reference = entry.glyph.referenceSizeNorm > 0f ? entry.glyph.referenceSizeNorm : DefaultReferenceSizeNorm;
			float prior = sizePrior(sign, candidate.sizeNorm / reference);
			if (layer * prior <= best) continue;

			if (sign && signPlan == null) signPlan = TemplateRecognizer.buildPlan(GlyphKind.SIGN, candidate);
			if (!sign && sigilPlan == null) sigilPlan = TemplateRecognizer.buildPlan(GlyphKind.SIGIL, candidate);
			var plan = sign ? signPlan : sigilPlan;
			for (var example : entry.examples) {
				ShapeMatch match = ShapeMatcher.score(plan.shapes, plan.rotations, example, true);
				float coverage = Mathf.clamp01((match.chamfer.templateCovered - CoverageFloor) / (CoverageFull - CoverageFloor));
				best = Mathf.max(best, match.confidence * layer * coverage * prior);
			}
		}
		return best;
	}

	private static float sizePrior(boolean sign, float ratio) {
		if (ratio < SizeRatioMin) return Mathf.clamp01(ratio / SizeRatioMin);
		float ceiling = sign ? SignSizeRatioMax : SigilSizeRatioMax;
		return ratio > ceiling ? Mathf.clamp01(1f - (ratio - ceiling) / SizeRatioFade) : 1f;
	}

	public static float wholeness(DrawingSession strokes, RingInfo ring, GlyphDictionary dictionary) { return wholeness(SymbolCandidate.build(strokes, ring.center, ring.radius), dictionary); }
}
