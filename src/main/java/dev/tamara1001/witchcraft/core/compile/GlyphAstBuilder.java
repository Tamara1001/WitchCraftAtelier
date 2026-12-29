package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.glyph.GlyphEntry;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.parse.ParsedSeal;
import dev.tamara1001.witchcraft.core.parse.RingLayer;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;
import dev.tamara1001.witchcraft.core.recognize.GlyphPrediction;
import dev.tamara1001.witchcraft.core.recognize.OpinionSource;
import dev.tamara1001.witchcraft.core.recognize.SecondOpinion;
import dev.tamara1001.witchcraft.core.recognize.SecondOpinionMode;
import dev.tamara1001.witchcraft.core.recognize.TemplateRecognizer;
import dev.tamara1001.witchcraft.core.recognize.TemplateResult;
import java.util.List;

public final class GlyphAstBuilder {

	public static final float MinConfidence = 0.48f;

	public static final float AmbiguityMargin = 0.12f;
	public static final float MessyNeatness = 0.5f;

	public static GlyphAST build(ParsedSeal seal, GlyphPrediction[] predictions, GlyphDictionary dictionary,
		SecondOpinionMode secondOpinion) {
		var ast = new GlyphAST();
		ast.ring = seal.ring;
		if (!seal.ring.found) ast.warn(GlyphWarnings.NoRingDetected);
		else if (!seal.ring.complete) ast.warn(GlyphWarnings.RingIncomplete);

		var sigils = new java.util.ArrayList<GlyphRecognition>();
		int index = 0;
		for (var candidate : seal.allCandidates()) {
			GlyphPrediction prediction = predictions[index++];
			var recognition = recognize(candidate, prediction, dictionary, seal.ring.found);
			if (secondOpinion != SecondOpinionMode.OFF && seal.ring.found)
				applySecondOpinion(recognition, prediction, dictionary, secondOpinion);
			if (!recognition.recognized) ast.unknowns.add(recognition);
			else if (recognition.kind() == GlyphKind.SIGIL) sigils.add(recognition);
			else ast.signs.add(recognition);
		}

		sigils.sort((a, b) -> Float.compare(primaryScore(b), primaryScore(a)));
		if (sigils.size() > 0) ast.primarySigil = sigils.get(0);
		for (int i = 1; i < sigils.size(); i++) ast.extraSigils.add(sigils.get(i));

		collectWarnings(ast);
		ast.metrics = calculateMetrics(ast);
		return ast;
	}

	private static GlyphRecognition recognize(SymbolCandidate candidate, GlyphPrediction prediction, GlyphDictionary dictionary, boolean hasRing) {
		var entry = dictionary.get(prediction.bestIndex);
		var r = new GlyphRecognition();
		r.candidate = candidate;
		r.entry = entry;
		r.confidence = prediction.confidence();
		r.rotationDeg = prediction.rotationDeg;

		float[] p = prediction.probabilities;
		for (int k = 0; k < p.length; k++) {
			if (k == prediction.bestIndex) continue;
			r.competitorConfidence = Mathf.max(r.competitorConfidence, p[k]);
			if (dictionary.get(k).kind == entry.kind) r.sameKindAlternateConfidence = Mathf.max(r.sameKindAlternateConfidence, p[k]);
		}

		if (entry.kind == GlyphKind.UNKNOWN) r.rejectReason = "unknown_class";
		else if (r.confidence < MinConfidence) r.rejectReason = "low_confidence";
		else if (hasRing && !layerAllowed(entry, candidate.layer)) r.rejectReason = "wrong_layer";
		r.recognized = r.rejectReason == null;
		return r;
	}

	private static void applySecondOpinion(GlyphRecognition r, GlyphPrediction prediction, GlyphDictionary dictionary,
		SecondOpinionMode mode) {

		if (mode == SecondOpinionMode.RESCUE && r.recognized) return;

		TemplateResult template = TemplateRecognizer.of(dictionary).recognize(r.candidate);
		float margin = SecondOpinion.margin(prediction.probabilities, prediction.bestIndex);
		switch (SecondOpinion.resolve(mode, r.recognized, r.entry, r.confidence, margin, r.candidate, template)) {
			case MODEL:
				r.rejectReason = null;
				break;
			case TEMPLATE:
				if (!template.best.id.equals(r.entry.id)) r.rotationDeg = template.rotationDeg;
				r.entry = template.best;
				r.confidence = template.confidence;
				r.competitorConfidence = 0f;
				r.sameKindAlternateConfidence = 0f;
				r.rejectReason = null;
				break;
			default:
				if (r.rejectReason == null) r.rejectReason = "low_confidence";
				break;
		}
		r.recognized = r.rejectReason == null;
	}

