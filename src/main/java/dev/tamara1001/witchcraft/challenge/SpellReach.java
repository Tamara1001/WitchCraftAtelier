package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.water.WaterJet;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Whether the magic of a spell is passing through a place. It only looks at the numbers of the spell, not at how it is drawn. */
final class SpellReach {
	private SpellReach() {}

	/** {@code foot} is the ground under a twister, which depends on the terrain. */
	static boolean touches(Level level, Spell s, int age, AABB box, Vec3 foot) {
		if (WaterJet.flows(s)) {
			// Water falls in an arc, and stops at the first thing it meets.
			for (int i = 0; i < WaterJet.strands(s); i++) for (Vec3 p : WaterJet.trace(level, s, i, age).points()) if (near(box, p, s.radius() + 0.6)) return true;
			return false;
		}
		switch (s.form()) {
			case HOLD: return near(box, s.orbCenter(), s.orbRadius() + 1.5);
			case ORB: return near(box, s.orbAt(age), s.orbRadius() + 0.8);
			case PULL: return near(box, s.origin(), 3 + 3 * s.power());
			case VORTEX:
				for (int i = 0; i <= 6; i++) if (near(box, foot.add(0, s.vortexHeight() * i / 6, 0), s.vortexRadius(i / 6f) + 1)) return true;
				return false;
			default:
				double front = s.front(age);
				for (double d = 0; d <= front; d += 0.5) if (near(box, s.origin().add(s.direction().scale(d)), s.radius() + 0.5 + d * s.spread())) return true;
				return false;
		}
	}

	private static boolean near(AABB box, Vec3 at, double radius) { return box.distanceToSqr(at) <= radius * radius; }
}
