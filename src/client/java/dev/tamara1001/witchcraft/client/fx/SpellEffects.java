package dev.tamara1001.witchcraft.client.fx;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.client.fx.SpellParticle.Shape;
import dev.tamara1001.witchcraft.net.ImpactPayload;
import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.spell.Spells;
import dev.tamara1001.witchcraft.water.WaterJet;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What spells look like. It follows the same {@link Spell} as the physics of the server. */
public final class SpellEffects {
	private static final int[] SMOKE = {0x8A6A5A, 0x5A4C50, 0x443C44, 0x3A343C};
	/** The flame sprites already go from a white core to an orange edge; this only cools them down. */
	private static final int[] HEAT = {0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFF4E0, 0xFFE0C0, 0xF0A888, 0xB86858};
	private static final int[] FOAM = {0xFFFFFF, 0xD8F4FF, 0x9FE3FF};
	private static final int[] DUST = {0xE2CFA6, 0xBFA57C, 0x94795A};
	private static final int[] SPARKLE = {0xFFFFFF, 0xFFFFFF, 0xC4F5FF};

	private static final List<Running> RUNNING = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static ClientLevel level;

	private static final class Running {
		final Spell spell;
		int age;

		Running(Spell spell) { this.spell = spell; }
	}

	private SpellEffects() {}

