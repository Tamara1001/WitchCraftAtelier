package dev.tamara1001.witchcraft.water;

import dev.tamara1001.witchcraft.spell.Spell;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * One stream of a water spell: the arc that the water draws until it lands. The server uses it to push and to pour,
 * the client to draw it, and both get the same curve from the same {@link Spell}.
 *
 * @param points where the water is after 0, 1, 2... ticks of flight, counting from {@code from}
 * @param hit where it lands, or null while it is still in the air
 */
public record WaterJet(List<Vec3> points, int from, BlockHitResult hit) {
	private static final double GRAVITY = 0.022;
	private static final int MAX_FLIGHT = 60;

	public static boolean flows(Spell s) {
		return s.element() == dev.tamara1001.witchcraft.spell.Element.WATER && switch (s.form()) {
			case JET, LANCE, FAN, BURST -> true;
			default -> false;
		};
	}

	public static int strands(Spell s) {
		return switch (s.form()) {
			case FAN, BURST -> 5;
			default -> 1;
		};
	}

	/** Ticks during which the seal gives water. */
	public static int pouring(Spell s) { return s.form() == Spell.Form.BURST ? s.duration() / 2 : s.duration(); }

	public static double width(Spell s, double flight) {
		double base = Math.clamp(s.radius() * 0.75 + 0.07 * s.power(), 0.12, 0.7) * (s.form() == Spell.Form.LANCE ? 0.75 : s.form() == Spell.Form.JET ? 1 : 0.6);
		return base * (0.8 + Math.min(1.3, flight * (0.02 + s.spread() * 0.16)));
	}

	private static Vec3 velocity(Spell s, int strand) {
		Vec3 out = switch (s.form()) {
			case FAN -> s.side().scale((strand - 2) * 0.5 * s.spread());
			case BURST -> strand == 0 ? Vec3.ZERO : s.side().scale(Math.cos(strand * Math.PI / 2) * s.spread()).add(s.lift().scale(Math.sin(strand * Math.PI / 2) * s.spread()));
			default -> Vec3.ZERO;
		};
		return s.direction().add(out).normalize().scale(s.speed() * (s.form() == Spell.Form.BURST ? 0.6 : 1));
	}

	public static Vec3 at(Spell s, int strand, double flight) {
		return s.origin().add(velocity(s, strand).scale(flight)).add(0, -GRAVITY * 0.5 * flight * flight, 0);
	}

	public static WaterJet trace(Level level, Spell s, int strand, int age) {
		// Once the seal stops, the last of the water is still on its way.
		int from = Math.max(0, age - pouring(s)), to = Math.min(MAX_FLIGHT, age);
		List<Vec3> points = new ArrayList<>();
		if (from >= to) return new WaterJet(points, from, null);
		Vec3 last = at(s, strand, from);
		points.add(last);
		for (int t = from + 1; t <= to; t++) {
			Vec3 next = at(s, strand, t);
			BlockHitResult hit = level.clip(new ClipContext(last, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
			if (hit.getType() != HitResult.Type.MISS) {
				points.add(hit.getLocation());
				return new WaterJet(points, from, hit);
			}
			points.add(next);
			last = next;
		}
		return new WaterJet(points, from, null);
	}
}
