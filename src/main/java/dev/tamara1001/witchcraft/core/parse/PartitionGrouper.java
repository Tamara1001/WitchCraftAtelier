package dev.tamara1001.witchcraft.core.parse;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.GeometryUtils;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.ToDoubleFunction;

/**
 * Splits loose ink into symbols by searching for the partition whose groups look most like whole glyphs.
 * Strokes are bits of a mask, so a component holds at most {@link #MaxComponentStrokes}.
 */
public final class PartitionGrouper {
	public static final float SelfAffinity = 0.5f;
	public static final float WholenessFloor = 0.3f;
	public static final float MaxSymbolSizeNorm = 0.58f;
	public static final int MaxGroupStrokes = 20;
	public static final int MaxComponentStrokes = 30;
	public static final float LeftoverMinWholeness = 0.4f;
	public static final int LeftoverMaxSeeds = 6;
	public static final int StateBudget = 100000;
	public static final float WholenessWeight = 0.8f;
	public static final float GroupCost = 0.02f;

	private PartitionGrouper() {}

	public static List<DrawingSession> group(DrawingSession cleaned, RingInfo ring, ToDoubleFunction<DrawingSession> wholeness) {
		var strokes = new ArrayList<Stroke>();
		for (var s : cleaned.strokes)
			if (!ring.contains(s) && !s.points.isEmpty()) strokes.add(s);
		int n = strokes.size();

		var bounds = new Vec2[n][];
		for (int i = 0; i < n; i++) bounds[i] = GeometryUtils.getBounds(List.of(strokes.get(i)));

		var affinity = new float[n][n];
		for (int i = 0; i < n; i++)
			for (int j = i + 1; j < n; j++)
				affinity[i][j] = affinity[j][i] =
					StrokeGrouper.affinity(strokes.get(i), bounds[i], strokes.get(j), bounds[j], ring);

		var all = new ArrayList<Integer>(n);
		for (int i = 0; i < n; i++) all.add(i);

		var groups = new ArrayList<List<Integer>>();
		for (var component : components(all, affinity, StrokeGrouper.ComponentAffinityMin))
			for (var bounded : boundedComponents(component, affinity, StrokeGrouper.ComponentAffinityMin))
				partitionComponent(bounded, strokes, affinity, ring, wholeness, groups);
		groups.sort((a, b) -> a.get(0).compareTo(b.get(0)));

		var result = new ArrayList<DrawingSession>(groups.size());
		for (var group : groups) {
			var session = session(strokes, group);
			Vec2[] b = session.getBounds();
			if (sizeNorm(b[0], b[1], ring) <= MaxSymbolSizeNorm) result.add(session);
		}
		return result;
	}

	private static float sizeNorm(Vec2 min, Vec2 max, RingInfo ring) {
		return Mathf.max(max.x() - min.x(), max.y() - min.y()) / (2f * ring.radius);
	}

	private static DrawingSession session(List<Stroke> strokes, List<Integer> members) {
		var session = new DrawingSession();
		for (int i : members) session.addStroke(strokes.get(i));
		return session;
	}

	/** Connected components of the affinity graph, each one sorted. */
	public static List<List<Integer>> components(List<Integer> indexes, float[][] affinity, float minAffinity) {
		var visited = new HashSet<Integer>();
		var components = new ArrayList<List<Integer>>();
		var queue = new ArrayDeque<Integer>();
		for (int start : indexes) {
			if (!visited.add(start)) continue;
			var component = new ArrayList<Integer>();
			queue.add(start);
			while (!queue.isEmpty()) {
				int current = queue.remove();
				component.add(current);
				for (int next : indexes)
					if (affinity[current][next] >= minAffinity && visited.add(next)) queue.add(next);
			}
			component.sort(null);
			components.add(component);
		}
		return components;
	}

