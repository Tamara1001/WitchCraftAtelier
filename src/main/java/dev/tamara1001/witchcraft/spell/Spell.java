package dev.tamara1001.witchcraft.spell;

import dev.tamara1001.witchcraft.canvas.CanvasFrame;
import dev.tamara1001.witchcraft.core.compile.PlanPrimitive;
import dev.tamara1001.witchcraft.core.compile.SpellIR;
import dev.tamara1001.witchcraft.core.compile.SpellPlan;
import dev.tamara1001.witchcraft.core.math.Mathf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * A compiled seal placed in the world: the numbers of {@link SpellIR} turned into blocks and ticks. The server uses
 * it for physics and the client for particles, so both agree on where the magic is without talking to each other.
 */
public record Spell(int canvas, long seed, Element element, Form form, Vec3 origin, Vec3 direction, Vec3 right, Vec3 up,
		float radius, float power, float reach, float speed, float spread, int duration, float quality,
		float weave, float crush, float billow, float gather, float repetition, float reform) {

	/** The shape the magic takes, picked from the plan. */
	public enum Form {
		/** No signs: a short uncontrolled puff. */
		BURST,
		/** Column: a straight jet. */
		JET,
		/** Dispersion: a wide low cone. */
		FAN,
		/** Convergence: thin, fast and far. */
		LANCE,
		/** Levitation: a sphere held in the air. */
		HOLD,
		/** Orb: a sphere that flies off and bursts. */
		ORB,
		/** Pull: brings its own element towards the seal. */
		PULL,
		/** Earth with columns on both sides: a rampart that rises across the way. */
		WALL,
		/** Signs that spin the flow: a twister that walks away from the seal. */
		VORTEX
	}

	/** Ring radius, in blocks, that casts a spell of regular strength. */
	private static final float REGULAR_RADIUS = 0.2f;

	public static Spell compile(int canvas, long seed, SpellIR ir, CanvasFrame frame, Vec3 ringCenter, float ringRadius) {
		SpellPlan plan = ir.plan;
		float size = Mathf.clamp(ringRadius / REGULAR_RADIUS, 0.45f, 3.2f);
		float neat = 0.55f + 0.45f * ir.quality;
		Element element = Element.ofSigil(ir.sigilId);
		Form form = form(plan, element);
		float power = Mathf.clamp((0.5f + ir.force) * (float) Math.pow(size, 0.8) * neat, 0.35f, 4f);
		float focus = switch (form) {
			case LANCE -> 1.8f;
			case JET -> 1.35f;
			case FAN -> 0.75f;
			case BURST -> 0.6f;
			default -> 1f;
		};
		float reach = Mathf.clamp((5f + 12f * ir.range) * focus * (float) Math.sqrt(size), 3f, 36f);
		float spread = switch (form) {
			case LANCE -> 0.03f;
			case JET -> 0.1f + 0.14f * ir.spread;
			case FAN -> 0.45f + 0.35f * ir.spread;
			default -> 0.22f + 0.25f * ir.spread;
		};
		Vec3 aim = frame.direction(plan.aim.x(), plan.aim.y(), plan.aim.z());
		if (aim.lengthSqr() < 1e-4) aim = frame.out();
		// A sign at one side pushes the magic that way; half of it is enough to steer and still reach what is in front.
		aim = aim.normalize().add(frame.out()).normalize();
		return new Spell(canvas, seed, element, form, ringCenter, aim, frame.right(), frame.up(),
			ringRadius, power, reach, 0.45f + 0.35f * power * focus, spread, Math.clamp((int) (ir.duration * 20f), 30, 200), ir.quality,
			Mathf.clamp01(plan.weave), Mathf.clamp01(plan.crush), Mathf.clamp01(plan.billow),
			Mathf.clamp01(Math.max(plan.collection, plan.gather)), Mathf.clamp01(plan.repetition), Mathf.clamp01(plan.reform));
	}

	private static Form form(SpellPlan plan, Element element) {
		boolean jet = plan.has(PlanPrimitive.JET), solid = element == Element.EARTH || element == Element.CRYSTAL;
		if (plan.orb > 0f || solid && jet && plan.has(PlanPrimitive.HOLD)) return Form.ORB;
		if (plan.has(PlanPrimitive.HOLD)) return Form.HOLD;
		if (plan.has(PlanPrimitive.INTAKE)) return Form.PULL;
		if (plan.has(PlanPrimitive.VORTEX) || plan.has(PlanPrimitive.WHIRLPOOL) || plan.weave > 0.2f && !solid) return Form.VORTEX;
		long columns = count(plan, "column"), dispersions = count(plan, "dispersion");
		if (plan.has(PlanPrimitive.LANCE) || columns > 2) return Form.LANCE;
		if (jet && columns > 1 && element == Element.EARTH) return Form.WALL;
		if (dispersions > 0 && dispersions >= columns) return Form.FAN;
		if (jet) return Form.JET;
		if (plan.has(PlanPrimitive.FAN) || plan.has(PlanPrimitive.SPRAY)) return Form.FAN;
		return Form.BURST;
	}

	private static long count(SpellPlan plan, String sign) { return plan.signs.stream().filter(s -> s.id.equals(sign)).count(); }

	public net.minecraft.world.phys.AABB canvasBox() { return net.minecraft.world.phys.AABB.ofSize(origin, 1, 1, 1); }

	/** How far the magic has got after {@code age} ticks. */
	public double front(float age) { return Math.min(reach, age * speed); }

	/** Centre of the held sphere, and where an orb starts. */
	public Vec3 orbCenter() { return origin.add(direction.scale(1.4 + orbRadius())); }

	public float orbRadius() { return 0.45f + 0.4f * power; }

	/** Ticks an orb takes to gather before it flies. */
	public static final int ORB_CHARGE = 14;

	/** Centre of a flying orb. */
	public Vec3 orbAt(float age) {
		float t = Math.max(0, age - ORB_CHARGE);
		double fall = element == Element.EARTH || element == Element.WATER ? 0.014 : 0.004;
		return orbCenter().add(direction.scale(t * (0.55 + 0.2 * power))).add(0, -fall * t * t, 0);
	}

	/** The flow seen from above, for what runs along the ground. A seal that points straight up or down goes the way its top does. */
	public Vec3 ground() {
		Vec3 flat = new Vec3(direction.x, 0, direction.z);
		if (flat.lengthSqr() < 0.04) flat = new Vec3(up.x, 0, up.z);
		return flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize();
	}

	/** Foot of the twister, without its height: that depends on the terrain. */
	public Vec3 vortexAt(float age) {
		Vec3 along = ground(), side = new Vec3(-along.z, 0, along.x);
		double far = 2.5 + Math.min(reach * 0.8, age * 0.13);
		return origin.add(along.scale(far)).add(side.scale(Math.sin(age * 0.06) * far * 0.16));
	}

	public float vortexHeight() { return 4f + 3f * power; }

	/** Radius of the twister at a height from 0 (foot) to 1 (top). */
	public float vortexRadius(float height) { return (0.5f + 0.5f * power) * (0.45f + 1.5f * height * height + 0.4f * height); }

	/** Any two directions across the flow. */
	public Vec3 side() {
		Vec3 s = direction.cross(up);
		return s.lengthSqr() < 1e-3 ? right : s.normalize();
	}

	public Vec3 lift() { return side().cross(direction).normalize(); }

	public void write(FriendlyByteBuf out) {
		out.writeVarInt(canvas);
		out.writeLong(seed);
		out.writeByte(element.ordinal());
		out.writeByte(form.ordinal());
		for (Vec3 v : new Vec3[] {origin, direction, right, up}) Vec3.STREAM_CODEC.encode(out, v);
		for (float f : new float[] {radius, power, reach, speed, spread, quality, weave, crush, billow, gather, repetition, reform}) out.writeFloat(f);
		out.writeVarInt(duration);
	}

	public static Spell read(FriendlyByteBuf in) {
		int canvas = in.readVarInt();
		long seed = in.readLong();
		Element element = Element.values()[in.readByte()];
		Form form = Form.values()[in.readByte()];
		Vec3[] v = new Vec3[4];
		for (int i = 0; i < 4; i++) v[i] = Vec3.STREAM_CODEC.decode(in);
		float[] f = new float[12];
		for (int i = 0; i < 12; i++) f[i] = in.readFloat();
		return new Spell(canvas, seed, element, form, v[0], v[1], v[2], v[3], f[0], f[1], f[2], f[3], f[4], in.readVarInt(),
			f[5], f[6], f[7], f[8], f[9], f[10], f[11]);
	}
}
