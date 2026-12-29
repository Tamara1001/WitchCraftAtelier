package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class SealParser {

	public static ParsedSeal mergeMiddleIntoSigil(ParsedSeal seal) {
		if (!seal.ring.found || seal.sigilCandidate == null) return null;

		var merged = new ParsedSeal();
		merged.ring = seal.ring;
		var strokes = new DrawingSession();
		for (var s : seal.sigilCandidate.strokes.strokes) strokes.addStroke(s);

		boolean absorbed = false;
		for (var sign : seal.signCandidates) {
			if (sign.radiusNorm <= RingLayers.MiddleMax) {
				for (var s : sign.strokes.strokes) strokes.addStroke(s);
				absorbed = true;
			}
			else merged.signCandidates.add(sign);
		}
		if (!absorbed) return null;

		merged.sigilCandidate = SymbolCandidate.build(strokes, seal.ring.center, seal.ring.radius);
		return merged;
	}

	public static final float TouchDistance = 0.05f;

	public static final float PeelClusterReach = 0.2f;

	public static boolean hasStrayInk(ParsedSeal seal, float radiusNorm) {
		if (!seal.ring.found || seal.sigilCandidate == null) return false;
		var strokes = seal.sigilCandidate.strokes.strokes;
		if (strokes.size() < 2) return false;
		float limit = radiusNorm * seal.ring.radius;
		for (var stroke : strokes) {
			if (stroke.points.size() == 0) continue;
			Vec2 sum = Vec2.ZERO;
			for (var p : stroke.points) sum = sum.plus(p);
			if (sum.div(stroke.points.size()).minus(seal.ring.center).magnitude() >= limit) return true;
		}
		return false;
	}

	public static ParsedSeal repartitionSigil(ParsedSeal seal, java.util.function.ToDoubleFunction<DrawingSession> wholeness) {
		if (!seal.ring.found || seal.sigilCandidate == null) return null;
		var groups = PartitionGrouper.group(seal.sigilCandidate.strokes, seal.ring, wholeness);
		if (groups.size() < 2) return null;

		var split = new ParsedSeal();
		split.ring = seal.ring;
		float best = StrokeGrouper.SigilRadiusMax;
		for (var group : groups) {
			var candidate = SymbolCandidate.build(group, seal.ring.center, seal.ring.radius);
			if (candidate.radiusNorm > best) {
				split.signCandidates.add(candidate);
				continue;
			}
			best = candidate.radiusNorm;
			if (split.sigilCandidate != null) split.signCandidates.add(split.sigilCandidate);
			split.sigilCandidate = candidate;
		}
		if (split.sigilCandidate == null) return null;
		split.signCandidates.addAll(seal.signCandidates);
		return split;
	}

	public static ParsedSeal peelLooseFromSigil(ParsedSeal seal) {
		if (!seal.ring.found || seal.sigilCandidate == null) return null;
		var strokes = seal.sigilCandidate.strokes.strokes;
		if (strokes.size() < 2) return null;

		float touch = TouchDistance * seal.ring.radius;
		int[] part = components(strokes, touch);

		var ink = new java.util.LinkedHashMap<Integer, Float>();
		for (int i = 0; i < strokes.size(); i++)
			ink.merge(part[i], GeometryUtils.strokeLength(strokes.get(i)), Float::sum);
		if (ink.size() < 2) return null;
		int core = -1;
		for (var kv : ink.entrySet()) if (core < 0 || kv.getValue() > ink.get(core)) core = kv.getKey();

		var coreStrokes = new DrawingSession();
		var loose = new java.util.ArrayList<Stroke>();
		for (int i = 0; i < strokes.size(); i++)
			if (part[i] == core) coreStrokes.addStroke(strokes.get(i)); else loose.add(strokes.get(i));

		var peeled = new ParsedSeal();
		peeled.ring = seal.ring;
		peeled.sigilCandidate = SymbolCandidate.build(coreStrokes, seal.ring.center, seal.ring.radius);
		int[] cluster = components(loose, PeelClusterReach * seal.ring.radius);
		var bySign = new java.util.LinkedHashMap<Integer, DrawingSession>();
		for (int i = 0; i < loose.size(); i++)
			bySign.computeIfAbsent(cluster[i], k -> new DrawingSession()).addStroke(loose.get(i));
		for (var session : bySign.values())
			peeled.signCandidates.add(SymbolCandidate.build(session, seal.ring.center, seal.ring.radius));
		peeled.signCandidates.addAll(seal.signCandidates);
		return peeled;
	}

	private static int[] components(List<Stroke> strokes, float reach) {
		int[] parent = new int[strokes.size()];
		for (int i = 0; i < parent.length; i++) parent[i] = i;

		for (int i = 0; i < strokes.size(); i++)
			for (int j = i + 1; j < strokes.size(); j++)
				if (strokeDistance(strokes.get(i), strokes.get(j)) <= reach) parent[find(parent, i)] = find(parent, j);

		for (int i = 0; i < parent.length; i++) parent[i] = find(parent, i);
		return parent;
	}

	private static int find(int[] parent, int x) {
		while (parent[x] != x) x = parent[x] = parent[parent[x]];
		return x;
	}

	public static float strokeDistance(Stroke a, Stroke b) {
		float best = Float.MAX_VALUE;
		best = Mathf.min(best, pointsToPolyline(a.points, b.points));
		best = Mathf.min(best, pointsToPolyline(b.points, a.points));
		return best;
	}

	private static float pointsToPolyline(List<Vec2> points, List<Vec2> line) {
		float best = Float.MAX_VALUE;
		for (var p : points) {
			if (line.size() == 1) { best = Mathf.min(best, p.minus(line.get(0)).magnitude()); continue; }
			for (int k = 0; k + 1 < line.size(); k++) {
				Vec2 a = line.get(k), ab = line.get(k + 1).minus(a);
				float t = ab.sqrMagnitude() > 1e-12f ? Mathf.clamp01(Vec2.dot(p.minus(a), ab) / ab.sqrMagnitude()) : 0f;
				best = Mathf.min(best, p.minus(a.plus(ab.times(t))).magnitude());
			}
		}
		return best;
	}

	public static ParsedSeal parsePartition(DrawingSession cleaned, RingInfo ring, java.util.function.ToDoubleFunction<DrawingSession> wholeness) {
		var seal = new ParsedSeal();
		seal.ring = ring;
		float best = StrokeGrouper.SigilRadiusMax;
		for (var group : PartitionGrouper.group(cleaned, ring, wholeness)) {
			var candidate = SymbolCandidate.build(group, ring.center, ring.radius);
			if (candidate.radiusNorm > best) {
				seal.signCandidates.add(candidate);
				continue;
			}
			best = candidate.radiusNorm;
			if (seal.sigilCandidate != null) seal.signCandidates.add(seal.sigilCandidate);
			seal.sigilCandidate = candidate;
		}
		return seal;
	}

	public static ParsedSeal parse(DrawingSession cleaned, GroupingMode mode) {
		var seal = new ParsedSeal();
		seal.ring = RingDetector.detect(cleaned);
		var groups = StrokeGrouper.group(cleaned, seal.ring, mode);

		if (!seal.ring.found) {

			if (!groups.sigil.isEmpty()) {
				Vec2[] bounds = groups.sigil.getBounds();
				Vec2 min = bounds[0], max = bounds[1];
				float pseudoRadius = Mathf.max(max.x() - min.x(), max.y() - min.y());
				seal.sigilCandidate = SymbolCandidate.build(groups.sigil, min.plus(max).times(0.5f), pseudoRadius);
			}
			return seal;
		}

		if (!groups.sigil.isEmpty())
			seal.sigilCandidate = SymbolCandidate.build(groups.sigil, seal.ring.center, seal.ring.radius);

		for (var sign : groups.signs)
			seal.signCandidates.add(SymbolCandidate.build(sign, seal.ring.center, seal.ring.radius));

		return seal;
	}
}
