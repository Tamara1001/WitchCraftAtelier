package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class RingDetector {

	public static final float FoundCompleteness = 0.52f;
	public static final float MinRoundness = 0.30f;
	public static final int BinCount = 96;
	public static final float BandHalfWidthRatio = 0.07f;
	public static final float JoinNearRatio = 0.45f;

	public static final float MinRadius = 0.06f;
	public static final int MinSeedPoints = 10;
	public static final float ClosedCoverage = 0.96f;
	public static final float NearlyClosedCoverage = 0.86f;
	public static final float ClosureGapRatio = 0.3f;

	public static RingInfo detect(DrawingSession session) {
		RingInfo best = RingInfo.notFound();
		float bestScore = 0f;

		for (var seed : session.strokes) {
			if (seed.points.size() < MinSeedPoints) continue;
			Circle circle = fitCircle(seed.points);
			if (circle == null || circle.radius() < MinRadius) continue;
			Vec2 center = circle.center();
			float radius = circle.radius();

			var ring = new RingInfo();
			ring.center = center;
			ring.radius = radius;
			ring.strokes.add(seed);
			for (var other : session.strokes) {
				if (other != seed && nearRatio(other, center, radius) >= JoinNearRatio)
					ring.strokes.add(other);
			}

			measure(ring);
			if (!ring.found || isGlyphCircle(ring, session)) continue;

			float score = ring.radius * ring.roundness * ring.completeness;
			if (score > bestScore) {
				bestScore = score;
				best = ring;
			}
		}

		return best;
	}

	private static void measure(RingInfo ring) {
		float r = ring.radius;
		float band = Mathf.max(r * BandHalfWidthRatio, 1e-4f);

		var bins = new boolean[BinCount];
		float inkLength = 0f, nearLength = 0f;
		float sumDev = 0f, sumDevSq = 0f;
		int pointCount = 0;
		Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE), max = min.negate();

		for (var stroke : ring.strokes) {
			for (int i = 0; i < stroke.points.size(); i++) {
				Vec2 p = stroke.points.get(i);
				float deviation = Vec2.distance(p, ring.center) / r - 1f;
				sumDev += deviation;
				sumDevSq += deviation * deviation;
				pointCount++;
				min = Vec2.min(min, p);
				max = Vec2.max(max, p);

				if (i == 0) continue;
				Vec2 a = stroke.points.get(i - 1);
				float segment = Vec2.distance(a, p);
				inkLength += segment;
				if (Mathf.abs(Vec2.distance(a.plus(p).times(0.5f), ring.center) - r) <= band) nearLength += segment;
				markBins(bins, ring.center, a, p);
			}
		}

		int covered = 0;
		for (boolean b : bins) if (b) covered++;
		float coverage = (float)covered / BinCount;

		float meanDev = sumDev / Mathf.max(1, pointCount);
		float residual = Mathf.sqrt(Mathf.max(0f, sumDevSq / Mathf.max(1, pointCount) - meanDev * meanDev));
		Vec2 size = max.minus(min);
		float aspect = Mathf.min(size.x(), size.y()) / Mathf.max(1e-6f, Mathf.max(size.x(), size.y()));
		ring.roundness = Mathf.clamp01((1f - residual * 3.1f) * 0.78f + aspect * 0.22f);

		ring.complete = coverage >= ClosedCoverage ||
						(coverage >= NearlyClosedCoverage && endpointGap(ring) <= r * ClosureGapRatio);
		ring.completeness = ring.complete ? 1f : coverage;
		ring.found = ring.completeness >= FoundCompleteness && ring.roundness >= MinRoundness;

		float circumference = 2f * Mathf.PI * r;
		float overdraw = Mathf.max(0f, inkLength / circumference - 1.08f);
		float nearInkRatio = inkLength > 0f ? nearLength / inkLength : 0f;
		float closureQuality = ring.complete ? ring.roundness : coverage;
		float lineSmoothness = Mathf.clamp01(nearInkRatio * 0.72f + (1f - residual) * 0.28f - overdraw * 0.12f);
		ring.neatness = Mathf.clamp01(ring.roundness * 0.42f + lineSmoothness * 0.36f + closureQuality * 0.22f);
	}

	public static final float GlyphBandHalfWidthRatio = 0.13f;
	public static final float GlyphMaxTailRatio = 0.24f;
	public static final float GlyphTailWithCrossingRatio = 0.12f;
	public static final float GlyphCrossInner = 0.85f;
	public static final float GlyphCrossOuter = 1.15f;
	public static final int GlyphMinCrossingStrokes = 2;

	public static boolean isGlyphCircle(RingInfo ring, DrawingSession session) {
		float band = ring.radius * GlyphBandHalfWidthRatio;
		float far = 0f;
		for (var stroke : ring.strokes) {
			for (int i = 1; i < stroke.points.size(); i++) {
				Vec2 a = stroke.points.get(i - 1), b = stroke.points.get(i);
				if (Mathf.abs(Vec2.distance(a.plus(b).times(0.5f), ring.center) - ring.radius) > band)
					far += Vec2.distance(a, b);
			}
		}
		float tailRatio = far / (2f * Mathf.PI * ring.radius);

		int crossing = 0;
		for (var stroke : session.strokes) {
			if (ring.contains(stroke)) continue;
			boolean inside = false, outside = false;
			for (var p : stroke.points) {
				float r = Vec2.distance(p, ring.center) / ring.radius;
				inside |= r <= GlyphCrossInner;
				outside |= r >= GlyphCrossOuter;
			}
			if (inside && outside) crossing++;
		}

		return tailRatio > GlyphMaxTailRatio ||
			   crossing >= GlyphMinCrossingStrokes ||
			   (crossing >= 1 && tailRatio > GlyphTailWithCrossingRatio);
	}

	private static void markBins(boolean[] bins, Vec2 center, Vec2 a, Vec2 b) {
		int from = angleBin(center, a);
		int to = angleBin(center, b);
		int forward = (to - from + BinCount) % BinCount;

		if (forward <= BinCount / 2)
			for (int k = 0; k <= forward; k++) bins[(from + k) % BinCount] = true;
		else
			for (int k = 0; k <= BinCount - forward; k++) bins[(to + k) % BinCount] = true;
	}

	private static int angleBin(Vec2 center, Vec2 p) {
		return Mathf.min(BinCount - 1, (int)(GeometryUtils.angleDeg(p.minus(center)) / 360f * BinCount));
	}

	private static float endpointGap(RingInfo ring) {

		var ends = new java.util.ArrayList<Vec2>();
		for (var s : ring.strokes) {
			if (s.points.size() < 2) continue;
			ends.add(s.points.get(0));
			ends.add(s.points.get(s.points.size() - 1));
		}
		if (ring.strokes.size() == 1 && ends.size() == 2) return Vec2.distance(ends.get(0), ends.get(1));

		float worst = 0f;
		for (int i = 0; i < ends.size(); i++) {
			float nearest = Float.MAX_VALUE;
			for (int j = 0; j < ends.size(); j++) {
				if (j == i || j == (i ^ 1)) continue;
				nearest = Mathf.min(nearest, Vec2.distance(ends.get(i), ends.get(j)));
			}
			if (nearest < Float.MAX_VALUE) worst = Mathf.max(worst, nearest);
		}
		return worst;
	}

	private static float nearRatio(Stroke stroke, Vec2 center, float radius) {
		if (stroke.points.size() == 0) return 0f;
		float band = Mathf.max(radius * BandHalfWidthRatio, 1e-4f);
		int near = 0;
		for (var p : stroke.points)
			if (Mathf.abs(Vec2.distance(p, center) - radius) <= band) near++;
		return (float)near / stroke.points.size();
	}

	public record Circle(Vec2 center, float radius) {}

	/** Least squares circle (Kasa fit), or null when the points do not define one. */
	public static Circle fitCircle(List<Vec2> points) {
		int n = points.size();
		if (n < 3) return null;

		Vec2 mean = Vec2.ZERO;
		for (var p : points) mean = mean.plus(p);
		mean = mean.div(n);

		double suu = 0, suv = 0, svv = 0, suuu = 0, svvv = 0, suvv = 0, svuu = 0;
		for (var p : points) {
			double u = p.x() - mean.x(), v = p.y() - mean.y();
			suu += u * u; suv += u * v; svv += v * v;
			suuu += u * u * u; svvv += v * v * v;
			suvv += u * v * v; svuu += v * u * u;
		}

		double det = suu * svv - suv * suv;
		if (Math.abs(det) < 1e-12) return null;

		double bu = 0.5 * (suuu + suvv);
		double bv = 0.5 * (svvv + svuu);
		double uc = (bu * svv - bv * suv) / det;
		double vc = (bv * suu - bu * suv) / det;

		float radius = (float)Math.sqrt(uc * uc + vc * vc + (suu + svv) / n);
		return radius > 0f && !Float.isNaN(radius) ? new Circle(mean.plus(new Vec2((float)uc, (float)vc)), radius) : null;
	}
}
