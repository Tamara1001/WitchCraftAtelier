package dev.tamara1001.witchcraft.core.draw;

import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class StrokeCleaner {
	public static final float DefaultTolerance = 0.005f;
	public static final int DefaultSplineResolution = 3;

	public static DrawingSession cleanSession(DrawingSession rawSession, float tolerance, int splineResolution) {
		var cleaned = new DrawingSession();
		for (var raw : rawSession.strokes) {
			if (raw.points.size() < 3) {
				cleaned.addStroke(new Stroke(new java.util.ArrayList<>(raw.points)));
				continue;
			}

			List<Vec2> simplified = simplifyDouglasPeucker(raw.points, tolerance);
			cleaned.addStroke(new Stroke(smoothCatmullRom(simplified, splineResolution)));
		}
		return cleaned;
	}


	private static List<Vec2> simplifyDouglasPeucker(List<Vec2> points, float tolerance) {
		int first = 0;
		int last = points.size() - 1;

		while (last > first && points.get(first).minus(points.get(last)).sqrMagnitude() < 1e-10f) last--;
		if (last == first) return new java.util.ArrayList<>(List.of(points.get(first)));

		var keep = new java.util.ArrayList<Integer>(List.of(first, last));
		reduce(points, first, last, tolerance, keep);
		keep.sort(null);

		var result = new java.util.ArrayList<Vec2>(keep.size());
		for (int index : keep) result.add(points.get(index));
		return result;
	}

	private static void reduce(List<Vec2> points, int first, int last, float tolerance, List<Integer> keep) {
		float maxDistance = 0f;
		int farthest = -1;

		for (int i = first + 1; i < last; i++) {
			float distance = perpendicularDistance(points.get(first), points.get(last), points.get(i));
			if (distance > maxDistance) {
				maxDistance = distance;
				farthest = i;
			}
		}

		if (farthest < 0 || maxDistance <= tolerance) return;

		keep.add(farthest);
		reduce(points, first, farthest, tolerance, keep);
		reduce(points, farthest, last, tolerance, keep);
	}

	private static float perpendicularDistance(Vec2 a, Vec2 b, Vec2 p) {
		Vec2 ab = b.minus(a);
		float length = ab.magnitude();

		if (length < 1e-6f) return Vec2.distance(a, p);
		return Mathf.abs(ab.x() * (a.y() - p.y()) - ab.y() * (a.x() - p.x())) / length;
	}



	private static List<Vec2> smoothCatmullRom(List<Vec2> points, int resolution) {
		if (points.size() < 3 || resolution < 1) return points;

		var result = new java.util.ArrayList<Vec2>((points.size() - 1) * resolution + 1);
		result.add(points.get(0));
		for (int i = 0; i < points.size() - 1; i++) {
			Vec2 p0 = points.get(Mathf.max(i - 1, 0));
			Vec2 p1 = points.get(i);
			Vec2 p2 = points.get(i + 1);
			Vec2 p3 = points.get(Mathf.min(i + 2, points.size() - 1));

			for (int j = 1; j <= resolution; j++)
				result.add(catmullRom((float)j / resolution, p0, p1, p2, p3));
		}
		return result;
	}

	private static Vec2 catmullRom(float t, Vec2 p0, Vec2 p1, Vec2 p2, Vec2 p3) {
		Vec2 a = p1.times(2f);
		Vec2 b = p2.minus(p0);
		Vec2 c = p0.times(2f).minus(p1.times(5f)).plus(p2.times(4f)).minus(p3);
		Vec2 d = p0.negate().plus(p1.times(3f)).minus(p2.times(3f)).plus(p3);
		return a.plus(b.times(t)).plus(c.times(t * t)).plus(d.times(t * t * t)).times(0.5f);
	}

}