	/** Raises the threshold until every piece fits in a mask. */
	private static List<List<Integer>> boundedComponents(List<Integer> component, float[][] affinity, float minAffinity) {
		float stricter = minAffinity + 0.2f;
		if (component.size() <= MaxComponentStrokes || stricter > 0.95f) return List.of(component);
		var result = new ArrayList<List<Integer>>();
		for (var piece : components(component, affinity, stricter))
			result.addAll(boundedComponents(piece, affinity, stricter));
		return result;
	}

	private static void partitionComponent(List<Integer> component, List<Stroke> strokes, float[][] affinity, RingInfo ring,
		ToDoubleFunction<DrawingSession> wholeness, List<List<Integer>> output) {
		int count = component.size();
		if (count == 1 || count > MaxComponentStrokes) {
			output.add(component);
			return;
		}

		var local = new float[count][count];
		var inkShare = new float[count];
		var bounds = new Vec2[count][];
		float totalInk = 0f;
		for (int a = 0; a < count; a++) {
			Stroke stroke = strokes.get(component.get(a));
			for (int b = 0; b < count; b++) local[a][b] = affinity[component.get(a)][component.get(b)];
			inkShare[a] = Mathf.max(GeometryUtils.strokeLength(stroke), 1e-6f);
			totalInk += inkShare[a];
			bounds[a] = GeometryUtils.getBounds(List.of(stroke));
		}
		for (int a = 0; a < count; a++) inkShare[a] /= totalInk;

		Set<Integer> seen = new HashSet<>();
		var valued = new ArrayList<GroupHypothesis>();
		IntConsumer propose = mask -> {
			if (mask == 0 || !seen.add(mask)) return;
			var members = new ArrayList<Integer>(count);
			Vec2 min = new Vec2(Float.MAX_VALUE, Float.MAX_VALUE), max = min.negate();
			for (int i = 0; i < count; i++) {
				if ((mask & (1 << i)) == 0) continue;
				members.add(component.get(i));
				min = Vec2.min(min, bounds[i][0]);
				max = Vec2.max(max, bounds[i][1]);
			}
			boolean fits = members.size() <= MaxGroupStrokes && sizeNorm(min, max, ring) <= MaxSymbolSizeNorm;
			if (!fits && members.size() > 1) return;
			float whole = (float) wholeness.applyAsDouble(session(strokes, members));
			valued.add(new GroupHypothesis(mask, whole, groupValue(mask, whole, local, inkShare)));
		};
		proposeByAffinity(count, local, propose);

		// What a convincing glyph leaves behind is probably a glyph too.
		var clean = new ArrayList<GroupHypothesis>();
		for (var g : valued) if (g.wholeness() >= LeftoverMinWholeness) clean.add(g);
		clean.sort((a, b) -> b.wholeness() != a.wholeness()
			? Float.compare(b.wholeness(), a.wholeness())
			: Integer.compare(a.mask(), b.mask()));
		List<GroupHypothesis> seeds = clean.subList(0, Math.min(clean.size(), LeftoverMaxSeeds));
		int full = fullMask(count);
		for (var first : seeds) {
			propose.accept(full & ~first.mask());
			for (var second : seeds)
				if ((second.mask() & first.mask()) == 0) propose.accept(full & ~first.mask() & ~second.mask());
		}

		for (var group : bestPartition(count, valued)) {
			var chosen = new ArrayList<Integer>();
			for (int i = 0; i < count; i++)
				if ((group.mask() & (1 << i)) != 0) chosen.add(component.get(i));
			output.add(chosen);
		}
	}

	private static int fullMask(int count) { return (int) ((1L << count) - 1); }

