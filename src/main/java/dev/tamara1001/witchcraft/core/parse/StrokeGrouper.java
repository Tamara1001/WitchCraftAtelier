package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class StrokeGrouper {

	public static final float AffinityReachNorm = 0.2f;
	public static final float ComponentAffinityMin = 0.2f;
	public static final float CenterAffinityDistanceNorm = 0.54f;
	public static final float EnclosurePadNorm = 0.04f;

	public static final float SigilRadiusMax = 0.45f;

	public static final float RadialSigilRadiusMax = 0.40f;

	public static final float ClusterGapRatio = 0.12f;

	public static final class Groups {
		public DrawingSession sigil;
		public List<DrawingSession> signs;
	}

	public static Groups group(DrawingSession session, RingInfo ring, GroupingMode mode) {
		var groups = new Groups();
		groups.sigil = new DrawingSession();
		groups.signs = new java.util.ArrayList<>();
		if (!ring.found) {
			for (var s : session.strokes) groups.sigil.addStroke(s);
			return groups;
		}

		var strokes = new java.util.ArrayList<Stroke>();
		for (var s : session.strokes)
			if (!ring.contains(s) && s.points.size() > 0) strokes.add(s);

		return mode == GroupingMode.AFFINITY ? groupByAffinity(strokes, ring) : groupRadially(strokes, ring);
	}

	private static Groups groupByAffinity(List<Stroke> strokes, RingInfo ring) {
		int n = strokes.size();
		Vec2[][] bounds = new Vec2[n][];
		for (int i = 0; i < n; i++) bounds[i] = GeometryUtils.getBounds(List.of(strokes.get(i)));

		var parent = newParents(n);
		for (int i = 0; i < n; i++)
			for (int j = i + 1; j < n; j++)
				if (affinity(strokes.get(i), bounds[i], strokes.get(j), bounds[j], ring) >= ComponentAffinityMin)
					union(parent, i, j);

		var components = collect(strokes, parent);

		int sigilIndex = -1;
		float best = SigilRadiusMax;
		for (int c = 0; c < components.size(); c++) {
			float radiusNorm = Vec2.distance(GeometryUtils.getSessionCenter(components.get(c)), ring.center) / ring.radius;
			if (radiusNorm <= best) {
				best = radiusNorm;
				sigilIndex = c;
			}
		}

		var groups = new Groups();
		groups.sigil = new DrawingSession();
		groups.signs = new java.util.ArrayList<>();
		for (int c = 0; c < components.size(); c++) {
			if (c == sigilIndex) groups.sigil = components.get(c);
			else groups.signs.add(components.get(c));
		}
		absorbIntoSigil(groups, ring);
		return groups;
	}

	public static final float SigilFootprintPadNorm = 0.08f;

	private static void absorbIntoSigil(Groups groups, RingInfo ring) {
		if (groups.sigil.isEmpty()) return;
		float pad = ring.radius * SigilFootprintPadNorm;
		boolean absorbed = true;
		while (absorbed) {
			absorbed = false;
			Vec2[] bounds = groups.sigil.getBounds();
			Vec2 min = bounds[0], max = bounds[1];
			min = min.minus(Vec2.ONE.times(pad));
			max = max.plus(Vec2.ONE.times(pad));
			for (int i = groups.signs.size() - 1; i >= 0; i--) {
				Vec2 c = GeometryUtils.getSessionCenter(groups.signs.get(i));
				if (c.x() < min.x() || c.x() > max.x() || c.y() < min.y() || c.y() > max.y()) continue;
				for (var s : groups.signs.get(i).strokes) groups.sigil.addStroke(s);
				groups.signs.remove(i);
				absorbed = true;
			}
		}
	}

	public static float affinity(Stroke a, Vec2[] ba, Stroke b, Vec2[] bb, RingInfo ring) {
		float reach = ring.radius * AffinityReachNorm;
		float affinity = 0f;
		if (boundsGap(ba, bb) <= reach) {
			float t = Mathf.clamp01(1f - polylineDistance(a, b) / reach);
			affinity = t * t;
		}

		float extentA = Mathf.max(ba[1].x() - ba[0].x(), ba[1].y() - ba[0].y());
		float extentB = Mathf.max(bb[1].x() - bb[0].x(), bb[1].y() - bb[0].y());
		Vec2[] small = extentA <= extentB ? ba : bb, large = extentA <= extentB ? bb : ba;
		float pad = ring.radius * EnclosurePadNorm;
		if (small[0].x() >= large[0].x() - pad && small[1].x() <= large[1].x() + pad &&
			small[0].y() >= large[0].y() - pad && small[1].y() <= large[1].y() + pad)
			affinity = Mathf.max(affinity, 0.85f);

		Vec2 ca = ba[0].plus(ba[1]).times(0.5f), cb = bb[0].plus(bb[1]).times(0.5f);
		float centerReach = RingLayers.CenterMax + RingLayers.BoundaryTolerance * 1.5f;
		if (Vec2.distance(ca, ring.center) / ring.radius <= centerReach &&
			Vec2.distance(cb, ring.center) / ring.radius <= centerReach &&
			Vec2.distance(ca, cb) <= ring.radius * CenterAffinityDistanceNorm)
			affinity = Mathf.max(affinity, 0.5f);

		return affinity;
	}

	private static float boundsGap(Vec2[] a, Vec2[] b) {
		float dx = Mathf.max(0f, Mathf.max(a[0].x() - b[1].x(), b[0].x() - a[1].x()));
		float dy = Mathf.max(0f, Mathf.max(a[0].y() - b[1].y(), b[0].y() - a[1].y()));
		return Mathf.sqrt(dx * dx + dy * dy);
	}

	public static float polylineDistance(Stroke a, Stroke b) {
		float best = pointsToSegments(a, b, Float.MAX_VALUE);
		return best > 0f ? pointsToSegments(b, a, best) : best;
	}

	private static float pointsToSegments(Stroke points, Stroke segments, float best) {
		var seg = segments.points;
		for (var p : points.points) {
			if (seg.size() == 1) {
				best = Mathf.min(best, Vec2.distance(p, seg.get(0)));
				continue;
			}
			for (int i = 1; i < seg.size(); i++) {
				Vec2 a = seg.get(i - 1), ab = seg.get(i).minus(a);
				float lengthSq = ab.sqrMagnitude();
				float t = lengthSq > 1e-12f ? Mathf.clamp01(Vec2.dot(p.minus(a), ab) / lengthSq) : 0f;
				best = Mathf.min(best, Vec2.distance(p, a.plus(ab.times(t))));
				if (best <= 0f) return best;
			}
		}
		return best;
	}

	private static Groups groupRadially(List<Stroke> strokes, RingInfo ring) {
		var groups = new Groups();
		groups.sigil = new DrawingSession();
		groups.signs = new java.util.ArrayList<>();
		var outer = new java.util.ArrayList<Stroke>();
		for (var stroke : strokes) {
			float radiusNorm = Vec2.distance(centerOfMass(stroke), ring.center) / ring.radius;
			if (radiusNorm <= RadialSigilRadiusMax) groups.sigil.addStroke(stroke);
			else outer.add(stroke);
		}

		float gap = ring.radius * ClusterGapRatio;
		var parent = newParents(outer.size());
		Vec2[][] bounds = new Vec2[outer.size()][];
		for (int i = 0; i < outer.size(); i++) bounds[i] = GeometryUtils.getBounds(List.of(outer.get(i)));
		for (int i = 0; i < outer.size(); i++)
			for (int j = i + 1; j < outer.size(); j++) {
				boolean overlapX = bounds[i][0].x() <= bounds[j][1].x() + gap && bounds[i][1].x() >= bounds[j][0].x() - gap;
				boolean overlapY = bounds[i][0].y() <= bounds[j][1].y() + gap && bounds[i][1].y() >= bounds[j][0].y() - gap;
				if (overlapX && overlapY) union(parent, i, j);
			}
		groups.signs = collect(outer, parent);
		return groups;
	}

	private static int[] newParents(int n) {
		var parent = new int[n];
		for (int i = 0; i < n; i++) parent[i] = i;
		return parent;
	}

	private static void union(int[] parent, int a, int b) { parent[find(parent, a)] = find(parent, b); }

	private static int find(int[] parent, int i) {
		while (parent[i] != i) {
			parent[i] = parent[parent[i]];
			i = parent[i];
		}
		return i;
	}

	private static List<DrawingSession> collect(List<Stroke> strokes, int[] parent) {
		var byRoot = new java.util.LinkedHashMap<Integer, DrawingSession>();
		var result = new java.util.ArrayList<DrawingSession>();
		for (int i = 0; i < strokes.size(); i++) {
			int root = find(parent, i);
			DrawingSession cluster = byRoot.get(root);
			if (cluster == null) {
				cluster = new DrawingSession();
				byRoot.put(root, cluster);
				result.add(cluster);
			}
			cluster.addStroke(strokes.get(i));
		}
		return result;
	}

	private static Vec2 centerOfMass(Stroke stroke) {
		Vec2 sum = Vec2.ZERO;
		for (var p : stroke.points) sum = sum.plus(p);
		return sum.div(stroke.points.size());
	}
}
