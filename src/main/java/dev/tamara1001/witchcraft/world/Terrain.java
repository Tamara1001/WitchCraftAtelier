package dev.tamara1001.witchcraft.world;

/**
 * The shape of the valley as plain numbers: where each zone is, where the paths go and how high the ground is.
 * Coordinates are blocks from the middle of the valley, with the north towards negative z.
 */
public final class Terrain {
	public static final int RADIUS = 92, CLIFF = 66;

	/** Zones: centre and radius of open ground. */
	public enum Zone {
		TOWER(0, -16, 15), PLAZA(0, 15, 7), LAKE(-34, 14, 17), CISTERN(-27, -4, 9), FIRE(-22, 47, 11), WIND(27, 36, 12), EARTH(42, -30, 11),
		CASTLE(3, 48, 14), MEADOW(26, 4, 9), CIRCLE(50, 10, 7), CABIN_NORTH(-10, -48, 6), CABIN_FOREST(-30, -34, 6), CAVE(-38, -55, 4), STALL(12, -46, 5);

		public final int x, z, radius;

		Zone(int x, int z, int radius) {
			this.x = x;
			this.z = z;
			this.radius = radius;
		}

		public double from(double px, double pz) { return Math.hypot(px - x, pz - z); }
	}

	/** Dirt paths, as pairs of points. */
	static final int[][] PATHS = {{0, -5, 0, 9}, {0, 21, 1, 36}, {-6, 15, -18, 14}, {-11, 14, -20, -1}, {-4, 20, -20, 38}, {5, 20, 23, 28}, {6, 14, 26, 4}, {26, 4, 46, 10},
		{27, 2, 36, -28}, {-6, -9, -27, -30}, {-28, -30, -37, -50}, {-7, -23, -10, -43}, {-9, -43, 12, -44}};

	/** Places where the cliff is cut open: centre and radius. */
	private static final int[][] NOTCHES = {{49, -30, 7}, {-38, -55, 5}};

	private Terrain() {}

	static double noise(double x, double z) {
		return Math.sin(x * 0.11 + z * 0.07) * 0.5 + Math.sin(x * 0.05 - z * 0.13 + 1.7) * 0.35 + Math.sin(x * 0.31 + z * 0.27 + 4) * 0.15;
	}

	static double smooth(double from, double to, double v) {
		double t = Math.clamp((v - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** How far inside the lake a point is: 1 at the middle, 0 at the shore. */
	static double lakeDepth(double x, double z) {
		double dx = (x - Zone.LAKE.x) / 15.0, dz = (z - Zone.LAKE.z) / 11.0;
		return 1 - Math.sqrt(dx * dx + dz * dz) + noise(x * 2, z * 2) * 0.08;
	}

	/** Distance to the middle with the wobble of the cliffs. */
	static double rim(double x, double z) { return Math.hypot(x, z) + noise(x * 1.7, z * 1.7) * 5; }

	/** Height of the ground over the origin. */
	public static int ground(int x, int z) {
		double r = rim(x, z), h = noise(x, z) * 1.6 + 0.8;
		for (Zone zone : Zone.values()) if (zone != Zone.TOWER) h *= smooth(zone.radius * 0.85, zone.radius * 1.5, zone.from(x, z));
		h += 6 * (1 - smooth(11, 24, Zone.TOWER.from(x, z)));
		double depth = lakeDepth(x, z);
		if (depth > 0) h = -1 - depth * 5;
		if (r > CLIFF - 6) h += smooth(CLIFF - 6, CLIFF, r) * 3 + smooth(CLIFF, CLIFF + 9, r) * (20 + noise(x * 0.8, z * 0.8) * 9) + smooth(CLIFF + 6, RADIUS, r) * 8;
		for (int[] n : NOTCHES) h *= smooth(n[2], n[2] + 3, Math.hypot(x - n[0], z - n[1]));
		return (int) Math.round(h);
	}

	static double toPath(double x, double z) {
		double best = 99;
		for (int[] p : PATHS) {
			double dx = p[2] - p[0], dz = p[3] - p[1], t = Math.clamp(((x - p[0]) * dx + (z - p[1]) * dz) / (dx * dx + dz * dz), 0, 1);
			best = Math.min(best, Math.hypot(x - p[0] - dx * t, z - p[1] - dz * t));
		}
		return best + noise(x * 3, z * 3) * 0.5;
	}

	/** Whether something tall can stand here without getting in the way. */
	static boolean free(int x, int z, double margin) {
		if (Math.hypot(x, z) > CLIFF - 5 || toPath(x, z) < 3 || lakeDepth(x, z) > -0.4) return false;
		// The way from the square to the castle stays open: it is where the first spells are thrown.
		if (Math.abs(x) < 9 && z > 0 && z < 40) return false;
		for (Zone zone : Zone.values()) if (zone.from(x, z) < zone.radius + margin) return false;
		return true;
	}
}
