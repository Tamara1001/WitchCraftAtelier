package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.glyph.GlyphEntry;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.parse.RingLayer;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;
import java.util.List;

public final class TemplateRecognizer {

	public static final float MinConfidence = 0.48f;
	public static final float AmbiguityGap = 0.065f;
	public static final float ContaminationThreshold = 0.5f;
	public static final float MinTemplateCoverage = 0.55f;
	private static final int SimpleSignStrokeLimit = 6;
	private static final int SimpleSignFloorStrokeLimit = 2;
	private static final float SimpleSignFloorScore = 0.86f;
	private static final float SimpleSignFloorConfidence = 0.54f;
	private static final float SimpleSignMinCoverage = 0.78f;
	private static final String RegionSignId = "region";
	public static final float RegionMinLineSpread = 0.14f;
	private static final float RegionFullLineSpread = 0.26f;
	private static final float RegionFlatConfidenceCap = 0.34f;
	private static final float ShapeResampleStep = 0.12f;
	private static final float StraightCurvatureLimit = 1.1f;
	private static final float LoopCloseFraction = 0.24f;
	private static final float SimplifiedStrokeMinLength = 0.07f;

	private static final float CanonicalSignAngleDeg = 270f;
	private static final float SignToleranceDeg = 15f;
	private static final float[] SignRotations = { -SignToleranceDeg, 0f, SignToleranceDeg };

	static final class Features {
		public float aspectRatio, straightness, loopRatio, lineSpread, orientationDeg;
		public int strokeCount;
		public float[] profile;
	}

	static final class Entry {
		public GlyphEntry glyph;
		public Features template;
		public final List<MatchShape> examples = new java.util.ArrayList<>(2);
	}

	private static final java.util.Map<GlyphDictionary, TemplateRecognizer> CACHE =
		java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	private final List<Entry> entries = new java.util.ArrayList<>();

	List<Entry> entries() { return entries; }

	public static TemplateRecognizer of(GlyphDictionary dictionary) {
		return CACHE.computeIfAbsent(dictionary, TemplateRecognizer::new);
	}

	private TemplateRecognizer(GlyphDictionary dictionary) {

		var glyphs = new java.util.ArrayList<>(dictionary.entries());
		glyphs.sort((a, b) -> a.kind != b.kind ? a.kind.compareTo(b.kind) : a.id.compareTo(b.id));
		for (var glyph : glyphs) {
			if (glyph.kind == GlyphKind.UNKNOWN || glyph.templateStrokes.size() == 0) continue;
			var entry = new Entry();
			entry.glyph = glyph;
			entry.template = featuresOf(glyph.templateStrokes);
			entry.examples.add(ShapeMatcher.prepare(glyph.templateStrokes, 0f));

			var simplified = new java.util.ArrayList<List<Vec2>>();
			for (var stroke : glyph.templateStrokes)
				if (pathLength(stroke) >= SimplifiedStrokeMinLength) simplified.add(stroke);
			if (simplified.size() >= 2 && simplified.size() != glyph.templateStrokes.size())
				entry.examples.add(ShapeMatcher.prepare(simplified, 0f));
			entries.add(entry);
		}
	}

	static final class Plan {

		public float baseRotationDeg;
		public float[] rotations;
		public MatchShape[] shapes;
		public Features features;
	}

	static Plan buildPlan(GlyphKind kind, SymbolCandidate candidate) {
		var strokes = new java.util.ArrayList<List<Vec2>>(candidate.strokes.strokes.size());
		float baseRotation = kind == GlyphKind.SIGN
			? GeometryUtils.normalizeAngleDeg(CanonicalSignAngleDeg - candidate.angleDeg)
			: 0f;
		for (var stroke : candidate.strokes.strokes) {
			if (baseRotation == 0f) { strokes.add(stroke.points); continue; }
			var rotated = new java.util.ArrayList<Vec2>(stroke.points.size());
			for (var p : stroke.points) rotated.add(GeometryUtils.rotatePointAroundPivot(p, candidate.center, baseRotation));
			strokes.add(rotated);
		}

		var plan = new Plan();
		plan.baseRotationDeg = baseRotation;
		plan.rotations = kind == GlyphKind.SIGN ? SignRotations : ShapeMatcher.FullRotations;
		plan.features = featuresOf(strokes);
		plan.shapes = new MatchShape[plan.rotations.length];
		for (int r = 0; r < plan.rotations.length; r++) plan.shapes[r] = ShapeMatcher.prepare(strokes, plan.rotations[r]);
		return plan;
	}

