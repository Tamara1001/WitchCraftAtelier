package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.parse.RingLayer;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;
import java.util.List;

public final class SemanticRules {
	private static final float InwardDirectionOffsetDeg = 180f;

	private static final class Shape {
		public static final float ForceImbalanceOffset = 0.08f, ForceImbalanceScale = 0.34f, ForceMax = 0.18f;
		public static final float FocusElongationOffset = 0.12f, FocusElongationScale = 0.2f, FocusMax = 0.12f;
		public static final float DirectionAxisOffset = 0.1f, DirectionAxisScale = 0.95f, DirectionMax = 0.58f;
	}

	private static final class Influence {
		public static final float SizeBase = 0.68f, SizeScale = 2.4f, SizeMin = 0.45f, SizeMax = 1.25f;
		public static final float LengthBase = 0.72f, LengthScale = 1.8f, LengthMin = 0.45f, LengthMax = 1.22f;
		public static final float LayerOuter = 1f, LayerMiddle = 0.88f, LayerOther = 0.62f;
		public static final float DistanceBase = 0.76f, DistanceScale = 0.34f, DistanceMin = 0.58f, DistanceMax = 1.14f;
		public static final float FeatureBoostBase = 1f, FeatureBoostMin = 0.35f, FeatureBoostMax = 1.85f;
		public static final float MinimumDirectionMagnitude = 0.001f;
	}

	private static final class Convergence {
		public static final float PointScale = 0.42f, PointLimit = 0.5f;
		public static final float RadiusBase = 0.3f, RadiusStrengthScale = 0.16f, RadiusSizeScale = 0.42f;
		public static final float RadiusInnerBiasScale = 0.04f, RadiusMin = 0.06f, RadiusMax = 0.3f;
		public static final float RigidityBase = 0.58f, RigiditySizeScale = 2.1f, RigidityRadiusScale = 0.18f;
	}

	public static float signInfluence(GlyphRecognition sign) {
		SymbolCandidate c = sign.candidate;
		float size = Mathf.clamp(Influence.SizeBase + c.sizeNorm * Influence.SizeScale, Influence.SizeMin, Influence.SizeMax);
		float length = Mathf.clamp(Influence.LengthBase + c.lengthNorm * Influence.LengthScale, Influence.LengthMin, Influence.LengthMax);
		float layer = c.layer == RingLayer.OUTER ? Influence.LayerOuter
			: c.layer == RingLayer.MIDDLE ? Influence.LayerMiddle
			: Influence.LayerOther;
		float distance = Mathf.clamp(Influence.DistanceBase + c.radiusNorm * Influence.DistanceScale, Influence.DistanceMin, Influence.DistanceMax);
		return Mathf.clamp01(sign.confidence * c.neatness * size * length * layer * distance);
	}

	private static String manifestationId(GlyphRecognition sign) {
		return sign.entry.semantic.manifestation == null || sign.entry.semantic.manifestation.isEmpty() ? sign.id() : sign.entry.semantic.manifestation;
	}

	private static Vec2 signDirection(GlyphRecognition sign) {
		switch (sign.entry.semantic.directionMode) {
			case "orientation": return GeometryUtils.vectorFromAngleDeg(sign.candidate.directedOrientationDeg);
			case "inward": return GeometryUtils.vectorFromAngleDeg(sign.candidate.angleDeg + InwardDirectionOffsetDeg);
			default: return GeometryUtils.vectorFromAngleDeg(sign.candidate.angleDeg);
		}
	}

	private static SemanticDeltas shapeDeltas(GlyphRecognition sign) {
		SymbolCandidate c = sign.candidate;
		SemanticDeltas r = new SemanticDeltas();
		r.force = Mathf.clamp((c.strokeLengthImbalance - Shape.ForceImbalanceOffset) * Shape.ForceImbalanceScale, 0f, Shape.ForceMax);
		r.focus = Mathf.clamp((c.elongationNorm - Shape.FocusElongationOffset) * Shape.FocusElongationScale, 0f, Shape.FocusMax);
		return r;
	}

	private static float signDirectionWeight(GlyphRecognition sign) {
		float directionWeight = Mathf.clamp(
			(sign.candidate.axisDominance - Shape.DirectionAxisOffset) * Shape.DirectionAxisScale, 0f, Shape.DirectionMax);
		return signInfluence(sign) * Mathf.clamp(Influence.FeatureBoostBase + directionWeight, Influence.FeatureBoostMin, Influence.FeatureBoostMax);
	}

	private record Influenced(GlyphRecognition sign, float influence) {}

