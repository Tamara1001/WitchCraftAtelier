package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;

public class SymbolCandidate {
	public final DrawingSession strokes;
	public Vec2 center;

	public float radiusNorm;

	public float angleDeg;
	public RingLayer layer;
	public boolean nearBoundary;

	public float sizeNorm;

	public float lengthNorm;
	public float orientationDeg;
	public float directedOrientationDeg;
	public float neatness;
	public float elongationNorm;
	public float strokeLengthImbalance;
	public float axisDominance;

	public SymbolCandidate(DrawingSession strokes) {
		this.strokes = strokes;
	}

	public static SymbolCandidate build(DrawingSession strokes, Vec2 ringCenter, float ringRadius) {
		var c = new SymbolCandidate(strokes);
		Vec2[] bounds = strokes.getBounds();
		Vec2 min = bounds[0], max = bounds[1];
		Vec2 size = max.minus(min);
		c.center = min.plus(max).times(0.5f);

		float safeRadius = Mathf.max(ringRadius, 1e-6f);
		Vec2 offset = c.center.minus(ringCenter);
		c.radiusNorm = offset.magnitude() / safeRadius;
		c.angleDeg = GeometryUtils.angleDeg(offset);
		c.layer = RingLayers.fromRadius(c.radiusNorm);
		c.nearBoundary = RingLayers.isNearBoundary(c.radiusNorm);

		var lengths = new java.util.ArrayList<Float>(strokes.strokes.size());
		float totalLength = 0f;
		for (var s : strokes.strokes) {
			float l = GeometryUtils.strokeLength(s);
			lengths.add(l);
			totalLength += l;
		}
		lengths.sort((a, b) -> b.compareTo(a));

		float largest = Mathf.max(size.x(), size.y());
		c.sizeNorm = largest / (2f * safeRadius);
		c.lengthNorm = totalLength / (2f * Mathf.PI * safeRadius);
		c.orientationDeg = GeometryUtils.dominantAxisOrientationDeg(strokes.strokes);
		c.directedOrientationDeg = GeometryUtils.directedStrokeAngleDeg(strokes.strokes);

		float compactPerimeter = Mathf.max(1e-6f, (size.x() + size.y()) * 2f);
		float overdraw = Mathf.clamp01(totalLength / compactPerimeter - 0.72f);
		c.neatness = Mathf.clamp01(0.92f - overdraw * 0.28f - Mathf.max(0, strokes.strokes.size() - 4) * 0.035f);

		float shortest = Mathf.max(1e-6f, Mathf.min(size.x(), size.y()));
		c.elongationNorm = Mathf.clamp01((largest / shortest - 1f) / 3f);
		c.strokeLengthImbalance = lengths.size() > 1
			? (lengths.get(0) - lengths.get(1)) / Mathf.max(1e-6f, totalLength)
			: 0f;
		c.axisDominance = Mathf.clamp01(c.strokeLengthImbalance * 1.35f + c.elongationNorm * 0.35f);
		return c;
	}
}