	static float layerScore(GlyphEntry entry, SymbolCandidate candidate) {
		if (entry.allowedLayers.length == 0) return 0.75f;
		if (List.of(entry.allowedLayers).contains(layerName(candidate.layer))) return 1f;
		return candidate.nearBoundary ? 0.72f : 0.34f;
	}

	static String layerName(RingLayer layer) {
		switch (layer) {
			case CENTER: return "center";
			case MIDDLE: return "middle";
			case OUTER: return "outer";
			default: return "boundary";
		}
	}

	private static final class Scored {
		public GlyphEntry glyph;
		public float confidence, structure, rotationDeg;
		public ShapeMatch match;
	}

	private final java.util.Map<SymbolCandidate, TemplateResult> results =
		java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	public TemplateResult recognize(SymbolCandidate candidate) { return results.computeIfAbsent(candidate, this::score); }

	private TemplateResult score(SymbolCandidate candidate) {
		Plan sigilPlan = null, signPlan = null;
		Scored best = null, second = null;
		float[] sigilRank = new float[2], signRank = new float[2];

		for (var entry : entries) {
			boolean sign = entry.glyph.kind == GlyphKind.SIGN;
			if (sign && signPlan == null) signPlan = buildPlan(GlyphKind.SIGN, candidate);
			if (!sign && sigilPlan == null) sigilPlan = buildPlan(GlyphKind.SIGIL, candidate);
			Plan plan = sign ? signPlan : sigilPlan;

			Scored own = null;
			for (var example : entry.examples) {
				Scored scored = scoreEntry(entry, example, candidate, plan);
				if (own == null || scored.confidence > own.confidence) own = scored;
			}

			rank(own.confidence, sign ? signRank : sigilRank);

			if (best == null || own.confidence > best.confidence) { second = best; best = own; }
			else if (second == null || own.confidence > second.confidence) second = own;
		}

		if (best == null) return new TemplateResult();
		float secondSameKind = best.glyph.kind == GlyphKind.SIGN ? signRank[1] : sigilRank[1];

		ChamferScore ink = best.match.chamfer;
		boolean accepted = best.confidence >= MinConfidence &&
						ink.unexplained() <= ContaminationThreshold &&
						ink.templateCovered >= MinTemplateCoverage &&
						layerScore(best.glyph, candidate) >= 0.7f;
		TemplateStatus status = statusOf(candidate, best, Mathf.max(second != null ? second.confidence : 0f, secondSameKind), accepted);

		TemplateResult r = new TemplateResult();
		r.best = best.glyph;
		r.confidence = best.confidence;
		r.status = status;
		r.recognized = best.confidence >= MinConfidence && (status == TemplateStatus.VALID || status == TemplateStatus.VALID_MESSY);
		r.rotationDeg = best.rotationDeg;
		r.candidateExplained = ink.candidateExplained;
		r.templateCovered = ink.templateCovered;
		r.structureScore = best.structure;
		return r;
	}

	/** Keeps the two highest scores in {@code top}. */
	private static void rank(float value, float[] top) {
		if (value > top[0]) { top[1] = top[0]; top[0] = value; }
		else if (value > top[1]) top[1] = value;
	}

	private static float overdraw(SymbolCandidate candidate) {
		Vec2[] bounds = candidate.strokes.getBounds();
		Vec2 min = bounds[0], max = bounds[1];
		float length = 0f;
		for (var s : candidate.strokes.strokes) length += GeometryUtils.strokeLength(s);
		float perimeter = Mathf.max(1e-6f, (max.x() - min.x() + max.y() - min.y()) * 2f);
		return Mathf.clamp01(length / perimeter - 0.72f);
	}

