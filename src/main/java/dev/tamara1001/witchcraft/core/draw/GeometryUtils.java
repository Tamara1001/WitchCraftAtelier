package dev.tamara1001.witchcraft.core.draw;

import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class GeometryUtils {
	public static float normalizeAngleDeg(float degrees) {
		float wrapped = degrees % 360f;
		return wrapped < 0f ? wrapped + 360f : wrapped;
	}

	public static float angleDeg(Vec2 direction) {
		return normalizeAngleDeg(Mathf.atan2(direction.y(), direction.x()) * Mathf.Rad2Deg);
	}

	public static float getAngleDegrees(Vec2 from, Vec2 to) {
		return angleDeg(to.minus(from));
	}

	public static Vec2 vectorFromAngleDeg(float degrees) {
		float radians = degrees * Mathf.Deg2Rad;
		return new Vec2(Mathf.cos(radians), Mathf.sin(radians));
	}

	public static Vec2 rotatePointAroundPivot(Vec2 point, Vec2 pivot, float angleDegrees) {
		float radians = angleDegrees * Mathf.Deg2Rad;
		float cos = Mathf.cos(radians);
		float sin = Mathf.sin(radians);
		Vec2 d = point.minus(pivot);
		return new Vec2(d.x() * cos - d.y() * sin, d.x() * sin + d.y() * cos).plus(pivot);
	}

	/** {min, max}, or null when there are no points. */
	public static Vec2[] getBounds(List<Stroke> strokes) {
		Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE);
		Vec2 max = new Vec2(-Float.MAX_VALUE, -Float.MAX_VALUE);
		boolean hasPoints = false;

		for (var stroke : strokes) {
			for (var p : stroke.points) {
				min = Vec2.min(min, p);
				max = Vec2.max(max, p);
				hasPoints = true;
			}
		}

		return hasPoints ? new Vec2[] { min, max } : null;
	}

	public static Vec2 getSessionCenter(DrawingSession session) {
		Vec2[] b = session.getBounds();
		return b != null ? b[0].plus(b[1]).times(0.5f) : Vec2.ZERO;
	}

	public static float strokeLength(Stroke stroke) {
		float length = 0f;
		for (int i = 1; i < stroke.points.size(); i++)
			length += Vec2.distance(stroke.points.get(i - 1), stroke.points.get(i));
		return length;
	}

	public static Vec2 centroid(List<Stroke> strokes) {
		Vec2 sum = Vec2.ZERO;
		int count = 0;
		for (var stroke : strokes) {
			for (var p : stroke.points) {
				sum = sum.plus(p);
				count++;
			}
		}
		return count > 0 ? sum.div(count) : Vec2.ZERO;
	}

	public static float dominantAxisOrientationDeg(List<Stroke> strokes) {
		Vec2 center = centroid(strokes);
		float xx = 0f, xy = 0f, yy = 0f;
		int count = 0;
		for (var stroke : strokes) {
			for (var p : stroke.points) {
				Vec2 d = p.minus(center);
				xx += d.x() * d.x();
				xy += d.x() * d.y();
				yy += d.y() * d.y();
				count++;
			}
		}
		if (count < 2) return 0f;
		return normalizeAngleDeg(0.5f * Mathf.atan2(2f * xy, xx - yy) * Mathf.Rad2Deg);
	}

	public static float directedStrokeAngleDeg(List<Stroke> strokes) {
		Stroke first = null, last = null;
		for (var s : strokes) {
			if (s.points.size() < 2) continue;
			if (first == null) first = s;
			last = s;
		}
		if (first == null) return 0f;
		return angleDeg(last.points.get(last.points.size() - 1).minus(first.points.get(0)));
	}
}
