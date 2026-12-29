package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class ShapeMatcher {

	public static final int PointCloudSize = 128;
	public static final float PointDistanceNormalizer = 0.42f;
	public static final int InkMapSize = 40;
	public static final int InkRadius = 1;
	public static final float ChamferDistanceNormalizer = 0.2f;
	public static final float ExplainedDistance = 2.6f / InkMapSize;
	public static final float SoftDistance = 2.2f / InkMapSize;

	private static final float PointCloudWeight = 0.55f;
	private static final float ChamferWeight = 0.45f;

	public static final float[] FullRotations = { 0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f };

	public static MatchShape prepare(List<List<Vec2>> strokes, float rotationDeg) {
		Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE), max = new Vec2(-Float.MAX_VALUE, -Float.MAX_VALUE);
		for (int s = 0; s < strokes.size(); s++)
			for (int i = 0; i < strokes.get(s).size(); i++) {
				min = Vec2.min(min, strokes.get(s).get(i));
				max = Vec2.max(max, strokes.get(s).get(i));
			}

		float scale = Mathf.max(max.x() - min.x(), max.y() - min.y(), 0.0001f);
		Vec2 center = min.plus(max).times(0.5f);
		Vec2 half = new Vec2(0.5f, 0.5f);

		var normalized = new java.util.ArrayList<Vec2[]>(strokes.size());
		for (int s = 0; s < strokes.size(); s++) {
			var source = strokes.get(s);
			if (source.size() == 0) continue;
			var points = new Vec2[source.size()];
			for (int i = 0; i < source.size(); i++) {
				Vec2 p = source.get(i).minus(center).div(scale).plus(half);
				points[i] = rotationDeg == 0f ? p : GeometryUtils.rotatePointAroundPivot(p, half, rotationDeg);
			}
			normalized.add(points);
		}

		return rasterize(normalized);
	}

	public static ShapeMatch score(MatchShape[] rotated, float[] rotations, MatchShape example) {
		return score(rotated, rotations, example, false);
	}

	public static ShapeMatch score(MatchShape[] rotated, float[] rotations, MatchShape example, boolean chamferLeadsRotation) {
		var best = new ShapeMatch();
		best.chamfer = worstChamfer();
		if (example.inkPixels.length == 0) return best;

		int from = 0, to = rotations.length;
		var chamfers = new ChamferScore[rotations.length];
		for (int r = 0; r < rotations.length; r++) chamfers[r] = chamfer(rotated[r], example);
		if (chamferLeadsRotation) {
			int leader = 0;
			for (int r = 1; r < rotations.length; r++)
				if (chamfers[r].score > chamfers[leader].score) leader = r;
			from = leader;
			to = leader + 1;
		}

		for (int r = from; r < to; r++) {

			if (PointCloudWeight + ChamferWeight * chamfers[r].score <= best.confidence) continue;
			float pScore = Mathf.clamp01(1f - pointCloudDistance(rotated[r].pointCloud(), example.pointCloud()));
			float direct = Mathf.clamp01(pScore * PointCloudWeight + chamfers[r].score * ChamferWeight);
			if (direct <= best.confidence) continue;
			best = new ShapeMatch();
			best.available = true;
			best.confidence = direct;
			best.pScore = pScore;
			best.rotationDeg = rotations[r];
			best.chamfer = chamfers[r];
		}
		return best;
	}

	public static float pointCloudDistance(Vec2[] a, Vec2[] b) {
		if (a.length == 0 || b.length == 0) return 1f;
		float raw = (greedy(a, b) + greedy(b, a)) * 0.5f;
		return Mathf.clamp01(raw / PointDistanceNormalizer);
	}

	private static float greedy(Vec2[] a, Vec2[] b) {
		boolean[] used = SCRATCH.get().used;
		java.util.Arrays.fill(used, 0, b.length, false);
		float total = 0f;
		for (int p = 0; p < a.length; p++) {
			int bestIndex = -1;
			float bestSquared = Float.MAX_VALUE;
			Vec2 point = a[p];
			for (int i = 0; i < b.length; i++) {
				if (used[i]) continue;
				float dx = point.x() - b[i].x(), dy = point.y() - b[i].y();
				float squared = dx * dx + dy * dy;
				if (squared < bestSquared) {
					bestSquared = squared;
					bestIndex = i;
				}
			}
			if (bestIndex < 0) continue;
			used[bestIndex] = true;
			total += Mathf.sqrt(bestSquared);
		}
		return total / Mathf.max(1, Mathf.min(a.length, b.length));
	}

	static Vec2[] sampleCloud(List<Vec2[]> strokes) {
		int n = strokes.size();
		if (n == 0) return new Vec2[0];

		var lengths = new float[n];
		float total = 0f;
		for (int s = 0; s < n; s++) {
			lengths[s] = length(strokes.get(s));
			total += lengths[s];
		}

		var counts = new int[n];
		for (int s = 0; s < n; s++) counts[s] = 1;
		int remaining = Mathf.max(0, PointCloudSize - n);
		if (remaining > 0) {
			var fractions = new float[n];
			var order = new Integer[n];
			int sum = 0;
			for (int s = 0; s < n; s++) {
				float share = total > 0.0001f ? lengths[s] / total * remaining : (float)remaining / n;
				counts[s] += Mathf.floorToInt(share);
				fractions[s] = share - Mathf.floor(share);
				order[s] = s;
				sum += counts[s];
			}
			remaining = PointCloudSize - sum;
			java.util.Arrays.sort(order, (x, y) -> fractions[y] != fractions[x] ? Float.compare(fractions[y], fractions[x]) : x.compareTo(y));
			for (int k = 0; k < n && remaining > 0; k++, remaining--) counts[order[k]]++;
		}

		int size = 0;
		for (int s = 0; s < n; s++) size += counts[s];
		var cloud = new Vec2[size];
		int write = 0;
		for (int s = 0; s < n; s++) write = resample(strokes.get(s), counts[s], cloud, write);
		return cloud;
	}

	private static float length(Vec2[] points) {
		float length = 0f;
		for (int i = 1; i < points.length; i++) length += Vec2.distance(points[i - 1], points[i]);
		return length;
	}

	private static int resample(Vec2[] points, int count, Vec2[] output, int write) {
		float total = length(points);
		if (points.length == 1 || count == 1 || total <= 0.0001f) {
			for (int i = 0; i < count; i++) output[write++] = points[0];
			return write;
		}

		int segment = 1;
		float previous = 0f, next = Vec2.distance(points[0], points[1]);
		for (int sample = 0; sample < count; sample++) {
			float target = total * sample / Mathf.max(1, count - 1);
			while (segment < points.length - 1 && next < target) {
				segment++;
				previous = next;
				next += Vec2.distance(points[segment - 1], points[segment]);
			}
			float local = Mathf.clamp01((target - previous) / Mathf.max(0.0001f, next - previous));
			output[write++] = Vec2.lerpUnclamped(points[segment - 1], points[segment], local);
		}
		return write;
	}

	private static final double Unreached = 1e20;

	private static final class Scratch {
		public final boolean[] used = new boolean[PointCloudSize * 4];
		public final boolean[] mask = new boolean[InkMapSize * InkMapSize];
		public final double[] squared = new double[InkMapSize * InkMapSize];
		public final double[] line = new double[InkMapSize];
		public final double[] transformed = new double[InkMapSize];
		public final int[] vertices = new int[InkMapSize];
		public final double[] breaks = new double[InkMapSize + 1];
	}

	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	private static MatchShape rasterize(List<Vec2[]> strokes) {
		final int size = InkMapSize;
		Scratch buffers = SCRATCH.get();
		boolean[] mask = buffers.mask;
		double[] squared = buffers.squared, line = buffers.line, transformed = buffers.transformed;
		java.util.Arrays.fill(mask, false);
		for (var stroke : strokes) {
			if (stroke.length == 1) {
				mark(mask, stroke[0].x(), stroke[0].y());
				continue;
			}
			for (int i = 1; i < stroke.length; i++) {
				float dx = stroke[i].x() - stroke[i - 1].x(), dy = stroke[i].y() - stroke[i - 1].y();
				int steps = Mathf.max(1, Mathf.ceilToInt(Mathf.sqrt(dx * dx + dy * dy) * size * 2));
				for (int k = 0; k <= steps; k++) {
					float t = (float)k / steps;
					mark(mask, stroke[i - 1].x() + dx * t, stroke[i - 1].y() + dy * t);
				}
			}
		}

		int ink = 0;
		for (int i = 0; i < mask.length; i++) if (mask[i]) ink++;
		int[] inkPixels = new int[ink];
		float[] distanceMap = new float[size * size];
		if (ink == 0) {
			for (int i = 0; i < distanceMap.length; i++) distanceMap[i] = 1f;
			return new MatchShape(strokes, distanceMap, inkPixels);
		}
		for (int i = 0, w = 0; i < mask.length; i++) {
			if (mask[i]) inkPixels[w++] = i;
			squared[i] = mask[i] ? 0.0 : Unreached;
		}

		for (int x = 0; x < size; x++) {
			for (int y = 0; y < size; y++) line[y] = squared[y * size + x];
			lowerEnvelope(buffers);
			for (int y = 0; y < size; y++) squared[y * size + x] = transformed[y];
		}
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) line[x] = squared[y * size + x];
			lowerEnvelope(buffers);
			for (int x = 0; x < size; x++) distanceMap[y * size + x] = Mathf.min(1f, (float)Math.sqrt(transformed[x]) / size);
		}
		return new MatchShape(strokes, distanceMap, inkPixels);
	}

	private static void mark(boolean[] mask, float x, float y) {
		int cx = Mathf.roundToInt(Mathf.clamp01(x) * (InkMapSize - 1));
		int cy = Mathf.roundToInt(Mathf.clamp01(y) * (InkMapSize - 1));
		for (int oy = -InkRadius; oy <= InkRadius; oy++)
			for (int ox = -InkRadius; ox <= InkRadius; ox++) {
				if (ox * ox + oy * oy > InkRadius * InkRadius) continue;
				int px = cx + ox, py = cy + oy;
				if (px < 0 || px >= InkMapSize || py < 0 || py >= InkMapSize) continue;
				mask[py * InkMapSize + px] = true;
			}
	}

	private static void lowerEnvelope(Scratch buffers) {
		int[] vertices = buffers.vertices;
		double[] breaks = buffers.breaks, line = buffers.line, transformed = buffers.transformed;
		int top = 0;
		vertices[0] = 0;
		breaks[0] = -Unreached;
		breaks[1] = Unreached;
		for (int i = 1; i < InkMapSize; i++) {
			double cross = crossing(line, i, vertices[top]);
			while (cross <= breaks[top]) {
				top--;
				cross = crossing(line, i, vertices[top]);
			}
			top++;
			vertices[top] = i;
			breaks[top] = cross;
			breaks[top + 1] = Unreached;
		}

		top = 0;
		for (int i = 0; i < InkMapSize; i++) {
			while (breaks[top + 1] < i) top++;
			int offset = i - vertices[top];
			transformed[i] = offset * offset + line[vertices[top]];
		}
	}

	private static double crossing(double[] line, int index, int vertex) { return (line[index] + (double)index * index - (line[vertex] + (double)vertex * vertex)) / (2 * index - 2 * vertex); }

	public static ChamferScore chamfer(MatchShape candidate, MatchShape template) {
		if (candidate.inkPixels.length == 0 || template.inkPixels.length == 0)
			return worstChamfer();

		Directed forward = directed(candidate, template), backward = directed(template, candidate);

		int softCandidate = 0, softTemplate = 0, overlap = 0;
		for (int i = 0; i < candidate.distanceMap.length; i++) {
			boolean a = candidate.distanceMap[i] <= SoftDistance, b = template.distanceMap[i] <= SoftDistance;
			if (a) softCandidate++;
			if (b) softTemplate++;
			if (a && b) overlap++;
		}

		var score = new ChamferScore();
		score.distance = Mathf.clamp01((forward.average() + backward.average()) * 0.5f / ChamferDistanceNormalizer);
		score.candidateExplained = Mathf.clamp01(forward.explained());
		score.templateCovered = Mathf.clamp01(backward.explained());
		score.softDice = softCandidate > 0 && softTemplate > 0 ? Mathf.clamp01(overlap * 2f / (softCandidate + softTemplate)) : 0f;
		score.score = Mathf.clamp01(1f - score.distance);
		score.inkScore = Mathf.clamp01(score.score * 0.34f + score.candidateExplained * 0.26f +
									   score.templateCovered * 0.26f + score.softDice * 0.14f);
		score.contaminationRisk = Mathf.clamp01(
			Mathf.clamp01((1f - score.candidateExplained - 0.28f) / 0.42f) * 0.62f +
			Mathf.clamp01((1f - score.templateCovered - 0.48f) / 0.34f) * 0.24f +
			Mathf.clamp01((score.distance - 0.5f) / 0.4f) * 0.14f);
		return score;
	}

	private static ChamferScore worstChamfer() {
		var worst = new ChamferScore();
		worst.distance = 1f;
		worst.contaminationRisk = 1f;
		return worst;
	}

	private record Directed(float average, float explained) {}

	private static Directed directed(MatchShape source, MatchShape target) {
		float total = 0f;
		int near = 0;
		for (int pixel : source.inkPixels) {
			float d = target.distanceMap[pixel];
			total += d;
			if (d <= ExplainedDistance) near++;
		}
		return new Directed(total / source.inkPixels.length, (float)near / source.inkPixels.length);
	}
}