	public static void register() {
		ParticleProviderRegistry.getInstance().register(ModContent.SPELL_PARTICLE, sprites -> {
			SpellParticle.sprites = sprites;
			return (type, level, x, y, z, xd, yd, zd, random) -> null;
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(GroundWave::submit);
		LevelRenderEvents.COLLECT_SUBMITS.register(WaterSurface::submit);
		LevelRenderEvents.COLLECT_SUBMITS.register(WaterShapes::submit);
		ClientTickEvents.END_CLIENT_TICK.register(game -> {
			enter(game.level);
			if (level == null || game.isPaused()) return;
			CameraShake.tick();
			GroundWave.tick(level);
			WaterSurface.tick(level);
			WaterShapes.tick(level);
			RUNNING.removeIf(r -> !tick(r));
			for (var entity : level.entitiesForRendering()) if (entity instanceof DebrisEntity debris) trail(debris);
		});
	}

	/** Nothing from one level may be seen in the next. */
	static void enter(ClientLevel now) {
		if (now == level) return;
		level = now;
		clear();
	}

	public static void clear() {
		RUNNING.clear();
		GroundWave.clear();
		WaterShapes.clear();
		WaterSurface.clear();
	}

	public static void start(Spell spell) {
		RUNNING.add(new Running(spell));
		WaterShapes.start(spell);
		// The seal opens: a ring of sparks and a flash.
		for (int i = 0; i < 28; i++) {
			double a = Math.PI * 2 * i / 28;
			Vec3 out = spell.right().scale(Math.cos(a)).add(spell.up().scale(Math.sin(a)));
			SpellParticle.spawn(Shape.SPARK, spell.origin().add(out.scale(spell.radius())), out.scale(0.05 + RANDOM.nextDouble() * 0.08).add(spell.direction().scale(0.04)))
				.ramp(spell.element().ramp[0], spell.element().ramp[1], spell.element().ramp[2]).life(10 + RANDOM.nextInt(8)).size(0.07, -0.02).lit();
		}
		glow(spell.element(), spell.origin().add(spell.direction().scale(0.1)), 0.7 + spell.radius() * 2, 8);
		if (spell.element() != Element.LIGHT) shake(spell.origin(), 0.25f * spell.power());
	}

	private static boolean tick(Running r) {
		Spell s = r.spell;
		int age = r.age++;
		if (age >= s.duration()) return false;
		switch (s.form()) {
			case HOLD -> sphere(s, age, s.orbCenter(), Vec3.ZERO);
			case ORB -> {
				Vec3 at = s.orbAt(age);
				if (level.getBlockState(BlockPos.containing(at)).blocksMotion()) return false;
				sphere(s, age, at, s.orbAt(age + 1).subtract(at));
			}
			case PULL -> pull(s);
			case VORTEX -> vortex(s, age);
			case WALL -> wall(s, age);
			default -> {
				if (s.element() == Element.EARTH && s.crush() <= 0.05f) spikes(s, age);
				else if (s.element() == Element.FIRE) blaze(s, age);
				else if (!WaterJet.flows(s)) flow(s, age);
			}
		}
		if (age % 2 == 0 && s.form() != Spell.Form.VORTEX) glow(s.element(), s.origin().add(s.direction().scale(0.15)), 0.35 + s.radius() * 1.6, 4);
		return true;
	}

	// ---------------------------------------------------------------- shapes

	private static void flow(Spell s, int age) {
		if (s.form() == Spell.Form.BURST && age > s.duration() / 2 || s.crush() > 0.05f && age > 18) return;
		int count = amount(s.form() == Spell.Form.LANCE ? 26 + 14 * s.power() : 20 + 18 * s.power());
		double life = Math.min(34, s.reach() / s.speed() * 1.15);
		Vec3 side = s.side(), lift = s.lift();
		for (int i = 0; i < count; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = Math.sqrt(RANDOM.nextDouble());
			Vec3 out = side.scale(Math.cos(a) * d).add(lift.scale(Math.sin(a) * d));
			Vec3 from = s.origin().add(out.scale(s.radius() * 0.7));
			double speed = s.speed() * (0.65 + RANDOM.nextDouble() * 0.5);
			Vec3 v = s.direction().add(out.scale(s.spread() * 1.1)).normalize().scale(speed);
			if (s.weave() > 0.05f) {
				// Woven flow: the particles wind around the axis.
				double turns = 0.25 + 0.35 * s.weave(), wide = s.radius() * 0.6;
				double strand = Math.PI * 2 * (i % 3) / 3 + age * 0.3;
				from = s.origin().add(s.direction().scale(RANDOM.nextDouble() * speed));
				Vec3 start = from;
				body(s.element(), from, Vec3.ZERO, life, 1).path(t -> {
					double angle = strand + t * turns, r = wide + t * speed * (s.spread() * 0.6 + 0.04);
					return start.add(s.direction().scale(t * speed)).add(side.scale(Math.cos(angle) * r)).add(lift.scale(Math.sin(angle) * r));
				});
			} else body(s.element(), from, v, life * (0.7 + RANDOM.nextDouble() * 0.4), 0.8 + 0.25 * s.power());
		}
		if (s.power() > 1.4f && age % 3 == 0) shake(s.origin(), 0.12f * s.power());
	}

	/** A flamethrower: a white core by the seal, tongues that lick around it, and smoke and embers where it ends. */
	private static void blaze(Spell s, int age) {
		if (s.form() == Spell.Form.BURST && age > s.duration() / 2) return;
		double life = Math.min(26, s.reach() / s.speed() * 1.1), size = 0.7 + 0.3 * s.power();
		Vec3 side = s.side(), lift = s.lift();
		// It breathes, so it doesn't look like a hose.
		double breath = 1 + 0.18 * Math.sin(age * 0.9) + 0.12 * Math.sin(age * 0.37);
		for (int i = amount(16 + 13 * s.power()); i > 0; i--) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = Math.sqrt(RANDOM.nextDouble());
			Vec3 out = side.scale(Math.cos(a) * d).add(lift.scale(Math.sin(a) * d));
			// The middle runs faster and lasts longer than the edges.
			double speed = s.speed() * (1.1 - 0.45 * d) * breath;
			Vec3 v = s.direction().add(out.scale(s.spread() * 0.9)).normalize().scale(speed);
			tongue(s.origin().add(out.scale(s.radius() * 0.55)).add(v.scale(RANDOM.nextDouble())), v, life * (1.05 - 0.45 * d) * (0.8 + RANDOM.nextDouble() * 0.3), size);
		}
		for (int i = 0; i < 3; i++) {
			double far = RANDOM.nextDouble() * 0.45 * Math.min(s.reach(), age * s.speed());
			glow(Element.FIRE, s.origin().add(s.direction().scale(far)), 0.5 + 0.25 * s.power() + far * s.spread(), 4);
		}
		double front = s.front(age);
		for (int i = amount(2 + 2 * s.power()); i > 0; i--) {
			Vec3 at = s.origin().add(s.direction().scale(front * (0.55 + RANDOM.nextDouble() * 0.45))).add(randomDirection().scale(front * s.spread() * 0.7));
			smoke(at, s.direction().scale(0.06), size);
			ember(at, s.direction().scale(s.speed() * 0.35).add(randomDirection().scale(0.08)));
		}
		if (s.power() > 1.4f && age % 3 == 0) shake(s.origin(), 0.12f * s.power());
	}

	private static SpellParticle tongue(Vec3 at, Vec3 v, double life, double k) {
		return SpellParticle.spawn(Shape.FLAME, at, v).ramp(HEAT).life(life).size((0.1 + RANDOM.nextDouble() * 0.14) * k, (0.2 + RANDOM.nextDouble() * 0.36) * k).fall(-0.012).drag(0.92).sway(0.016).streams().lit();
	}

	private static void smoke(Vec3 at, Vec3 v, double k) {
		SpellParticle.spawn(Shape.SMOKE, at, v.add(0, 0.04, 0)).ramp(SMOKE).life(28 + RANDOM.nextInt(24)).size(0.28 * k, 0.6 * k).fall(-0.002).drag(0.94).sway(0.006);
	}

	private static void ember(Vec3 at, Vec3 v) {
		SpellParticle.spawn(Shape.MOTE, at, v).ramp(0xFFF2B0, 0xFFC04A, 0xFF7A22, 0xC23C18).life(24 + RANDOM.nextInt(30)).size(0.035, 0).fall(0.004).drag(0.96).sway(0.02).solid().lit();
	}

	private static void sphere(Spell s, int age, Vec3 center, Vec3 moving) {
		double r = s.orbRadius() * Math.min(1, (age + 3) / (double) Spell.ORB_CHARGE);
		int count = amount(16 + 14 * s.power());
		for (int i = 0; i < count; i++) {
			// Each particle keeps its own tilted orbit around the centre.
			Vec3 axis = randomDirection(), start = axis.cross(randomDirection()).normalize(), other = axis.cross(start);
			double turn = 0.22 + RANDOM.nextDouble() * 0.2, phase = RANDOM.nextDouble() * 6.28, wide = r * (0.72 + RANDOM.nextDouble() * 0.32);
			body(s.element(), center, Vec3.ZERO, 9 + RANDOM.nextInt(6), 0.75).path(t -> center.add(moving.scale(t))
				.add(start.scale(Math.cos(phase + t * turn) * wide)).add(other.scale(Math.sin(phase + t * turn) * wide)));
		}
		glow(s.element(), center, r * 1.9, 3);
		if (moving.lengthSqr() > 0) for (int i = amount(6); i > 0; i--) body(s.element(), center.add(randomDirection().scale(r * 0.6)), moving.scale(-0.1), 16, 1);
	}

	private static void pull(Spell s) {
		Vec3 mouth = s.origin().add(s.direction().scale(0.2));
		double reach = 3 + 3 * s.power();
		for (int i = amount(12 + 8 * s.power()); i > 0; i--) {
			Vec3 from = mouth.add(s.direction().scale(reach * (0.4 + RANDOM.nextDouble() * 0.6))).add(randomDirection().scale(reach * 0.55));
			Vec3 way = from.subtract(mouth);
			double life = 16 + RANDOM.nextInt(12), twist = 1.6 + RANDOM.nextDouble();
			Vec3 a = way.cross(s.direction()).lengthSqr() < 1e-3 ? s.side() : way.cross(s.direction()).normalize();
			body(s.element(), from, Vec3.ZERO, life, 0.8).path(t -> {
				double k = Math.min(1, t / life), left = 1 - k * k;
				return mouth.add(way.scale(left)).add(a.scale(Math.sin(k * Math.PI) * twist));
			});
		}
	}

	private static void vortex(Spell s, int age) {
		double height = s.vortexHeight();
		Vec3 foot = Spells.ground(level, s.vortexAt(age));
		int count = amount(34 + 22 * s.power());
		for (int i = 0; i < count; i++) {
			double life = 18 + RANDOM.nextInt(14), start = RANDOM.nextDouble() * 0.5, phase = Math.PI * 2 * (i % 4) / 4 + age * 0.55 + RANDOM.nextDouble() * 0.7;
			double thick = 0.85 + RANDOM.nextDouble() * 0.3;
			body(s.element(), foot, Vec3.ZERO, life, 0.9 + start).path(t -> {
				double h = Math.min(1, start + t / life * (1 - start));
				Vec3 now = s.vortexAt(age + t);
				double r = s.vortexRadius((float) h) * thick, angle = phase + t * (0.62 - 0.25 * h);
				return new Vec3(now.x + Math.cos(angle) * r, foot.y + h * height, now.z + Math.sin(angle) * r);
			});
		}
		for (int i = amount(6); i > 0; i--) {
			double a = RANDOM.nextDouble() * 6.28;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			dust(foot.add(out.scale(s.vortexRadius(0.1f))).add(0, 0.1, 0), out.scale(0.12).add(0, 0.06, 0), 1.1);
		}
		groundDebris(foot, 4, s.vortexRadius(0.2f));
		glow(s.element(), foot.add(0, height * 0.35, 0), 1.6 + s.power(), 3);
		if (age % 3 == 0) shake(foot, 0.16f * s.power());
	}

	private static void spikes(Spell s, int age) {
		double far = s.form() == Spell.Form.BURST ? 2 + age * 0.4 : 1.5 + age * 0.55;
		if (far > s.reach()) return;
		Vec3 along = s.ground();
		double wide = s.form() == Spell.Form.BURST ? Math.PI : s.form() == Spell.Form.FAN ? 0.9 : 0.15;
		for (int i = 0; i < 3; i++) {
			double a = Math.atan2(along.z, along.x) + (RANDOM.nextDouble() * 2 - 1) * wide;
			erupt(Spells.ground(level, s.origin().add(Math.cos(a) * far, 0, Math.sin(a) * far)), 0.8);
		}
	}

	private static void wall(Spell s, int age) {
		if (age > 24) return;
		Vec3 along = s.ground(), across = new Vec3(-along.z, 0, along.x);
		double half = 2.5 + 1.6 * s.power();
		for (int i = 0; i < 4; i++)
			erupt(Spells.ground(level, s.origin().add(along.scale(4)).add(across.scale((RANDOM.nextDouble() * 2 - 1) * half)).add(0, -2, 0)), 0.7);
	}

	// ---------------------------------------------------------------- impacts

	public static void impact(ImpactPayload p) {
		if (Minecraft.getInstance().level == null) return;
		Element e = p.element();
		float power = p.power();
		for (int i = amount(55 * Math.sqrt(power)); i > 0; i--) {
			Vec3 out = randomDirection();
			body(e, p.at().add(out.scale(0.3)), out.scale((0.12 + RANDOM.nextDouble() * 0.38) * Math.sqrt(power)).add(0, 0.06, 0), 16 + RANDOM.nextInt(16), 1.2 + 0.4 * power);
		}
		// A low ring of dust that runs along the ground.
		Vec3 ground = Spells.ground(Minecraft.getInstance().level, p.at());
		if (p.at().y - ground.y < 4) {
			int ring = amount(36);
			for (int i = 0; i < ring; i++) {
				double a = Math.PI * 2 * i / ring;
				Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
				if (e == Element.WATER) drop(ground.add(out.scale(0.5)).add(0, 0.2, 0), out.scale(0.12 + 0.05 * power).add(0, 0.2 + RANDOM.nextDouble() * 0.12, 0), 1);
				else dust(ground.add(out.scale(0.6)).add(0, 0.15, 0), out.scale(0.3 + 0.12 * power).add(0, 0.03, 0), 1 + 0.4 * power);
			}
			// The ground jumps under a blow; under water it would only stick out of the puddle.
			if (e != Element.WATER) {
				groundDebris(ground, (int) (30 * power), 1.2 + power);
				GroundWave.start(Minecraft.getInstance().level, ground, power);
			}
		}
		glow(e, p.at(), 2 + 2.2 * power, 7);
		if (e != Element.LIGHT) shake(p.at(), 0.9f * power);
	}

	private static void erupt(Vec3 at, double k) {
		groundDebris(at, 10, 0.5);
		for (int i = amount(4); i > 0; i--) dust(at.add(0, 0.2, 0), randomDirection().scale(0.12).add(0, 0.12, 0), 1.3 * k);
		for (int i = amount(3); i > 0; i--) body(Element.EARTH, at.add(0, 0.3, 0), randomDirection().scale(0.16).add(0, 0.32, 0), 26, k);
	}

	private static void trail(DebrisEntity debris) {
		if (debris.getDeltaMovement().lengthSqr() < 0.02) return;
		Vec3 at = debris.position().add(0, 0.35, 0);
		if (debris.burning()) body(Element.FIRE, at, randomDirection().scale(0.03), 14, 1.1);
		else if (RANDOM.nextInt(3) == 0) dust(at, randomDirection().scale(0.02), 0.9);
	}

	/** Shakes the camera less the further it is. */
	private static void shake(Vec3 at, float degrees) {
		var player = Minecraft.getInstance().player;
		double d = player == null ? 99 : player.position().distanceTo(at);
		if (d < 40) CameraShake.add((float) (degrees * Math.pow(1 - d / 40, 1.5)));
	}

	// ---------------------------------------------------------------- particles of each element

	private static SpellParticle body(Element e, Vec3 at, Vec3 v, double life, double k) {
		return switch (e) {
			case FIRE -> {
				if (RANDOM.nextInt(6) == 0) ember(at, v.scale(1.15).add(0, 0.03, 0));
				if (RANDOM.nextInt(9) == 0) smoke(at, v.scale(0.6), 0.8 * k);
				yield tongue(at, v, life, 0.65 * k);
			}
			case WATER -> RANDOM.nextInt(4) == 0
				? SpellParticle.spawn(Shape.MIST, at, v).ramp(FOAM).life(life * 0.7).size(0.14 * k, 0.3 * k).fall(0.008)
				: SpellParticle.spawn(Shape.DROP, at, v).ramp(pick(e.ramp, 0, 3)).life(life * 1.4).size(0.05 * k + RANDOM.nextDouble() * 0.07, 0).fall(0.02).drag(0.97).streams().splashes();
			case WIND -> RANDOM.nextInt(3) > 0
				? SpellParticle.spawn(Shape.CRESCENT, at, v).ramp(e.ramp[0], e.ramp[1], e.ramp[2], e.ramp[3]).life(life).size(0.2 * k, 0.3 * k).drag(0.96).spin(0.35).lit()
				: SpellParticle.spawn(Shape.MOTE, at, v.scale(1.1)).ramp(e.ramp[0], e.ramp[1], e.ramp[2]).life(life).size(0.035, 0).drag(0.97).lit();
			case EARTH -> RANDOM.nextInt(3) == 0
				? SpellParticle.spawn(Shape.SMOKE, at, v.scale(0.8)).ramp(DUST).life(life).size(0.2 * k, 0.35 * k)
				: SpellParticle.spawn(Shape.SHARD, at, v).ramp(pick(e.ramp, 0, 3)).life(life * 1.5).size(0.08 * k + RANDOM.nextDouble() * 0.09, 0).fall(0.03).drag(0.98).spin(0.3).solid();
			case CRYSTAL -> RANDOM.nextInt(3) == 0
				? SpellParticle.spawn(Shape.SPARK, at, v.scale(0.8)).ramp(SPARKLE).life(life).size(0.09 * k, 0).lit()
				: SpellParticle.spawn(Shape.SHARD, at, v).ramp(pick(e.ramp, 0, 4)).life(life * 1.3).size(0.11 * k + RANDOM.nextDouble() * 0.1, 0).fall(0.012).drag(0.97).spin(0.25).solid().lit();
			case LIGHT -> RANDOM.nextInt(4) == 0
				? SpellParticle.spawn(Shape.SPARK, at, v).ramp(e.ramp[0], e.ramp[1], e.ramp[2]).life(life).size(0.1 * k, 0).lit()
				: SpellParticle.spawn(Shape.MOTE, at, v).ramp(e.ramp).life(life * 1.4).size(0.07 * k, 0).fall(-0.002).drag(0.95).lit();
		};
	}

	/** Drops that jump off where water lands, with a bit of mist. */
	static void splash(Vec3 at, Vec3 way, Vec3 face, double k) {
		Vec3 back = way.subtract(face.scale(1.5 * way.dot(face)));
		for (int i = amount(4 + 5 * k); i > 0; i--) {
			Vec3 v = back.scale(0.1 + RANDOM.nextDouble() * 0.16).add(randomDirection().scale(0.14 + 0.07 * k)).add(face.scale(0.08 + RANDOM.nextDouble() * 0.14));
			drop(at.add(face.scale(0.1)), v, k);
		}
		for (int i = amount(2 * k); i > 0; i--)
			SpellParticle.spawn(Shape.MIST, at.add(face.scale(0.15)).add(randomDirection().scale(0.15 * k)), back.scale(0.06).add(randomDirection().scale(0.05)).add(face.scale(0.04))).ramp(FOAM).life(14 + RANDOM.nextInt(12)).size(0.22 * k, 0.5 * k).drag(0.9);
	}

	static void drop(Vec3 at, Vec3 v, double k) {
		SpellParticle.spawn(Shape.DROP, at, v).ramp(RANDOM.nextInt(6) == 0 ? FOAM : pick(Element.WATER.ramp, 1, 3)).life(24 + RANDOM.nextInt(16)).size(0.03 + RANDOM.nextDouble() * 0.05 * k, 0).fall(0.03).drag(0.98).streams().splashes();
	}

	private static void dust(Vec3 at, Vec3 v, double k) {
		SpellParticle.spawn(Shape.SMOKE, at, v).ramp(DUST).life(18 + RANDOM.nextInt(14)).size(0.22 * k, 0.42 * k).drag(0.88);
	}

	private static void glow(Element e, Vec3 at, double size, int life) {
		if (e != Element.EARTH && e != Element.WIND) SpellParticle.spawn(Shape.GLOW, at, Vec3.ZERO).ramp(e.ramp[2]).life(life).size(size, size * 0.25);
	}

	/** Bits of whatever the ground is made of. */
	private static void groundDebris(Vec3 at, int count, double radius) {
		BlockState state = Minecraft.getInstance().level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
		if (state.isAir()) return;
		var option = new BlockParticleOption(ParticleTypes.BLOCK, state);
		for (int i = amount(count); i > 0; i--) {
			double a = RANDOM.nextDouble() * 6.28, d = RANDOM.nextDouble() * radius;
			Minecraft.getInstance().level.addParticle(option, at.x + Math.cos(a) * d, at.y + 0.1, at.z + Math.sin(a) * d, Math.cos(a) * 0.2, 0.25 + RANDOM.nextDouble() * 0.25, Math.sin(a) * 0.2);
		}
	}

	private static int[] pick(int[] ramp, int from, int to) { return new int[] {ramp[from + RANDOM.nextInt(to - from)]}; }

	private static int amount(double wanted) {
		ParticleStatus quality = Minecraft.getInstance().options.particles().get();
		return (int) Math.ceil(wanted * (quality == ParticleStatus.ALL ? 1 : quality == ParticleStatus.DECREASED ? 0.5 : 0.2));
	}

	private static Vec3 randomDirection() {
		Vec3 v = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
		return v.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : v.normalize();
	}
}