	private static boolean layerAllowed(GlyphEntry entry, RingLayer layer) {
		if (entry.allowedLayers.length == 0) return true;
		String name = switch (layer) {
			case CENTER -> "center";
			case MIDDLE -> "middle";
			case OUTER -> "outer";
			default -> "boundary";
		};
		return List.of(entry.allowedLayers).contains(name);
	}

	private static float primaryScore(GlyphRecognition sigil) {
		float bonus = sigil.candidate.layer == RingLayer.CENTER ? 0.12f : sigil.candidate.radiusNorm <= 0.45f ? 0.06f : 0f;
		return sigil.confidence + bonus;
	}

	private static void collectWarnings(GlyphAST ast) {
		if (ast.extraSigils.size() > 0) ast.warn(GlyphWarnings.UnsupportedMultipleSigils);
		if (ast.primarySigil == null) ast.warn(GlyphWarnings.MissingPrimarySigil);

		for (var u : ast.unknowns) {
			if (u.candidate.radiusNorm <= 0.36f) ast.warn(GlyphWarnings.CenterUnknownContamination);
			if ("wrong_layer".equals(u.rejectReason)) ast.warn(GlyphWarnings.SymbolWrongLayer);
		}

		for (var r : recognized(ast)) {
			if (r.candidate.nearBoundary) ast.warn(GlyphWarnings.SymbolNearLayerBoundary);
			if (r.isAmbiguous()) ast.warn(GlyphWarnings.SymbolAmbiguous);
			if (r.candidate.neatness < MessyNeatness) ast.warn(GlyphWarnings.SymbolMessy);
		}
	}

	private static List<GlyphRecognition> recognized(GlyphAST ast) {
		var all = new java.util.ArrayList<GlyphRecognition>();
		if (ast.primarySigil != null) all.add(ast.primarySigil);
		all.addAll(ast.extraSigils);
		all.addAll(ast.signs);
		return all;
	}

	private static GlobalMetrics calculateMetrics(GlyphAST ast) {
		float neatnessSum = ast.ring.neatness;
		int neatnessCount = ast.ring.neatness > 0f ? 1 : 0;
		int ambiguous = 0, messy = 0;
		for (var r : recognized(ast)) {
			if (r.candidate.neatness > 0f) { neatnessSum += r.candidate.neatness; neatnessCount++; }
			if (r.isAmbiguous()) ambiguous++;
			if (r.candidate.neatness < MessyNeatness) messy++;
		}

		Vec2 bias = Vec2.ZERO;
		for (var s : ast.signs) {
			float weight = s.confidence * s.candidate.neatness * Mathf.max(0.3f, s.candidate.sizeNorm + s.candidate.lengthNorm);
			bias = bias.plus(GeometryUtils.vectorFromAngleDeg(s.candidate.angleDeg).times(weight));
		}
		float biasMagnitude = bias.magnitude() < 0.001f ? 0f : 1f;

		float ringNeatness = ast.ring.found ? ast.ring.neatness : 0.4f;
		GlobalMetrics r = new GlobalMetrics();
		r.neatness = neatnessCount > 0 ? Mathf.clamp01(neatnessSum / neatnessCount) : 0f;
		r.radialSymmetry = Mathf.clamp01(1f - biasMagnitude * 0.35f);
		r.instability = Mathf.clamp01(
				0.22f +
				Mathf.clamp01(ast.unknowns.size() / 6f) * 0.34f +
				Mathf.clamp01(ambiguous / 5f) * 0.12f +
				Mathf.clamp01(messy / 8f) * 0.08f +
				(1f - ringNeatness) * 0.36f);
		return r;
	}
}
