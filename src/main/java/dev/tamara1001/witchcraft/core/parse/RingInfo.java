package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public class RingInfo {
	public boolean found;

	public boolean complete;

	public float completeness;
	public float roundness;
	public float neatness;
	public Vec2 center = Vec2.ZERO;
	public float radius;
	public final List<Stroke> strokes = new java.util.ArrayList<>();

	public static RingInfo notFound() { return new RingInfo(); }

	public boolean contains(Stroke stroke) { return strokes.contains(stroke); }
}