	private static TemplateStatus statusOf(SymbolCandidate candidate, Scored best, float competitor, boolean accepted) {
		ChamferScore ink = best.match.chamfer;
		boolean contaminated =
			(ink.contaminationRisk >= 0.62f && ink.unexplained() >= ContaminationThreshold * 0.68f) ||
			(candidate.sizeNorm >= 0.42f && ink.unexplained() >= ContaminationThreshold * 0.52f && best.confidence < 0.7f) ||
			(ink.unexplained() >= 0.42f && ink.templateCovered <= 0.82f && best.confidence < 0.72f) ||
			(ink.unexplained() >= ContaminationThreshold && ink.templateCovered >= MinTemplateCoverage);
		if (contaminated) return TemplateStatus.CONTAMINATED;
		if (ink.templateCovered < MinTemplateCoverage)
			return best.confidence >= MinConfidence * 0.9f ? TemplateStatus.AMBIGUOUS : TemplateStatus.UNKNOWN;
		if (best.structure < 0.42f && best.confidence < 0.7f) return TemplateStatus.AMBIGUOUS;
		if (!accepted) return TemplateStatus.UNKNOWN;

		boolean clearInk = ink.inkScore >= 0.92f && ink.candidateExplained >= 0.98f && ink.templateCovered >= 0.98f;
		if (!clearInk && best.confidence - competitor < AmbiguityGap) return TemplateStatus.AMBIGUOUS;
		boolean messy = overdraw(candidate) >= 0.24f || candidate.neatness <= 0.74f ||
					 (ink.candidateExplained >= 0.9f && ink.softDice < 0.74f);
		return messy ? TemplateStatus.VALID_MESSY : TemplateStatus.VALID;
	}

	private static Scored scoreEntry(Entry entry, MatchShape example, SymbolCandidate candidate, Plan plan) {
		ShapeMatch match = ShapeMatcher.score(plan.shapes, plan.rotations, example);
		ChamferScore ink = match.chamfer;
		boolean sign = entry.glyph.kind == GlyphKind.SIGN;
		boolean region = sign && entry.glyph.id.equals(RegionSignId);
		Features template = entry.template;
		Features features = plan.features;

		float matcherConfidence = Mathf.clamp01(match.pScore * 0.45f + ink.score * 0.35f);
		Structure s = structure(sign, region, features, template, match);
		float structure = s.score(), countScore = s.countScore(), lineSpreadScore = s.lineSpreadScore();
		float layer = layerScore(entry.glyph, candidate);
		float size = rangeScore(candidate.sizeNorm, 0.045f, 0.46f);

		boolean simple = sign && template.strokeCount <= SimpleSignStrokeLimit;
		float multiplier = simple ? 0.42f + countScore * 0.58f : 1f;
		float cap = simple && ink.templateCovered < SimpleSignMinCoverage ? 0.44f : 1f;
		if (structure < 0.18f && ink.templateCovered < 0.5f) cap = Mathf.min(cap, 0.44f);
		if (region) cap = Mathf.min(cap, RegionFlatConfidenceCap + lineSpreadScore * 0.66f);
		float floor = sign && !region && candidate.layer != RingLayer.CENTER &&
					  template.strokeCount <= SimpleSignFloorStrokeLimit && features.strokeCount == template.strokeCount &&
					  structure >= SimpleSignFloorScore && ink.templateCovered >= 0.34f && ink.candidateExplained >= 0.3f
			? SimpleSignFloorConfidence : 0f;

		float contextual = matcherConfidence * 0.66f + structure * 0.16f + layer * 0.09f + size * 0.04f + candidate.neatness * 0.05f;
		float lifted = Mathf.min(contextual, matcherConfidence + 0.04f);
		Scored r = new Scored();
		r.glyph = entry.glyph;
		r.confidence = Mathf.max(Mathf.min(Mathf.clamp01(lifted * multiplier), cap), floor);
		r.structure = structure;
		r.rotationDeg = GeometryUtils.normalizeAngleDeg(-(plan.baseRotationDeg + match.rotationDeg));
		r.match = match;
		return r;
	}

	private static float rangeScore(float value, float min, float max) {
		if (value < min) return Mathf.clamp01(value / Mathf.max(0.001f, min));
		return value > max ? Mathf.clamp01(1f - (value - max) / Mathf.max(0.001f, max)) : 1f;
	}

