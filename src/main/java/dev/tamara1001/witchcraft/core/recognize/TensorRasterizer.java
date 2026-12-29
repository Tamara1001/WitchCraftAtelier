package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;

public final class TensorRasterizer {
	public static final int Size = 96;
	public static final int PixelCount = Size * Size;
	public static final float Margin = 0.2f;
	public static final float StrokeWidth = 2f;
	private static final int RenderScale = 2;
	private static final int CanvasSize = Size * RenderScale;

	/** Inference runs on a worker thread, so each thread keeps its own scratch buffer. */
	private static final ThreadLocal<boolean[]> INK = ThreadLocal.withInitial(() -> new boolean[CanvasSize * CanvasSize]);

	public static float[] rasterize(DrawingSession session, float rotationDeg) {
		var tensor = new float[PixelCount];
		rasterize(session, rotationDeg, tensor, 0);
		return tensor;
	}

	public static void rasterize(DrawingSession session, float rotationDeg, float[] buffer, int offset) {
		boolean[] ink = INK.get();
		java.util.Arrays.fill(ink, false);

		Vec2[] raw = session.getBounds();
		if (raw != null) {
			Vec2 pivot = raw[0].plus(raw[1]).times(0.5f);
			float radians = rotationDeg * Mathf.Deg2Rad;
			float cos = Mathf.cos(radians), sin = Mathf.sin(radians);

			Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE), max = min.negate();
			for (var s : session.strokes)
				for (var p : s.points) {
					Vec2 r = rotate(p, pivot, cos, sin);
					min = Vec2.min(min, r);
					max = Vec2.max(max, r);
				}

			float marginPx = CanvasSize * Margin / 2f;
			float usable = CanvasSize - marginPx * 2f;

			float scale = Mathf.max(max.x() - min.x(), max.y() - min.y(), 1e-4f);
			float k = (usable - 1f) / scale;
			float halfWidth = StrokeWidth * RenderScale * 0.5f;
			float dotRadius = StrokeWidth * RenderScale;

			for (var s : session.strokes) {
				if (s.points.size() == 0) continue;
				Vec2 prev = project(rotate(s.points.get(0), pivot, cos, sin), min, max, marginPx, k);
				if (s.points.size() == 1) {
					stampSegment(ink, prev, prev, dotRadius);
					continue;
				}
				for (int i = 1; i < s.points.size(); i++) {
					Vec2 next = project(rotate(s.points.get(i), pivot, cos, sin), min, max, marginPx, k);
					stampSegment(ink, prev, next, halfWidth);
					prev = next;
				}
			}
		}

		final float samples = RenderScale * RenderScale;
		for (int y = 0; y < Size; y++) {
			for (int x = 0; x < Size; x++) {
				int hits = 0;
				for (int dy = 0; dy < RenderScale; dy++)
					for (int dx = 0; dx < RenderScale; dx++)
						if (ink[(y * RenderScale + dy) * CanvasSize + x * RenderScale + dx]) hits++;
				float pixel = hits / samples;
				buffer[offset + y * Size + x] = (pixel - 0.5f) / 0.5f;
			}
		}
	}

	private static Vec2 rotate(Vec2 p, Vec2 pivot, float cos, float sin) {
		Vec2 d = p.minus(pivot);
		return new Vec2(d.x() * cos - d.y() * sin, d.x() * sin + d.y() * cos).plus(pivot);
	}

	private static Vec2 project(Vec2 p, Vec2 min, Vec2 max, float marginPx, float k) {
		return new Vec2(marginPx + (p.x() - min.x()) * k, marginPx + (max.y() - p.y()) * k);
	}

	private static void stampSegment(boolean[] ink, Vec2 a, Vec2 b, float radius) {
		int minX = Mathf.max(0, Mathf.floorToInt(Mathf.min(a.x(), b.x()) - radius - 1f));
		int maxX = Mathf.min(CanvasSize - 1, Mathf.ceilToInt(Mathf.max(a.x(), b.x()) + radius + 1f));
		int minY = Mathf.max(0, Mathf.floorToInt(Mathf.min(a.y(), b.y()) - radius - 1f));
		int maxY = Mathf.min(CanvasSize - 1, Mathf.ceilToInt(Mathf.max(a.y(), b.y()) + radius + 1f));
		float radiusSq = radius * radius;

		Vec2 ab = b.minus(a);
		float lengthSq = ab.sqrMagnitude();
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {

				Vec2 p = new Vec2(x + 0.5f, y + 0.5f);
				float t = lengthSq > 1e-8f ? Mathf.clamp01(Vec2.dot(p.minus(a), ab) / lengthSq) : 0f;
				if (p.minus(a.plus(ab.times(t))).sqrMagnitude() <= radiusSq) ink[y * CanvasSize + x] = true;
			}
		}
	}
}
