package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.math.Vec3;

public final class SpellCompiler {
	public static final float MinimumPrimarySigilConfidence = 0.62f;
	public static final float PrimarySigilAmbiguityGap = 0.05f;

	private static final float FocusBase = 0.46f, FocusQuality = 0.2f;
	private static final float SpreadBase = 0.32f, SpreadInverseFocus = 0.28f;
	private static final float ForceBase = 0.34f, ForceSignPower = 0.34f, ForceQuality = 0.18f;
	private static final float RangeBase = 0.42f, RangeSignPower = 0.18f;
	private static final float DurationMinSeconds = 0.65f, DurationMaxSeconds = 8.5f, DurationSecondsScale = 6.4f;
	private static final float DurationQualityWeight = 0.35f, DurationNeatnessWeight = 0.65f, DurationCurve = 1.45f;

	private static final float LevitationGravityScale = 0.42f;

	private static final float DefaultReferenceSizeNorm = 0.3f;
	private static final float NeutralScale = 1.91f, SizeRatioInfluence = 0.63f, StrengthFullSizeRatio = 2f;
	private static final float MinScale = 1f, MaxScale = 2.35f;

	public static SpellIR compile(GlyphAST ast, float time) {
		String[] warnings = ast.warnings.toArray(String[]::new);
		float neatness = ast.metrics.neatness;

		if (!ast.ring.found) return SpellIR.invalid("status.witchcraft.no_ring", warnings, neatness);
		if (ast.extraSigils.size() > 0) return SpellIR.invalid("status.witchcraft.many_sigils", warnings, neatness);

		var primary = ast.primarySigil;
		if (primary == null) return SpellIR.invalid("status.witchcraft.invalid", warnings, neatness);
		if (primary.confidence < MinimumPrimarySigilConfidence)
			return SpellIR.invalid("status.witchcraft.invalid", with(warnings, GlyphWarnings.PrimarySigilConfidenceLow), neatness);
		if (primary.confidence - primary.sameKindAlternateConfidence < PrimarySigilAmbiguityGap)
			return SpellIR.invalid("status.witchcraft.ambiguous", with(warnings, GlyphWarnings.PrimarySigilAmbiguous), neatness);
		if (primary.entry.element == null || primary.entry.element.isEmpty())
			return SpellIR.invalid("status.witchcraft.unsupported", with(warnings, GlyphWarnings.PrimaryElementMissing), neatness);

		ElementType element = SpellIR.parseElement(primary.entry.element);
		if (element == ElementType.NONE)
			return SpellIR.invalid("status.witchcraft.unsupported", with(warnings, GlyphWarnings.PrimaryElementUnsupported), neatness);

		var signs = ast.signs;
		float quality = SpellQuality.quality(ast);
		float stability = SpellQuality.stability(ast);
		if (neatness <= 0f) neatness = quality;

		var manifestations = SemanticRules.aggregateManifestations(signs);
		var deltas = SemanticRules.aggregateSemanticDeltas(signs);
		var heading = SemanticRules.combineSignDirection(signs);

		float signPower = 0f;
		for (var s : signs) signPower += SemanticRules.signInfluence(s);

		var semantic = primary.entry.semantic;
		float referenceSize = primary.entry.referenceSizeNorm > 0f ? primary.entry.referenceSizeNorm : DefaultReferenceSizeNorm;
		float sizeRatio = primary.candidate.sizeNorm / Mathf.max(referenceSize, 1e-6f);
		float strength = Mathf.clamp01(sizeRatio / StrengthFullSizeRatio);
		float effectScale = Mathf.clamp(NeutralScale + (sizeRatio - 1f) * SizeRatioInfluence, MinScale, MaxScale);

		float focus = Mathf.clamp01(FocusBase + semantic.focus + deltas.focus + quality * FocusQuality);
		float spread = Mathf.clamp01(SpreadBase + semantic.spread + deltas.spread + (1f - focus) * SpreadInverseFocus);
		float force = Mathf.clamp01(ForceBase + semantic.force + signPower * ForceSignPower + deltas.force + quality * ForceQuality);
		float range = Mathf.clamp01(RangeBase + semantic.range + deltas.range + signPower * RangeSignPower);

		float durationScore = Mathf.clamp01(
			quality * DurationQualityWeight + neatness * DurationNeatnessWeight + semantic.lifetimeBias + deltas.lifetimeBias);
		float duration = Mathf.clamp(
			DurationMinSeconds + Mathf.pow(durationScore, DurationCurve) * DurationSecondsScale,
			DurationMinSeconds, DurationMaxSeconds);

		float levitation = 0f;
		for (var m : manifestations) if (m.id.equals(Manifestations.LEVITATION) || m.id.equals(Manifestations.FLOAT)) levitation += m.influence;
		float gravity = Mathf.clamp01(1f - levitation * LevitationGravityScale);

		var aim = SpellDirection.fromSurface(heading.direction(), force);

		boolean active = ast.ring.complete;
		SpellPlan plan = PlanResolver.resolve(PlanResolver.readSigns(ast), primary.id(), primary.entry.element, quality);
		SpellIR r = new SpellIR();
		r.valid = true;
		r.active = active;
		r.prepared = !active;
		r.status = active ? "status.witchcraft.active" : "status.witchcraft.prepared";
		r.warnings = warnings;
		r.element = element;
		r.sigilId = primary.id();
		r.elementConfidence = primary.confidence;
		r.primarySizeNorm = primary.candidate.sizeNorm;
		r.sizeRatio = sizeRatio;
		r.strength = strength;
		r.effectScale = effectScale;
		r.inkPower = 1f;
		r.primaryManifestation = manifestations[0].id;
		r.manifestations = manifestations;
		r.force = force;
		r.spread = spread;
		r.focus = focus;
		r.range = range;
		r.gravity = gravity;
		r.duration = duration;
		r.stability = stability;
		r.quality = quality;
		r.neatness = neatness;
		r.direction = aim.direction();
		r.xTiltDeg = aim.xTiltDeg();
		r.yTiltDeg = aim.yTiltDeg();
		r.directionCoherence = heading.strength();
		r.activatedAt = active ? time : -1f;
		r.plan = plan;
		return r;
	}

	private static String[] with(String[] warnings, String extra) {
		if (java.util.List.of(warnings).contains(extra)) return warnings;
		var result = java.util.Arrays.copyOf(warnings, warnings.length + 1);
		result[warnings.length] = extra;
		return result;
	}
}
