package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.world.Terrain.Zone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TerrainTest {
	@Test
	void zonesDoNotOverlap() {
		for (Zone a : Zone.values()) for (Zone b : Zone.values())
			if (a.ordinal() < b.ordinal()) assertTrue(a.from(b.x, b.z) >= a.radius + b.radius - 7, a + " and " + b);
	}

	@Test
	void openZonesAreFlatInTheMiddle() {
		for (Zone zone : new Zone[] {Zone.PLAZA, Zone.CISTERN, Zone.FIRE, Zone.WIND, Zone.CASTLE})
			for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) assertTrue(Math.abs(Terrain.ground(zone.x + x, zone.z + z)) <= 1, zone + " " + x + " " + z);
	}

	@Test
	void pathsCanBeWalked() {
		for (int[] p : Terrain.PATHS) {
			int last = Terrain.ground(p[0], p[1]);
			for (int i = 1; i <= 200; i++) {
				int h = Terrain.ground((int) Math.round(p[0] + (p[2] - p[0]) * i / 200.0), (int) Math.round(p[1] + (p[3] - p[1]) * i / 200.0));
				assertTrue(Math.abs(h - last) <= 1, "step of " + (h - last) + " on the way to " + p[2] + ", " + p[3]);
				last = h;
			}
		}
	}
}