	private record Structure(float score, float countScore, float lineSpreadScore) {}

	private static Structure structure(boolean sign, boolean region, Features candidate, Features template, ShapeMatch match) {
		float blend = 1f - Mathf.abs(match.rotationDeg % 180f + (match.rotationDeg < 0f ? 180f : 0f) - 90f) / 90f;
		float adjusted = Mathf.exp(Mathf.log(Mathf.max(0.001f, candidate.aspectRatio)) * (1f - blend * 2f));
		float aspect = Mathf.clamp01(1f - Mathf.abs(Mathf.log(adjusted / Mathf.max(0.001f, template.aspectRatio))) / 1.1f);

		boolean overdrawCompatible = match.chamfer.candidateExplained >= 0.9f && match.chamfer.templateCovered >= 0.82f &&
								  match.chamfer.unexplained() <= 0.16f;
		float countScore = candidate.strokeCount > 0 && template.strokeCount > 0
			? Mathf.clamp01(1f - (float)Mathf.abs(candidate.strokeCount - template.strokeCount) / Mathf.max(candidate.strokeCount, template.strokeCount))
			: 0f;
		float profile = profileCompatibility(candidate.profile, template.profile);
		if (overdrawCompatible && candidate.strokeCount > template.strokeCount) {
			countScore = Mathf.max(countScore, 0.86f);
			profile = Mathf.max(profile, 0.82f);
		}

		float axisDelta = Mathf.abs(Mathf.deltaAngle(candidate.orientationDeg + match.rotationDeg, template.orientationDeg));
		float axis = Mathf.clamp01(1f - Mathf.min(axisDelta, Mathf.abs(180f - axisDelta)) / 90f);
		float shape = Mathf.clamp01((1f - Mathf.abs(candidate.straightness - template.straightness)) * 0.7f +
									(1f - Mathf.abs(candidate.loopRatio - template.loopRatio)) * 0.3f);
		float lineSpreadScore = region
			? Mathf.clamp01((candidate.lineSpread - RegionMinLineSpread) / Mathf.max(0.001f, RegionFullLineSpread - RegionMinLineSpread))
			: 1f;

		float score;
		if (sign) {
			float strokes = template.strokeCount <= SimpleSignStrokeLimit
				? countScore * 0.58f + profile * 0.42f
				: countScore * 0.24f + profile * 0.76f;
			score = strokes * 0.68f + aspect * 0.2f + axis * 0.12f;
		}
		else score = shape * 0.5f + aspect * 0.2f + profile * 0.18f + countScore * 0.12f;

		if (region) score = Mathf.min(score, RegionFlatConfidenceCap + lineSpreadScore * 0.66f);
		return new Structure(Mathf.clamp01(score), countScore, lineSpreadScore);
	}

	private static float profileCompatibility(float[] a, float[] b) {
		int count = Mathf.max(a.length, b.length);
		if (count == 0) return 1f;
		float distance = 0f;
		for (int i = 0; i < count; i++)
			distance += Mathf.abs((i < a.length ? a[i] : 0f) - (i < b.length ? b[i] : 0f));
		return Mathf.clamp01(1f - distance / 1.4f);
	}

	private static float pathLength(List<Vec2> points) {
		float length = 0f;
		for (int i = 1; i < points.size(); i++) length += Vec2.distance(points.get(i - 1), points.get(i));
		return length;
	}

	static Features featuresOf(List<List<Vec2>> strokes) {
		Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE), max = new Vec2(-Float.MAX_VALUE, -Float.MAX_VALUE);
		Vec2 sum = Vec2.ZERO;
		int count = 0;
		for (var stroke : strokes)
			for (var p : stroke) {
				min = Vec2.min(min, p);
				max = Vec2.max(max, p);
				sum = sum.plus(p);
				count++;
			}
		if (count == 0) { min = max = Vec2.ZERO; }
		Vec2 centroid = count > 0 ? sum.div(count) : Vec2.ZERO;

