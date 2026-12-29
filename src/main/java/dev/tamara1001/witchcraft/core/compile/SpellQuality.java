package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.math.Mathf;

public final class SpellQuality {
	private static final float MaxUnknownsBeforeInstability = 4f;

	public static float quality(GlyphAST ast) {
		float ring = ast.ring.found ? ast.ring.neatness : 0f;
		float primary = (ast.primarySigil != null ? ast.primarySigil.confidence : 0f);
		float signConfidence = 0f;
		for (var s : ast.signs) signConfidence += s.confidence;
		if (ast.signs.size() > 0) signConfidence /= ast.signs.size();
		float insideScore = 1f - Mathf.min(1f, ast.unknowns.size() / 7f);

		return Mathf.clamp01(
			ring * 0.25f +
			primary * 0.25f +
			(signConfidence > 0f ? signConfidence : primary * 0.7f) * 0.2f +
			ast.metrics.neatness * 0.15f +
			ast.metrics.radialSymmetry * 0.1f +
			insideScore * 0.05f);
	}

	public static float stability(GlyphAST ast) {
		float ringNeatness = ast.ring.found ? ast.ring.neatness : 0f;

		float symbolSum = 0f;
		int symbolCount = 0;
		if (ast.primarySigil != null && ast.primarySigil.candidate.neatness > 0f) {
			symbolSum += ast.primarySigil.candidate.neatness;
			symbolCount++;
		}
		for (var s : ast.signs) {
			if (s.candidate.neatness <= 0f) continue;
			symbolSum += s.candidate.neatness;
			symbolCount++;
		}
		float symbolNeatness = symbolCount > 0 ? symbolSum / symbolCount : 0.35f;

		float unknownPenalty = Mathf.min(0.34f, ast.unknowns.size() / MaxUnknownsBeforeInstability * 0.24f);
		float ambiguityPenalty = ast.primarySigil == null
			? 0.14f
			: Mathf.max(0f, ast.primarySigil.competitorConfidence - ast.primarySigil.confidence + 0.14f);
		float boundaryPenalty = ast.warnings.contains(GlyphWarnings.SymbolNearLayerBoundary) ? 0.08f : 0f;
		float centerPenalty = ast.warnings.contains(GlyphWarnings.CenterUnknownContamination) ? 0.16f : 0f;

		return Mathf.clamp01(
			ringNeatness * 0.36f +
			symbolNeatness * 0.34f +
			ast.metrics.radialSymmetry * 0.12f +
			(1f - ast.metrics.instability) * 0.18f -
			unknownPenalty - ambiguityPenalty - boundaryPenalty - centerPenalty);
	}
}