	/** Proposes every stroke alone, then every union met while merging from the strongest affinity down. */
	public static void proposeByAffinity(int count, float[][] affinity, IntConsumer propose) {
		for (int i = 0; i < count; i++) propose.accept(1 << i);

		record Edge(int a, int b, float weight) {}
		var edges = new ArrayList<Edge>();
		for (int a = 0; a < count; a++)
			for (int b = a + 1; b < count; b++)
				if (affinity[a][b] > 0f) edges.add(new Edge(a, b, affinity[a][b]));
		edges.sort((x, y) -> y.weight != x.weight ? Float.compare(y.weight, x.weight)
			: x.a != y.a ? Integer.compare(x.a, y.a) : Integer.compare(x.b, y.b));

		var parent = new int[count];
		var mask = new int[count];
		for (int i = 0; i < count; i++) {
			parent[i] = i;
			mask[i] = 1 << i;
		}
		for (var edge : edges) {
			int a = find(parent, edge.a), b = find(parent, edge.b);
			if (a == b) continue;
			parent[b] = a;
			mask[a] |= mask[b];
			propose.accept(mask[a]);
		}
	}

	private static int find(int[] parent, int x) {
		while (parent[x] != x) x = parent[x] = parent[parent[x]];
		return x;
	}

	public static float groupValue(int mask, float wholeness, float[][] affinity, float[] inkShare) {
		int count = inkShare.length;
		float ink = 0f;
		for (int i = 0; i < count; i++)
			if ((mask & (1 << i)) != 0) ink += inkShare[i];

		float cohesion = 0f;
		for (int i = 0; i < count; i++) {
			if ((mask & (1 << i)) == 0) continue;
			float held = SelfAffinity, total = SelfAffinity;
			for (int other = 0; other < count; other++) {
				if (other == i) continue;
				total += affinity[i][other];
				if ((mask & (1 << other)) != 0) held += affinity[i][other];
			}
			cohesion += inkShare[i] / ink * (held / total);
		}
		float shaped = Mathf.clamp01((wholeness - WholenessFloor) / (1f - WholenessFloor));
		return ink * (WholenessWeight * shaped + (1f - WholenessWeight) * cohesion) - GroupCost;
	}

	/** Exact cover with the highest total value; greedy when the search outgrows its budget. */
	public static List<GroupHypothesis> bestPartition(int count, List<GroupHypothesis> groups) {
		var search = new CoverSearch(count, groups);
		float root = search.solve(0);

		var chosen = new ArrayList<GroupHypothesis>();
		if (search.overBudget || root == Float.NEGATIVE_INFINITY) {
			var ranked = new ArrayList<>(groups);
			ranked.sort((a, b) -> Float.compare(b.value(), a.value()));
			int used = 0;
			for (var group : ranked) {
				if ((group.mask() & used) != 0) continue;
				chosen.add(group);
				used |= group.mask();
			}
			return chosen;
		}
		for (int covered = 0; covered != search.full; ) {
			GroupHypothesis choice = search.memo.get(covered).choice();
			chosen.add(choice);
			covered |= choice.mask();
		}
		return chosen;
	}

	private static final class CoverSearch {
		record Best(float value, GroupHypothesis choice) {}

		final int full;
		final List<List<GroupHypothesis>> byLowestBit = new ArrayList<>();
		final Map<Integer, Best> memo = new HashMap<>();
		boolean overBudget;

		CoverSearch(int count, List<GroupHypothesis> groups) {
			full = fullMask(count);
			for (int i = 0; i < count; i++) byLowestBit.add(new ArrayList<>());
			for (var g : groups) byLowestBit.get(Integer.numberOfTrailingZeros(g.mask())).add(g);
		}

		float solve(int covered) {
			if (covered == full) return 0f;
			Best known = memo.get(covered);
			if (known != null) return known.value();
			if (memo.size() > StateBudget) {
				overBudget = true;
				return Float.NEGATIVE_INFINITY;
			}

			float best = Float.NEGATIVE_INFINITY;
			GroupHypothesis choice = null;
			for (var group : byLowestBit.get(Integer.numberOfTrailingZeros(full & ~covered))) {
				if ((group.mask() & covered) != 0) continue;
				float value = group.value() + solve(covered | group.mask());
				if (value > best) {
					best = value;
					choice = group;
				}
			}
			memo.put(covered, new Best(best, choice));
			return best;
		}
	}
}
