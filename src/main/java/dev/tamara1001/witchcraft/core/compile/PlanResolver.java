package dev.tamara1001.witchcraft.core.compile;

import java.util.EnumSet;

import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.math.Vec3;
import java.util.List;

public final class PlanResolver {
	private static final float MaxRadiusNorm = 1.2f;
	private static final float DeadBandDeg = 12f;
	private static final float Negligible = 1e-6f;

	public static final float CrushInvertedBelow = -1e-6f;

	private static final float RoundSqueeze = 1e-4f;

	public static final float FacingTrustFloor = 0.2f;
	private static final float PoseTrust = 0.92f;
	private static final float CanonicalTrust = 0.3f;

	private static final float HoldRestHeightPerLength = 0.9f;
	private static final float HoldLateralSlide = 0.35f;
	private static final float HoldFloor = 0.05f;

	private static final float LensPerLength = 0.6f;

	public static final float WeaveSwirl = 0.8f;

	private static final float SpinMinClash = 0.3f, SpinMinSwirl = 0.55f, SpinMinTwistShare = 0.35f;
	private static final float SpinClashGain = 6f, SpinDrawGain = 1.5f;

	private enum Family { COLUMN, LEVITATION, PULL, CONVERGENCE, POWER }

	private static Family familyOf(String manifestation) {
		switch (manifestation) {
			case Manifestations.COLUMN:
			case Manifestations.DISPERSION: return Family.COLUMN;
			case Manifestations.LEVITATION:

			case Manifestations.FLOAT: return Family.LEVITATION;
			case Manifestations.PULL: return Family.PULL;
			case Manifestations.CONVERGENCE: return Family.CONVERGENCE;
			default: return Family.POWER;
		}
	}

	public static List<SignReading> readSigns(GlyphAST ast) {
		var readings = new java.util.ArrayList<SignReading>();
		for (var sign : ast.signs) {
			String manifestation = sign.entry.semantic.manifestation;
			if ((manifestation == null || manifestation.isEmpty())) continue;

			var c = sign.candidate;
			float bearing = c.angleDeg;
			float inward = bearing + 180f;
			boolean fromPose = !Float.isNaN(sign.rotationDeg);

			float facingDeg = fromPose ? 90f + sign.rotationDeg : inward;

			float twist = poseMathDelta(inward, facingDeg);
			float snapped = Mathf.round(twist / 90f) * 90f;
			if (Mathf.abs(twist - snapped) < DeadBandDeg) facingDeg = inward + snapped;

			float drawing = 0.5f + 0.5f * Mathf.clamp01(sign.confidence * c.neatness);
			var r = new SignReading();
			r.id = sign.id();
			r.manifestation = manifestation;
			r.at = GeometryUtils.vectorFromAngleDeg(bearing).times(Mathf.clamp(c.radiusNorm, 0f, MaxRadiusNorm));
			r.length = c.lengthNorm * 2f * Mathf.PI;
			r.facing = GeometryUtils.vectorFromAngleDeg(facingDeg);
			r.facingTrust = Mathf.clamp01((fromPose ? PoseTrust : CanonicalTrust) * drawing);
			r.facingFromPose = fromPose;
			readings.add(r);
		}
		return readings;
	}

	public static float twistFromInwardDeg(SignReading s) {
		if (s.at.sqrMagnitude() < 1e-9f) return 0f;
		float inward = GeometryUtils.angleDeg(s.at.negate());
		return poseMathDelta(inward, GeometryUtils.angleDeg(s.facing));
	}

	private static float poseMathDelta(float fromDeg, float toDeg) {
		float d = GeometryUtils.normalizeAngleDeg(toDeg - fromDeg);
		return d > 180f ? d - 360f : d;
	}

	public static final class Aggregate {
		public float budget;
		public Vec2 lateral = Vec2.ZERO;
		public float convergence;
		public float circulation;
	}

