package dev.tamara1001.witchcraft.mob;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuddyPoseTest {
	@Test
	void restsOnFourFeetAboutAThirdOfTheTime() {
		for (int seed = 1; seed < 40; seed++) {
			int rests = 0;
			for (int bout = 0; bout < 2000; bout++) if (BuddyPose.rests(bout, seed)) rests++;
			assertEquals(0.3, rests / 2000.0, 0.08, "seed " + seed);
		}
	}

	@Test
	void everyoneSeesTheSamePose() {
		boolean changes = false;
		for (int bout = 0; bout < 50; bout++) {
			assertEquals(BuddyPose.rests(bout, 7), BuddyPose.rests(bout, 7));
			changes |= BuddyPose.rests(bout, 7) != BuddyPose.rests(bout, 8);
		}
		assertTrue(changes, "two of them should not move in step");
	}
}
