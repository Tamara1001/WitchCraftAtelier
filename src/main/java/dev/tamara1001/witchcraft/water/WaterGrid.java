package dev.tamara1001.witchcraft.water;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;

/**
 * Water by finite volumes. Every cell is a block that holds from nothing to a full block of water, and the total only
 * changes when someone pours, drains or it dries. Water falls first; what stands on something runs through pipes to its
 * four neighbours, with a flow that remembers its speed, so it sloshes instead of settling at once. A cell with more
 * than its share pushes the rest up, which is what makes a hole fill and overflow.
 *
 * <p>It knows nothing about Minecraft, only what a {@link Terrain} tells it.
 */
public final class WaterGrid {
	public enum Kind { OPEN, SOLID, /** Takes any water that reaches it: seas, lava, the void. */ SINK }

	public interface Terrain {
		Kind at(int x, int y, int z);
		/** Water has just reached a cell. */
		default void wet(int x, int y, int z) {}
	}

	public interface Change { void set(long cell, int level); }

	/** Cells with water at the same time. When it is full, water stays where it is. */
	public static final int MAX_CELLS = 3000;
	/** Levels sent to the clients for a full block. */
	public static final int LEVELS = 200;
	/** Thinner than this, water sticks to the ground instead of spreading forever. */
	private static final float FILM = 0.1f;
	private static final float PULL = 0.2f, KEEP = 0.92f, FULL = 0.98f;
	private static final float DRYING = 0.00008f, FILM_DRYING = 0.00006f, GONE = 0.004f;
	private static final int REFRESH = 10;
	private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

	private static final class Cell {
		final int x, y, z;
		final float[] flow = new float[4];
		final Kind[] sides = new Kind[4];
		Kind below, above;
		float volume, change;
		int sent;