	public static Aggregate fold(List<SignReading> signs) {
		var a = new Aggregate();
		for (var s : signs) {
			a.budget += s.length;
			if (s.facingTrust < FacingTrustFloor) continue;

			float radius = s.at.magnitude();
			Vec2 radial = radius > 1e-9f ? s.at.div(radius) : Vec2.ZERO;

			Vec2 tangential = new Vec2(-radial.y(), radial.x());
			float weight = Mathf.min(radius, 1f);

			a.lateral = a.lateral.plus(s.facing.times(s.length));
			a.convergence -= s.length * weight * Vec2.dot(s.facing, radial);
			a.circulation += s.length * weight * Vec2.dot(s.facing, tangential);
		}
		return a;
	}

	public static Footprint resolveFootprint(List<SignReading> columns) {
		float xx = 0f, xy = 0f, yy = 0f;
		for (var s : columns) {
			if (s.facingTrust < FacingTrustFloor) continue;
			xx += s.length * s.facing.x() * s.facing.x();
			xy += s.length * s.facing.x() * s.facing.y();
			yy += s.length * s.facing.y() * s.facing.y();
		}
		float total = xx + yy;
		if (total <= Negligible) return Footprint.ROUND;
		float squeeze = Mathf.sqrt((xx - yy) * (xx - yy) + 4f * xy * xy) / total;
		if (squeeze <= RoundSqueeze) return Footprint.ROUND;
		float angle = 0.5f * Mathf.atan2(2f * xy, xx - yy);
		var axis = new Vec2(Mathf.cos(angle), Mathf.sin(angle));
		if (axis.x() < -Negligible || (Mathf.abs(axis.x()) <= Negligible && axis.y() < 0f)) axis = axis.negate();
		Footprint r = new Footprint();
		r.squeeze = squeeze;
		r.axis = axis;
		return r;
	}

	public static SpraySpec resolveSpray(List<SignReading> columns) {
		var thrown = new java.util.ArrayList<SignReading>();
		float whole = 0f;
		for (var s : columns) {
			whole += s.length;
			if (s.manifestation.equals(Manifestations.DISPERSION)) thrown.add(s);
		}
		var own = fold(thrown);
		if (own.budget <= Negligible) return null;

		float turnedIn = own.convergence / own.budget;
		SpraySpec r = new SpraySpec();
		r.ink = own.budget;
		r.share = Mathf.min(1f, own.budget / whole);
		r.loft = Mathf.clamp01(0.5f + 0.5f * turnedIn);
		return r;
	}

	public static SpellPlan resolve(List<SignReading> signs, String sigilId, String element, float quality) {
		var columns = new java.util.ArrayList<SignReading>();
		var levitation = new java.util.ArrayList<SignReading>();
		var pulls = new java.util.ArrayList<SignReading>();
		float lensBudget = 0f, power = 0f;
		float weave = 0f;
		boolean leak = false;
		var unmodeled = new java.util.TreeSet<String>();

		for (var s : signs) {
			switch (familyOf(s.manifestation)) {
				case COLUMN:
					columns.add(s);
					leak |= s.manifestation.equals(Manifestations.DISPERSION);
					break;
				case LEVITATION: levitation.add(s); break;
				case PULL: pulls.add(s); break;
				case CONVERGENCE: lensBudget += s.length; break;
				default:
					power += s.length;
					if (s.manifestation.equals(Manifestations.WEAVE)) weave += s.length;
					else if (!isVerb(s.manifestation)) unmodeled.add(s.manifestation);
					break;
			}
		}

		var agg = fold(columns);
		var plan = new SpellPlan();
		plan.mode = modeOf(sigilId, element);
		plan.aim = new Vec3(agg.lateral.x(), agg.lateral.y(), Mathf.max(agg.convergence, 0f));
		plan.dispersion = Mathf.max(-agg.convergence, 0f);
		plan.circulation = agg.circulation + WeaveSwirl * weave;
		plan.budget = agg.budget + power;
		plan.hold = resolveHold(levitation);
		plan.intake = resolveIntake(pulls);
		plan.focus = 1f + LensPerLength * lensBudget;
		plan.leak = leak;
		plan.footprint = resolveFootprint(columns);
		plan.spray = resolveSpray(columns);
		plan.quality = quality;

		resolveVerbs(plan, signs);
		if (plan.reform > 0f) plan.notes.add("crush-inverted");
		if (spinUp(plan)) plan.notes.add("spun-column");
		if (levitation.size() > 0 && plan.hold == null)
			plan.notes.add(fold(levitation).convergence < -HoldFloor ? "levitation-inverted" : "levitation-inert");
		for (var s : signs)
			if (s.facingTrust < FacingTrustFloor) { plan.notes.add("facing-untrusted"); break; }
		if (leak) plan.notes.add("dispersion-leak");
		for (String m : unmodeled) plan.notes.add("unmodeled-" + m);

		plan.signs.addAll(signs);
		plan.primitives = primitives(plan);
		return plan;
	}