		float xx = 0f, xy = 0f, yy = 0f;
		for (var stroke : strokes)
			for (var p : stroke) {
				Vec2 d = p.minus(centroid);
				xx += d.x() * d.x();
				xy += d.x() * d.y();
				yy += d.y() * d.y();
			}
		float lineSpread = 0f;
		if (count >= 3) {
			float trace = (xx + yy) / count;
			float root = Mathf.sqrt(Mathf.max(0f, (xx - yy) * (xx - yy) + 4f * xy * xy)) / count;
			float major = (trace + root) * 0.5f, minor = (trace - root) * 0.5f;
			if (major > 0.000001f * 0.000001f) lineSpread = Mathf.clamp01(Mathf.sqrt(Mathf.max(0f, minor) / major));
		}

		var lengths = new java.util.ArrayList<Float>(strokes.size());
		float total = 0f;
		for (var stroke : strokes) {
			float length = pathLength(stroke);
			if (length <= 0.000001f) continue;
			lengths.add(length);
			total += length;
		}
		lengths.sort((a, b) -> b.compareTo(a));
		var profile = new float[lengths.size()];
		for (int i = 0; i < profile.length; i++) profile[i] = lengths.get(i) / total;

		float[] signature = shapeSignature(strokes, min, Mathf.max(max.x() - min.x(), max.y() - min.y(), 0.000001f));

		Features r = new Features();
		r.aspectRatio = Mathf.max(0.001f, max.x() - min.x()) / Mathf.max(0.001f, max.y() - min.y());
		r.strokeCount = strokes.size();
		r.orientationDeg = count >= 2 ? GeometryUtils.normalizeAngleDeg(0.5f * Mathf.atan2(2f * xy, xx - yy) * Mathf.Rad2Deg) : 0f;
		r.profile = profile;
		r.lineSpread = lineSpread;
		r.straightness = signature[0];
		r.loopRatio = signature[1];
		return r;
	}

	/** {straightness, loop ratio}, both 0 to 1. */
	private static float[] shapeSignature(List<List<Vec2>> strokes, Vec2 min, float scale) {
		float straight = 0f, curved = 0f, total = 0f, loops = 0f;
		var normalized = new java.util.ArrayList<Vec2>();
		var resampled = new java.util.ArrayList<Vec2>();
		for (var stroke : strokes) {
			if (stroke.size() < 2) continue;
			normalized.clear();
			for (var p : stroke) normalized.add(p.minus(min).div(scale));
			float length = pathLength(normalized);
			if (length <= 0.000001f) continue;
			total += length;
			if (Vec2.distance(normalized.get(0), normalized.get(normalized.size() - 1)) < LoopCloseFraction * length) loops += length;

			resampleByStep(normalized, resampled);
			for (int i = 1; i + 1 < resampled.size(); i++) {
				Vec2 a = resampled.get(i).minus(resampled.get(i - 1)), b = resampled.get(i + 1).minus(resampled.get(i));
				float span = (a.magnitude() + b.magnitude()) * 0.5f;
				if (span <= 0.000001f) continue;
				float turn = Mathf.abs(Mathf.atan2(a.x() * b.y() - a.y() * b.x(), Vec2.dot(a, b)));
				if (turn / span <= StraightCurvatureLimit) straight += span;
				else curved += span;
			}
		}
		float measured = straight + curved;
		float straightness = measured > 0f ? Mathf.clamp01(straight / measured) : 1f;
		float loopRatio = total > 0f ? Mathf.clamp01(loops / total) : 0f;
		return new float[] { straightness, loopRatio };
	}

	private static void resampleByStep(List<Vec2> points, List<Vec2> result) {
		result.clear();
		result.add(points.get(0));
		float carry = 0f;
		for (int i = 1; i < points.size(); i++) {
			Vec2 previous = points.get(i - 1), current = points.get(i);
			float segment = Vec2.distance(previous, current);
			if (segment <= 0.000001f) continue;
			float position = carry;
			while (position + ShapeResampleStep <= segment) {
				position += ShapeResampleStep;
				result.add(Vec2.lerpUnclamped(previous, current, position / segment));
			}
			carry = position - segment;
		}
		if (Vec2.distance(result.get(result.size() - 1), points.get(points.size() - 1)) > ShapeResampleStep * 0.5f)
			result.add(points.get(points.size() - 1));
	}
}