	/** Adds up signs by what they do, strongest first. A bare sigil is an aura. */
	public static ManifestationStrength[] aggregateManifestations(List<GlyphRecognition> signs) {
		if (signs.isEmpty()) {
			var aura = new ManifestationStrength();
			aura.id = Manifestations.AURA;
			aura.strength = 1f;
			return new ManifestationStrength[] { aura };
		}

		var groups = new java.util.LinkedHashMap<String, List<Influenced>>();
		for (var sign : signs)
			groups.computeIfAbsent(manifestationId(sign), k -> new java.util.ArrayList<>())
				.add(new Influenced(sign, signInfluence(sign)));

		var result = new java.util.ArrayList<ManifestationStrength>();
		for (var group : groups.entrySet()) {
			float total = 0f;
			for (var entry : group.getValue()) total += entry.influence();
			var m = new ManifestationStrength();
			m.id = group.getKey();
			m.influence = total;
			m.strength = Mathf.clamp01(total);
			if (m.id.equals(Manifestations.CONVERGENCE)) applyConvergenceProfile(m, group.getValue());
			result.add(m);
		}
		result.sort((a, b) -> Float.compare(b.influence, a.influence));
		return result.toArray(ManifestationStrength[]::new);
	}

	private static void applyConvergenceProfile(ManifestationStrength m, List<Influenced> signs) {
		float totalInfluence = 0f;
		for (var s : signs) totalInfluence += s.influence();
		if (totalInfluence <= 0f) {
			m.radius = Convergence.RadiusMax;
			return;
		}

		Vec2 weighted = Vec2.ZERO;
		float placementWeight = 0f, size = 0f, radius = 0f;
		for (var entry : signs) {
			GlyphRecognition sign = entry.sign();
			float influence = entry.influence();
			float radial = Mathf.clamp01(sign.candidate.radiusNorm);
			float w = influence * (0.7f + radial * 0.45f);
			weighted = weighted.plus(GeometryUtils.vectorFromAngleDeg(sign.candidate.angleDeg).times(radial * w));
			placementWeight += w;
			size += sign.candidate.sizeNorm * influence;
			radius += radial * influence;
		}

		float averageSize = size / totalInfluence;
		float averageRadius = radius / totalInfluence;
		Vec2 point = placementWeight > 0f ? weighted.div(placementWeight).times(Convergence.PointScale) : Vec2.ZERO;
		m.point = new Vec2(
			Mathf.clamp(point.x(), -Convergence.PointLimit, Convergence.PointLimit),
			Mathf.clamp(point.y(), -Convergence.PointLimit, Convergence.PointLimit));
		m.radius = Mathf.clamp(
			Convergence.RadiusBase - m.strength * Convergence.RadiusStrengthScale -
			averageSize * Convergence.RadiusSizeScale + (1f - averageRadius) * Convergence.RadiusInnerBiasScale,
			Convergence.RadiusMin, Convergence.RadiusMax);
		m.rigidity = Mathf.clamp01(m.strength * (Convergence.RigidityBase +
			averageSize * Convergence.RigiditySizeScale + averageRadius * Convergence.RigidityRadiusScale));
	}

	/** Unit direction, or zero when the signs cancel out, and how much they agree. */
	public record Heading(Vec2 direction, float strength) {}

	public static Heading combineSignDirection(List<GlyphRecognition> signs) {
		Vec2 sum = Vec2.ZERO;
		float weight = 0f;
		for (var sign : signs) {
			float w = signDirectionWeight(sign);
			sum = sum.plus(signDirection(sign).times(w));
			weight += w;
		}

		float magnitude = sum.magnitude();
		if (magnitude < Influence.MinimumDirectionMagnitude) {
			return new Heading(Vec2.ZERO, 0f);
		}
		float strength = Mathf.clamp01(magnitude / Mathf.max(Influence.MinimumDirectionMagnitude, weight));
		return new Heading(sum.div(magnitude), strength);
	}

	public static SemanticDeltas aggregateSemanticDeltas(List<GlyphRecognition> signs) {
		var total = new SemanticDeltas();
		for (var sign : signs) {
			float influence = signInfluence(sign);
			var semantic = sign.entry.semantic;
			var shape = shapeDeltas(sign);
			total.force += (semantic.force + shape.force) * influence;
			total.focus += (semantic.focus + shape.focus) * influence;
			total.spread += (semantic.spread + shape.spread) * influence;
			total.range += (semantic.range + shape.range) * influence;
			total.lifetimeBias += (semantic.lifetimeBias + shape.lifetimeBias) * influence;
		}
		return total;
	}
}
