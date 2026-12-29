package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.math.Vec3;

public class SpellIR {

	public boolean valid;
	public boolean active;
	public boolean prepared;

	public String status;
	public String[] warnings;

	public ElementType element;
	public String sigilId;
	public float elementConfidence;

	public float primarySizeNorm;

	public float sizeRatio;
	public float strength;
	public float effectScale;

	public String primaryManifestation;
	public ManifestationStrength[] manifestations;

	public float force;
	public float spread;
	public float focus;
	public float range;

	public float gravity;
	public float duration;
	public float stability;
	public float quality;
	public float neatness;

	public Vec3 direction;
	public float xTiltDeg;
	public float yTiltDeg;
	public float directionCoherence;

	public float activatedAt;

	public SpellPlan plan;

	public float sealRadius;

	public float inkPower;

	public boolean waterproof;

	public float analysisBoost;
	public Vec2 analysisPivot = Vec2.ZERO;

	public static SpellIR invalid(String status, String[] warnings, float neatness) {
		SpellIR r = new SpellIR();
		r.valid = false;
		r.active = false;
		r.prepared = false;
		r.status = status;
		r.warnings = warnings;
		r.element = ElementType.NONE;
		r.sigilId = null;
		r.effectScale = 1f;
		r.inkPower = 1f;
		r.primaryManifestation = Manifestations.NONE;
		r.manifestations = new ManifestationStrength[0];
		r.gravity = 1f;
		r.neatness = neatness;
		r.direction = Vec3.FORWARD;
		r.activatedAt = -1f;
		r.plan = SpellPlan.inert();
		return r;
	}

	public static ElementType parseElement(String element) {
		if (element == null) return ElementType.NONE;
		switch (element) {
			case "fire": return ElementType.FIRE;
			case "water": return ElementType.WATER;
			case "wind": return ElementType.WIND;
			case "earth": return ElementType.EARTH;
			case "light": return ElementType.LIGHT;
			default: return ElementType.NONE;
		}
	}
}