	private static boolean isVerb(String manifestation) {
		switch (manifestation) {
			case Manifestations.CRUSH: case Manifestations.COLLECTION: case Manifestations.BILLOWING: case Manifestations.REPETITION:
			case Manifestations.WEAVE: case Manifestations.DIRECTED: case Manifestations.COOL: case Manifestations.EMPOWER:
			case Manifestations.ENTWINE: case Manifestations.FOCUS: case Manifestations.GATHER: case Manifestations.ORB:
				return true;
			default: return false;
		}
	}

	public static void resolveVerbs(SpellPlan plan, List<SignReading> signs) {
		float crush = 0f, collection = 0f, billow = 0f, repetition = 0f, weave = 0f, directed = 0f;
		float cool = 0f, empower = 0f, entwine = 0f, target = 0f, gather = 0f, orb = 0f;
		List<SignReading> crushes = null;
		for (int i = 0; i < signs.size(); i++) {
			SignReading s = signs.get(i);
			switch (s.manifestation) {
				case Manifestations.CRUSH:
					crush += s.length;
					if (crushes == null) crushes = new java.util.ArrayList<>();
					crushes.add(s);
					break;
				case Manifestations.COLLECTION: collection += s.length; break;
				case Manifestations.BILLOWING: billow += s.length; break;
				case Manifestations.REPETITION: repetition += s.length; break;
				case Manifestations.WEAVE: weave += s.length; break;
				case Manifestations.DIRECTED: directed += s.length; break;
				case Manifestations.COOL: cool += s.length; break;
				case Manifestations.EMPOWER: empower += s.length; break;
				case Manifestations.ENTWINE: entwine += s.length; break;
				case Manifestations.FOCUS: target += s.length; break;
				case Manifestations.GATHER: gather += s.length; break;
				case Manifestations.ORB: orb += s.length; break;
			}
		}
		boolean inverted = crushes != null && fold(crushes).convergence < CrushInvertedBelow;
		plan.crush = inverted ? 0f : crush;
		plan.reform = inverted ? crush : 0f;
		plan.collection = collection; plan.billow = billow; plan.repetition = repetition; plan.weave = weave; plan.directed = directed;
		plan.cool = cool; plan.empower = empower; plan.entwine = entwine; plan.target = target; plan.gather = gather; plan.orb = orb;
	}

	private static PlanMode modeOf(String sigilId, String element) {
		if ("crystal".equals(sigilId) || "aeroform".equals(sigilId)) return PlanMode.CREATE;
		return "wind".equals(element) || "earth".equals(element) ? PlanMode.MANIPULATE : PlanMode.CREATE;
	}

	private static HoldSpec resolveHold(List<SignReading> levitation) {
		if (levitation.size() == 0) return null;
		var a = fold(levitation);
		float grip = Mathf.max(a.convergence, 0f);
		if (grip <= HoldFloor && Mathf.abs(a.circulation) <= HoldFloor) return null;
		float meanLength = a.budget / levitation.size();
		HoldSpec r = new HoldSpec();
		r.at = new Vec3(-a.lateral.x() * HoldLateralSlide, -a.lateral.y() * HoldLateralSlide, meanLength * HoldRestHeightPerLength);
		r.grip = grip;
		r.spin = a.circulation;
		r.budget = a.budget;
		return r;
	}