		Cell(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	private final Terrain terrain;
	private final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
	private final List<Cell> order = new ArrayList<>();
	private final List<Long> removed = new ArrayList<>();
	private double dried, drained;
	private int time;

	public WaterGrid(Terrain terrain) { this.terrain = terrain; }

	// Same layout as BlockPos.asLong, so positions can travel as they are.
	public static long pack(int x, int y, int z) { return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL; }
	public static int x(long p) { return (int) (p >> 38); }
	public static int y(long p) { return (int) (p << 52 >> 52); }
	public static int z(long p) { return (int) (p << 26 >> 38); }

	public int size() { return cells.size(); }
	public boolean isEmpty() { return cells.isEmpty() && removed.isEmpty(); }
	/** What has evaporated, and what has gone down a sink. */
	public double dried() { return dried; }
	public double drained() { return drained; }

	public double total() {
		double sum = 0;
		for (Cell c : cells.values()) sum += c.volume;
		return sum;
	}

	public float volume(int x, int y, int z) {
		Cell c = cells.get(pack(x, y, z));
		return c == null ? 0 : c.volume;
	}

	/** Net flow through a cell, towards +x or +z. */
	public float flowX(int x, int y, int z) { return flow(x, y, z, 0); }
	public float flowZ(int x, int y, int z) { return flow(x, y, z, 2); }

	private float flow(int x, int y, int z, int axis) {
		Cell c = cells.get(pack(x, y, z));
		return c == null ? 0 : c.flow[axis] - c.flow[axis + 1];
	}

	/** Pours water. Returns how much of it found a place. */
	public float add(int x, int y, int z, float amount) {
		if (amount <= 0) return 0;
		Kind kind = terrain.at(x, y, z);
		if (kind == Kind.SINK) {
			drained += amount;
			return amount;
		}
		Cell c = kind == Kind.SOLID ? null : reach(x, y, z);
		if (c == null) return 0;
		c.volume += amount;
		return amount;
	}

	/** Takes water out. Returns how much there was, up to {@code amount}. */
	public float take(int x, int y, int z, float amount) {
		Cell c = cells.get(pack(x, y, z));
		if (c == null) return 0;
		float taken = Math.min(amount, c.volume);
		c.volume -= taken;
		return taken;
	}

	public void clear() {
		cells.keySet().forEach(removed::add);
		cells.clear();
	}

	private Cell reach(int x, int y, int z) {
		long key = pack(x, y, z);
		Cell c = cells.get(key);
		if (c != null) return c;
		if (cells.size() >= MAX_CELLS) return null;
		c = new Cell(x, y, z);
		cells.put(key, c);
		look(c);
		terrain.wet(x, y, z);
		return c;
	}

	private void look(Cell c) {
		c.below = terrain.at(c.x, c.y - 1, c.z);
		c.above = terrain.at(c.x, c.y + 1, c.z);
		for (int d = 0; d < 4; d++) c.sides[d] = terrain.at(c.x + DX[d], c.y, c.z + DZ[d]);
	}

	public void step() {
		time++;
		order.clear();
		order.addAll(cells.values());
		for (Cell c : order) if ((time + c.x * 3 + c.z * 7 & 0x7FFFFFFF) % REFRESH == 0) refresh(c);
		// From the bottom up, so a column falls as a whole.
		order.sort((a, b) -> Integer.compare(a.y, b.y));
		for (Cell c : order) fall(c);
		for (Cell c : order) aim(c);
		for (Cell c : order) run(c);
		for (Cell c : order) c.volume += take(c);
		for (Cell c : List.copyOf(cells.values())) settle(c);
	}

	/** The world may have changed around it. Water caught inside a new block is pushed out upwards, or lost. */
	private void refresh(Cell c) {
		look(c);
		Kind here = terrain.at(c.x, c.y, c.z);
		if (here == Kind.OPEN) return;
		Cell up = here == Kind.SOLID && c.above == Kind.OPEN ? reach(c.x, c.y + 1, c.z) : null;
		if (up != null) up.volume += c.volume;
		else drained += c.volume;
		c.volume = 0;
	}

	private void fall(Cell c) {
		if (c.volume <= 0 || c.below == Kind.SOLID) return;
		if (c.below == Kind.SINK) {
			drained += c.volume;
			c.volume = 0;
			return;
		}
		Cell under = reach(c.x, c.y - 1, c.z);
		if (under == null) return;
		float down = Math.min(c.volume, Math.max(0, 1 - under.volume));
		under.volume += down;
		c.volume -= down;
	}

	private boolean stands(Cell c) {
		if (c.below == Kind.SOLID) return true;
		Cell under = cells.get(pack(c.x, c.y - 1, c.z));
		return under != null && under.volume >= FULL;
	}

	/** Decides how much leaves through each side, looking at the heights of this moment only. */
	private void aim(Cell c) {
		if (c.volume <= FILM || !stands(c)) {
			java.util.Arrays.fill(c.flow, 0);
			return;
		}
		float sum = 0;
		for (int d = 0; d < 4; d++) {
			float there = 0;
			if (c.sides[d] == Kind.SOLID) {
				c.flow[d] = 0;
				continue;
			}
			Cell side = cells.get(pack(c.x + DX[d], c.y, c.z + DZ[d]));
			if (side != null) there = side.volume;
			c.flow[d] = Math.max(0, c.flow[d] * KEEP + PULL * (c.volume - there));
			sum += c.flow[d];
		}
		float most = c.volume - FILM * 0.5f;
		if (sum > most) for (int d = 0; d < 4; d++) c.flow[d] *= most / sum;
	}

	private void run(Cell c) {
		for (int d = 0; d < 4; d++) {
			float out = c.flow[d];
			if (out <= 0) continue;
			if (c.sides[d] == Kind.SINK) drained += out;
			else {
				Cell side = reach(c.x + DX[d], c.y, c.z + DZ[d]);
				if (side == null) {
					c.flow[d] = 0;
					continue;
				}
				// A cell that was born in this step is not in the list, so it takes its share right away.
				side.change += out;
			}
			c.change -= out;
		}
	}

	private static float take(Cell c) {
		float change = c.change;
		c.change = 0;
		return change;
	}

	private void settle(Cell c) {
		c.volume += take(c);
		Cell up = cells.get(pack(c.x, c.y + 1, c.z));
		if (c.volume > 1 && c.above == Kind.OPEN && (up != null || (up = reach(c.x, c.y + 1, c.z)) != null)) {
			up.volume += c.volume - 1;
			c.volume = 1;
		}
		if (up == null) {
			float dry = Math.min(c.volume, c.volume < FILM * 1.5f ? DRYING + FILM_DRYING : DRYING);
			c.volume -= dry;
			dried += dry;
		}
		if (c.volume < GONE) {
			dried += c.volume;
			long key = pack(c.x, c.y, c.z);
			cells.remove(key);
			if (c.sent > 0) removed.add(key);
		}
	}

	private static int level(Cell c) { return Math.clamp(Math.round(c.volume * LEVELS), 1, 255); }

	/** Reports what has changed since the last call. */
	public void changes(Change to) {
		for (long key : removed) if (!cells.containsKey(key)) to.set(key, 0);
		removed.clear();
		for (var e : cells.long2ObjectEntrySet()) {
			Cell c = e.getValue();
			int level = level(c);
			if (c.sent > 0 && Math.abs(level - c.sent) < 2) continue;
			c.sent = level;
			to.set(e.getLongKey(), level);
		}
	}

	/** Reports every cell, for someone who knows none. */
	public void everything(Change to) { for (var e : cells.long2ObjectEntrySet()) to.set(e.getLongKey(), level(e.getValue())); }

	public interface Visit { void cell(int x, int y, int z, float volume); }

	public void forEach(Visit visit) { for (Cell c : cells.values()) visit.cell(c.x, c.y, c.z, c.volume); }
}
