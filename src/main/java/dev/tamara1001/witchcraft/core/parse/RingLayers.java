package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.math.Mathf;

public final class RingLayers {
	public static final float CenterMax = 0.32f;
	public static final float MiddleMax = 0.66f;
	public static final float OuterMax = 0.94f;
	public static final float BoundaryMax = 1.06f;
	public static final float BoundaryTolerance = 0.055f;

	public static RingLayer fromRadius(float radiusNorm) {
		return radiusNorm <= CenterMax ? RingLayer.CENTER
			: radiusNorm <= MiddleMax ? RingLayer.MIDDLE
			: radiusNorm <= OuterMax ? RingLayer.OUTER
			: radiusNorm <= BoundaryMax ? RingLayer.RING_BOUNDARY
			: RingLayer.OUTSIDE;
	}

	public static boolean isNearBoundary(float radiusNorm) {
		float nearest = Mathf.min(
			Mathf.abs(radiusNorm - CenterMax),
			Mathf.min(Mathf.abs(radiusNorm - MiddleMax), Mathf.abs(radiusNorm - OuterMax)));
		return Mathf.clamp01(nearest / BoundaryTolerance) < 0.55f;
	}
}
