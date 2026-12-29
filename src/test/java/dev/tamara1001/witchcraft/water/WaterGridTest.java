package dev.tamara1001.witchcraft.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamara1001.witchcraft.water.WaterGrid.Kind;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WaterGridTest {
	/** Solid ground below y = 0. */
	private static final WaterGrid.Terrain PLAIN = (x, y, z) -> y < 0 ? Kind.SOLID : Kind.OPEN;

	private static void steps(WaterGrid grid, int count) { for (int i = 0; i < count; i++) grid.step(); }

	private static void assertConserved(double poured, WaterGrid grid) {
		assertEquals(poured, grid.total() + grid.dried() + grid.drained(), 0.02 + poured * 1e-3);
	}

	@Test
	void nothingIsCreatedOrLost() {
		var grid = new WaterGrid(PLAIN);
		double poured = 0;
		for (int i = 0; i < 200; i++) {
			poured += grid.add(0, 6, 0, 0.3f);
			grid.step();
			assertConserved(poured, grid);
		}
		assertTrue(grid.total() > poured * 0.5, "most of it should still be there");
	}

	@Test
	void itFallsToTheGround() {
		var grid = new WaterGrid(PLAIN);
		grid.add(3, 12, -4, 1);
		steps(grid, 40);
		grid.forEach((x, y, z, v) -> assertEquals(0, y));
	}

	@Test
	void aPoolLevelsOut() {
		// A closed box of 6 by 6.
		var grid = new WaterGrid((x, y, z) -> y < 0 || x < 0 || z < 0 || x > 5 || z > 5 ? Kind.SOLID : Kind.OPEN);
		for (int i = 0; i < 18; i++) grid.add(0, i, 0, 1);
		steps(grid, 400);
		float low = 9, high = 0;
		for (int x = 0; x < 6; x++)
			for (int z = 0; z < 6; z++) {
				low = Math.min(low, grid.volume(x, 0, z));
				high = Math.max(high, grid.volume(x, 0, z));
			}
		assertTrue(high - low < 0.05, "from " + low + " to " + high);
	}

	@Test
	void aHoleFillsAndOverflows() {
		var grid = new WaterGrid((x, y, z) -> y < -1 || y == -1 && (x != 0 || z != 0) ? Kind.SOLID : Kind.OPEN);
		for (int i = 0; i < 30; i++) {
			grid.add(0, 0, 0, 0.2f);
			grid.step();
		}
		assertTrue(grid.volume(0, -1, 0) > 0.95);
		assertTrue(grid.size() > 5, "the rest runs over the edge");
		assertConserved(6, grid);
	}

	@Test
	void aThinWallHoldsIt() {
		// A tank with walls three blocks high and one thick, filled to the top.
		var grid = new WaterGrid((x, y, z) -> y < 0 || y < 3 && (Math.abs(x) == 3 && Math.abs(z) <= 3 || Math.abs(z) == 3 && Math.abs(x) <= 3) ? Kind.SOLID : Kind.OPEN);
		for (int i = 0; i < 140; i++) {
			grid.add(0, 3, 0, 0.5f);
			grid.step();
		}
		steps(grid, 200);
		grid.forEach((x, y, z, v) -> assertTrue(Math.abs(x) < 3 && Math.abs(z) < 3, "water at " + x + " " + y + " " + z));
		assertConserved(70, grid);
	}

	@Test
	void aBlockPutInTheWaterPushesItOut() {
		var blocked = new java.util.HashSet<Long>();
		var grid = new WaterGrid((x, y, z) -> y < 0 || x < 0 || z < 0 || x > 3 || z > 3 || blocked.contains(WaterGrid.pack(x, y, z)) ? Kind.SOLID : Kind.OPEN);
		for (int i = 0; i < 8; i++) grid.add(1, i, 1, 1);
		steps(grid, 200);
		blocked.add(WaterGrid.pack(2, 0, 2));
		steps(grid, 200);
		assertEquals(0, grid.volume(2, 0, 2));
		assertEquals(0, grid.drained(), 1e-6);
		assertConserved(8, grid);
	}

	@Test
	void aSinkTakesIt() {
		var grid = new WaterGrid((x, y, z) -> y < 0 ? Kind.SOLID : x > 2 ? Kind.SINK : Kind.OPEN);
		for (int i = 0; i < 20; i++) grid.add(2, 0, 0, 0.5f);
		steps(grid, 60);
		assertTrue(grid.drained() > 1);
		assertConserved(10, grid);
	}

	@Test
	void puddlesDry() {
		var grid = new WaterGrid(PLAIN);
		grid.add(0, 0, 0, 1);
		steps(grid, 4000);
		assertEquals(0, grid.size());
		assertEquals(1, grid.dried(), 0.01);
	}

	@Test
	void clientsEndUpWithTheSameWater() {
		var grid = new WaterGrid(PLAIN);
		Map<Long, Integer> seen = new HashMap<>();
		for (int i = 0; i < 300; i++) {
			if (i < 60) grid.add(-5, 3, 7, 0.4f);
			grid.step();
			grid.changes((cell, level) -> {
				if (level == 0) seen.remove(cell);
				else seen.put(cell, level);
			});
		}
		assertEquals(grid.size(), seen.size());
		Map<Long, Integer> late = new HashMap<>();
		grid.everything(late::put);
		assertEquals(seen.keySet(), late.keySet(), "whoever arrives late sees the same cells");
		seen.forEach((cell, level) -> assertEquals(level / (float) WaterGrid.LEVELS, grid.volume(WaterGrid.x(cell), WaterGrid.y(cell), WaterGrid.z(cell)), 0.02f));
	}

	@Test
	void aFloodStaysWithinItsLimits() {
		var grid = new WaterGrid(PLAIN);
		double poured = 0;
		long start = System.nanoTime();
		for (int i = 0; i < 400; i++) {
			poured += grid.add(0, 2, 0, 1);
			grid.step();
		}
		double ms = (System.nanoTime() - start) / 400e6;
		assertTrue(grid.size() <= WaterGrid.MAX_CELLS);
		assertConserved(poured, grid);
		System.out.printf("flood: %d cells, %.2f ms per step%n", grid.size(), ms);
		assertTrue(ms < 10, ms + " ms per step");
	}
}