	private static IntakeSpec resolveIntake(List<SignReading> pulls) {
		if (pulls.size() == 0) return null;
		var a = fold(pulls);
		IntakeSpec r = new IntakeSpec();
		r.budget = a.budget;
		r.draw = a.convergence;
		r.swirl = a.circulation;
		r.lateral = a.lateral;
		return r;
	}

	private static boolean spinUp(SpellPlan plan) {
		var intake = plan.intake;
		if (intake == null || plan.aim.z() < SpinMinClash || intake.draw < 0f) return false;
		float slant = Mathf.sqrt(intake.draw * intake.draw + intake.swirl * intake.swirl);
		float twistShare = slant > Negligible ? Mathf.abs(intake.swirl) / slant : 0f;
		if (Mathf.abs(intake.swirl) < SpinMinSwirl || twistShare < SpinMinTwistShare) return false;
		if (Mathf.abs(plan.circulation) > Negligible && plan.circulation * intake.swirl < 0f) return false;

		float transfer = Mathf.sign(intake.swirl) *
						 (Mathf.abs(intake.swirl) + SpinClashGain * plan.aim.z() + SpinDrawGain * intake.draw);
		plan.aim = Vec3.ZERO;
		plan.circulation += transfer;
		plan.intake = null;
		return true;
	}

	public static final float MinPrimitiveShare = 0.2f;

	public static final float FlatAim = 0.2f;

	public static final float StraightPull = 0.3f;

	public static boolean standsUp(Vec3 aim) {
		float size = aim.magnitude();
		return size > Negligible && aim.z() >= FlatAim * size;
	}

	public static boolean isLance(SpellPlan plan, EnumSet<PlanPrimitive> primitives) { return primitives.contains(PlanPrimitive.JET) && plan.focus > 1f + Negligible && standsUp(plan.aim); }

	public static final float FaintestColumn = 0.02f;

	public static boolean standsColumn(SpellPlan plan, EnumSet<PlanPrimitive> primitives) {
		boolean drawn = 1f - (plan.spray != null ? plan.spray.share : 0f) > FaintestColumn;
		return drawn && primitives.contains(PlanPrimitive.JET) && standsUp(plan.aim) && !primitives.contains(PlanPrimitive.LANCE);
	}

	public static boolean isThunderhead(SpellPlan plan, EnumSet<PlanPrimitive> primitives) { return plan.billow > Negligible && standsColumn(plan, primitives); }

	public static boolean isWhirlpool(IntakeSpec intake) {
		if (intake == null || intake.draw < -Negligible) return false;
		float slant = Mathf.sqrt(intake.draw * intake.draw + intake.swirl * intake.swirl);
		return slant <= Negligible || Mathf.abs(intake.swirl) <= StraightPull * slant;
	}

	private static EnumSet<PlanPrimitive> primitives(SpellPlan plan) {

		boolean intakeOnly = plan.intake != null && plan.budget <= Negligible && plan.hold == null;
		var p = EnumSet.noneOf(PlanPrimitive.class);
		if (!intakeOnly) p.add(PlanPrimitive.BURST);
		float floor = Mathf.max(plan.budget * MinPrimitiveShare, Negligible);
		if (plan.aim.magnitude() > floor) p.add(PlanPrimitive.JET);
		if (plan.dispersion > floor) p.add(PlanPrimitive.FAN);
		if (Mathf.abs(plan.circulation) > floor) p.add(PlanPrimitive.VORTEX);
		if (plan.hold != null) p.add(PlanPrimitive.HOLD);
		if (plan.intake != null) p.add(PlanPrimitive.INTAKE);
		if (isLance(plan, p)) { p.add(PlanPrimitive.LANCE); plan.notes.add("lance"); }
		if (isWhirlpool(plan.intake)) { p.add(PlanPrimitive.WHIRLPOOL); plan.notes.add("whirlpool"); }
		if (plan.spray != null) { p.add(PlanPrimitive.SPRAY); plan.notes.add("spray"); }
		if (isThunderhead(plan, p)) { p.add(PlanPrimitive.THUNDERHEAD); plan.notes.add("thunderhead"); }
		if (intakeOnly) plan.notes.add("intake-only");
		return p;
	}
}
