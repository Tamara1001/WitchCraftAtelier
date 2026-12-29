package dev.tamara1001.witchcraft.core.compile;

import java.util.EnumSet;

import dev.tamara1001.witchcraft.core.math.Vec3;
import java.util.List;

public class SpellPlan {
	public PlanMode mode;

	public Vec3 aim = Vec3.ZERO;

	public float dispersion;

	public float circulation;

	public float budget;
	public HoldSpec hold;
	public IntakeSpec intake;

	public float focus = 1f;

	public boolean leak;

	public Footprint footprint = Footprint.ROUND;

	public SpraySpec spray;
	public float quality;

	public float crush, collection, billow, repetition, weave, directed;

	public float reform;

	public float cool, empower, entwine, target, gather, orb;
	public EnumSet<PlanPrimitive> primitives = EnumSet.noneOf(PlanPrimitive.class);
	public final List<String> notes = new java.util.ArrayList<>();

	public final List<SignReading> signs = new java.util.ArrayList<>();

	public static SpellPlan inert() { 
		var plan = new SpellPlan();
		plan.primitives.add(PlanPrimitive.BURST);
		return plan;
	 }

	public boolean hasAreaSigns() { return crush > 0f || reform > 0f || collection > 0f || billow > 0f || repetition > 0f ||
								   cool > 0f || empower > 0f || entwine > 0f || target > 0f || gather > 0f || orb > 0f; }

	public boolean has(PlanPrimitive primitive) { return primitives.contains(primitive); }
}
