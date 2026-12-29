package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.glyph.GlyphEntry;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.parse.RingLayer;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;
import java.util.List;

public final class SecondOpinion {
	public static final float AcceptConfidence = 0.74f;
	public static final float AcceptMargin = 0.16f;
	public static final float OverrideConfidence = 0.84f;
	public static final float OverrideMargin = 0.18f;
	public static final float SuperConfidence = 0.94f;
	public static final float SuperMargin = 0.28f;

	public static boolean layerAccepts(GlyphEntry entry, SymbolCandidate candidate) {
		if (entry.allowedLayers.length == 0) return candidate.layer != RingLayer.OUTSIDE;
		return java.util.List.of(entry.allowedLayers).contains(TemplateRecognizer.layerName(candidate.layer)) || candidate.nearBoundary;
	}

	public static float margin(float[] probabilities, int best) {
		float second = 0f;
		for (int i = 0; i < probabilities.length; i++)
			if (i != best) second = Mathf.max(second, probabilities[i]);
		return probabilities[best] - second;
	}

	private static boolean verifierPassed(TemplateResult template) {
		if (template.status == TemplateStatus.CONTAMINATED) return false;
		if (template.recognized || template.status == TemplateStatus.AMBIGUOUS) return true;
		boolean signal = template.confidence >= 0.36f;
		boolean ink = template.candidateExplained >= 0.42f && template.templateCovered >= 0.34f && 1f - template.candidateExplained <= 0.72f;
		return signal && (ink || template.structureScore >= 0.5f);
	}

	public static boolean acceptModel(GlyphEntry model, float confidence, float margin, SymbolCandidate candidate,
		TemplateResult template) {
		if (model.kind == GlyphKind.UNKNOWN || !layerAccepts(model, candidate)) return false;
		if (model.id.equals("region") && lineSpread(candidate) < TemplateRecognizer.RegionMinLineSpread) return false;

		boolean certain = confidence >= SuperConfidence && margin >= SuperMargin;
		if (template.recognized && template.best.id.equals(model.id))
			return confidence > template.confidence && (certain || confidence >= AcceptConfidence && margin >= AcceptMargin);
		if (certain) return true;
		if (!template.recognized)
			return verifierPassed(template) && confidence >= AcceptConfidence && margin >= AcceptMargin;
		return confidence >= OverrideConfidence && confidence >= template.confidence + OverrideMargin && margin >= AcceptMargin;
	}

	public static OpinionSource resolve(SecondOpinionMode mode, boolean modelOk, GlyphEntry model, float confidence, float margin,
		SymbolCandidate candidate, TemplateResult template) {
		if (mode == SecondOpinionMode.RESCUE)
			return modelOk ? OpinionSource.MODEL : template.recognized ? OpinionSource.TEMPLATE : OpinionSource.NONE;
		if (acceptModel(model, confidence, margin, candidate, template)) return OpinionSource.MODEL;

		return template.recognized ? OpinionSource.TEMPLATE : OpinionSource.NONE;
	}

	private static float lineSpread(SymbolCandidate candidate) {
		var strokes = new java.util.ArrayList<List<Vec2>>(candidate.strokes.strokes.size());
		for (var s : candidate.strokes.strokes) strokes.add(s.points);
		return TemplateRecognizer.featuresOf(strokes).lineSpread;
	}
}
