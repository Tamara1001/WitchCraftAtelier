package dev.tamara1001.witchcraft.spell;

import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.net.ImpactPayload;
import dev.tamara1001.witchcraft.world.AtelierData;
import dev.tamara1001.witchcraft.water.Water;
import dev.tamara1001.witchcraft.water.WaterJet;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import dev.tamara1001.witchcraft.world.SpellFires;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;


/** The physics of one spell while it lasts: what it pushes, burns, soaks, breaks and raises. */
final class SpellRun {
	/** Raised rock sinks back after a minute. */
	private static final int RAISED_TICKS = 1200;

	private final ServerLevel level;
	private final Spell spell;
	private final RandomSource random;
	private final AtelierData data;
	private int age;
	private boolean done;

	SpellRun(ServerLevel level, Spell spell) {
		this.level = level;
		this.spell = spell;
		random = RandomSource.create(spell.seed());
		data = AtelierData.of(level);
		light(spell.origin().add(spell.direction().scale(0.6)), spell.duration());
		sound(spell.origin(), switch (spell.element()) {
			case FIRE -> SoundEvents.FIRECHARGE_USE;
			case WATER -> SoundEvents.GENERIC_SPLASH;
			case WIND -> SoundEvents.BREEZE_SHOOT;
			case EARTH -> SoundEvents.MACE_SMASH_GROUND_HEAVY;
			case CRYSTAL -> SoundEvents.AMETHYST_BLOCK_BREAK;
			case LIGHT -> SoundEvents.BEACON_ACTIVATE;
		}, 1.6f, 0.9f);
	}

	/** Returns false when the spell is over. */
	boolean tick() {
		switch (spell.form()) {
			case HOLD -> hold();
			case ORB -> orb();
			case PULL -> pull();
			case VORTEX -> vortex();
			case WALL -> wall();
			default -> {
				if (spell.element() == Element.EARTH) spikes();
				else if (WaterJet.flows(spell)) stream();
				else flow();
			}
		}
		if (age % 12 == 0 && !done) hum();
		return ++age < spell.duration() && !done;
	}

	// ---------------------------------------------------------------- shapes

	/** Jet, fan, lance and burst: a cone that grows from the seal. */
	private void flow() {
		double front = spell.front(age);
		pushInCone(front);
		int rays = 2 + Math.round(2.5f * spell.power());
		if (spell.form() == Spell.Form.BURST && age > spell.duration() / 2) return;
		for (int i = 0; i < rays; i++) {
			Vec3 dir = jitter(spell.direction(), spell.spread());
			BlockHitResult hit = clip(spell.origin(), spell.origin().add(dir.scale(front)));
			if (hit.getType() != HitResult.Type.MISS) touch(hit.getBlockPos(), hit.getDirection(), dir, 1f);
			else if (spell.element() == Element.LIGHT && age % 4 == 0) light(spell.origin().add(dir.scale(front * random.nextDouble())), 30);
		}
		if (spell.element() == Element.FIRE && age % 5 == 0) light(spell.origin().add(spell.direction().scale(front * 0.5)), 12);
		// The first time the front reaches something solid it lands as a blow.
		if (age > 2 && spell.power() > 0.8f && (spell.form() == Spell.Form.JET || spell.form() == Spell.Form.LANCE) && age % 24 == 6) {
			BlockHitResult hit = clip(spell.origin(), spell.origin().add(spell.direction().scale(front)));
			if (hit.getType() != HitResult.Type.MISS) blow(hit.getLocation(), spell.direction(), spell.power() * (spell.form() == Spell.Form.LANCE ? 0.75f : 0.5f));
		}
	}

	/** Water under pressure: it follows an arc, drags what it meets and stays where it lands. */
	private void stream() {
		if (age > WaterJet.pouring(spell)) return;
		int strands = WaterJet.strands(spell);
		for (int i = 0; i < strands; i++) {
			WaterJet jet = WaterJet.trace(level, spell, i, age);
			drench(jet);
			if (jet.hit() == null) continue;
			BlockPos pos = jet.hit().getBlockPos();
			Direction face = jet.hit().getDirection();
			Vec3 last = jet.points().getLast(), way = last.subtract(jet.points().get(jet.points().size() - 2)).normalize();
			Water.pour(level, pos.relative(face), 0.32f * spell.power() / strands);
			if ((age + i) % 3 == 0) touch(pos, face, way, 0);
			if (strands == 1 && spell.power() > 0.8f && age % 24 == 6) blow(last, way, spell.power() * 0.5f);
			if (age % 9 == 0) sound(last, SoundEvents.GENERIC_SPLASH, 0.35f + 0.1f * spell.power(), 0.8f);
		}
	}

	/** Everything along the stream gets wet and is dragged with it. */
	private void drench(WaterJet jet) {
		var points = jet.points();
		if (points.size() < 2) return;
		AABB box = new AABB(points.getFirst(), points.getLast());
		for (Vec3 p : points) {
			box = box.minmax(new AABB(p, p));
			BlockPos pos = BlockPos.containing(p);
			if (level.getBlockState(pos).is(BlockTags.FIRE)) quench(pos);
		}
		for (Entity e : level.getEntities((Entity) null, box.inflate(1), this::affects))
			for (int i = 1; i < points.size(); i++) {
				if (e.getBoundingBox().inflate(WaterJet.width(spell, jet.from() + i) + 0.1).clip(points.get(i - 1), points.get(i)).isEmpty()) continue;
				act(e, points.get(i).subtract(points.get(i - 1)).normalize(), 1 - 0.5 * i / points.size());
				break;
			}
	}

	private void pushInCone(double front) {
		Vec3 end = spell.origin().add(spell.direction().scale(front));
		for (Entity e : level.getEntities((Entity) null, new AABB(spell.origin(), end).inflate(1 + front * spell.spread()), this::affects)) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(spell.origin());
			double along = to.dot(spell.direction());
			if (along < 0 || along > front + 1) continue;
			double off = to.subtract(spell.direction().scale(along)).length();
			double radius = spell.radius() + 0.7 + along * spell.spread();
			if (off > radius) continue;
			double strength = (1 - 0.6 * along / spell.reach()) * (1 - 0.5 * off / radius);
			act(e, spell.direction(), strength);
		}
	}

	/** A sphere that floats in front of the seal and bursts at the end. */
	private void hold() {
		Vec3 c = spell.orbCenter();
		double r = spell.orbRadius();
		for (Entity e : near(c, r * 3)) {
			Vec3 to = c.subtract(e.getBoundingBox().getCenter());
			double d = Math.max(0.3, to.length());
			Vec3 around = new Vec3(-to.z, 0.15, to.x).normalize();
			if (spell.element() == Element.WIND) shove(e, new Vec3(to.x * 0.03, 0.09 + 0.02 * spell.power(), to.z * 0.03));
			else shove(e, to.scale(0.05 / d).add(around.scale(0.05)));
			if (d < r + 0.6 && spell.element() == Element.FIRE) e.igniteForSeconds(4);
		}
		if (spell.element() == Element.EARTH || spell.element() == Element.WIND) {
			if (age % 5 == 0) lift(c, 3 + 1.5 * spell.power());
		}
		if (age % 20 == 0) light(c, 24);
		if (age == spell.duration() - 2 && spell.element() != Element.LIGHT) burst(c, spell.power() * 0.8f);
	}

	/** A sphere that flies off and bursts where it hits. */
	private void orb() {
		if (age < Spell.ORB_CHARGE) {
			if (spell.element() == Element.EARTH && age % 2 == 0) lift(spell.orbCenter(), 3);
			return;
		}
		Vec3 from = spell.orbAt(age), to = spell.orbAt(age + 1);
		if (age % 3 == 0) light(from, 5);
		BlockHitResult hit = clip(from, to.add(spell.direction().scale(spell.orbRadius() * 0.5)));
		boolean body = !near(to, spell.orbRadius() * 0.9).stream().filter(e -> e instanceof LivingEntity && !(e instanceof Player)).toList().isEmpty();
		if (hit.getType() != HitResult.Type.MISS || body || age == spell.duration() - 1) {
			burst(hit.getType() != HitResult.Type.MISS ? hit.getLocation() : to, spell.power() * 1.25f);
			done = true;
		}
	}

	/** Calls its own element towards the seal. */
	private void pull() {
		Vec3 mouth = spell.origin().add(spell.direction().scale(1.2));
		double r = 3 + 3 * spell.power();
		for (Entity e : near(mouth.add(spell.direction().scale(r * 0.5)), r)) {
			if (e instanceof Player && spell.element() != Element.WIND) continue;
			Vec3 to = mouth.subtract(e.getBoundingBox().getCenter());
			double d = Math.max(0.5, to.length());
			shove(e, to.scale(0.09 * spell.power() / d).add(new Vec3(-to.z, 0.4, to.x).scale(0.03 / d)));
		}
		if (age % 2 != 0) return;
		BlockPos at = BlockPos.containing(mouth.add(random.nextGaussian() * r * 0.5, random.nextGaussian() * r * 0.3, random.nextGaussian() * r * 0.5));
		BlockState state = level.getBlockState(at);
		switch (spell.element()) {
			case FIRE -> { if (state.is(BlockTags.FIRE)) level.removeBlock(at, false); }
			case WATER -> {
				Water.take(level, at, 1);
				if (state.is(Blocks.WATER) && state.getFluidState().isSource() && open(at.above())) data.raise(level, at, Blocks.AIR.defaultBlockState(), 200);
			}
			case EARTH, CRYSTAL, WIND -> lift(mouth.add(spell.direction().scale(r * 0.4)), r);
			default -> {}
		}
	}

	/** A twister that walks away from the seal and takes everything with it. */
	private void vortex() {
		Vec3 foot = grounded(spell.vortexAt(age));
		float height = spell.vortexHeight();
		for (Entity e : level.getEntities((Entity) null, new AABB(foot, foot.add(0, height, 0)).inflate(2.5 + spell.power(), 1, 2.5 + spell.power()), this::affects)) {
			Vec3 to = foot.subtract(e.position());
			double h = Mth.clamp(-to.y / height, 0, 1), d = Math.max(0.4, Math.sqrt(to.x * to.x + to.z * to.z));
			Vec3 around = new Vec3(-to.z / d, 0, to.x / d), in = new Vec3(to.x / d, 0, to.z / d);
			double hold = d > spell.vortexRadius((float) h) ? 0.12 : -0.02;
			shove(e, around.scale(0.13).add(in.scale(hold)).add(0, h < 0.9 ? 0.085 + 0.02 * spell.power() : -0.02, 0));
			if (spell.element() == Element.FIRE && age % 5 == 0) e.igniteForSeconds(4);
		}
		float reach = spell.vortexRadius(0.3f) + 0.8f;
		for (int i = 0; i < 3 + 2 * spell.power(); i++) {
			double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * reach;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			BlockPos pos = BlockPos.containing(foot.add(out.scale(d)).add(0, random.nextInt(4) - 0.5, 0));
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) continue;
			Vec3 around = new Vec3(-out.z, 0, out.x).scale(0.35).add(0, 0.35 + random.nextDouble() * 0.25, 0);
			if (breakable(pos, state, spell.element() == Element.WIND ? 0.75f : 0.5f)) DebrisEntity.tear(level, pos, around, spell.element() == Element.FIRE);
			else if (spell.element() == Element.FIRE) touch(pos, Direction.UP, new Vec3(0, -1, 0), 0.5f);
			else if (spell.element() == Element.WATER) touch(pos, Direction.UP, new Vec3(0, -1, 0), 0.6f);
		}
		if (spell.element() == Element.FIRE && age % 4 == 0) light(foot.add(0, 1.5, 0), 10);
	}

	// ---------------------------------------------------------------- earth

	/** Rock that breaks out of the ground: in a line, in a fan, or all around the seal. */
	private void spikes() {
		if (spell.crush() > 0.05f) {
			if (age == 4 || age == 16) {
				BlockHitResult hit = clip(spell.origin(), spell.origin().add(spell.direction().scale(spell.reach())));
				if (hit.getType() != HitResult.Type.MISS) blow(hit.getLocation(), spell.direction(), spell.power() * (age == 4 ? 1.7f : 1.1f));
			}
			if (age > 24) done = true;
			return;
		}
		Vec3 along = spell.ground();
		double far = 1.5 + age * 0.55, width = switch (spell.form()) {
			case FAN -> 0.9;
			case BURST -> Math.PI;
			default -> 0.12;
		};
		if (spell.form() == Spell.Form.BURST) far = 2 + age * 0.4;
		if (far > (spell.form() == Spell.Form.BURST ? 2.5 + spell.power() * 1.5 : spell.reach())) {
			done = age > 30;
			return;
		}
		int count = spell.form() == Spell.Form.JET || spell.form() == Spell.Form.LANCE ? 1 : 2 + (int) far;
		for (int i = 0; i < count; i++) {
			double a = Math.atan2(along.z, along.x) + (random.nextDouble() * 2 - 1) * width;
			Vec3 at = grounded(spell.origin().add(Math.cos(a) * far, 0, Math.sin(a) * far));
			double tall = (1.5 + 1.6 * spell.power()) * (spell.form() == Spell.Form.JET ? 0.6 + 0.8 * far / spell.reach() : 0.5 + random.nextDouble() * 0.6);
			spike(BlockPos.containing(at), (int) Math.round(tall), age % 3 == 0);
		}
	}

	/** One pillar: thick at the foot, pointed at the top. It throws whatever stood there. */
	private void spike(BlockPos foot, int tall, boolean loud) {
		BlockState ground = level.getBlockState(foot.below());
		BlockState rock = rock(ground);
		for (int y = 0; y < tall; y++) grow(foot.above(y), y == tall - 1 ? Blocks.POINTED_DRIPSTONE.defaultBlockState() : rock, y);
		for (Direction side : Direction.Plane.HORIZONTAL)
			for (int y = 0; y < tall / 2 - random.nextInt(2); y++) grow(foot.relative(side).above(y), random.nextInt(3) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : rock, y);
		if (!ground.isAir()) DebrisEntity.fling(level, Vec3.atCenterOf(foot).add(0, 0.6, 0), ground, scatter(0.18).add(0, 0.42 + random.nextDouble() * 0.2, 0), false);
		for (Entity e : near(Vec3.atCenterOf(foot).add(0, tall * 0.5, 0), 1.2 + tall * 0.4)) {
			if (e instanceof DebrisEntity) continue;
			if (e instanceof LivingEntity living && !(e instanceof Player)) living.hurtServer(level, level.damageSources().magic(), 3 + 2 * spell.power());
			shove(e, new Vec3(0, 0.5 + 0.1 * spell.power(), 0));
		}
		if (loud) impact(Vec3.atBottomCenterOf(foot), 0.45f + tall * 0.08f);
	}

	/** A rampart across the way, that rises from the middle to the sides. */
	private void wall() {
		Vec3 along = spell.ground(), side = new Vec3(-along.z, 0, along.x);
		int half = 2 + Math.round(1.6f * spell.power()), tall = 3 + Math.round(1.2f * spell.power());
		Vec3 middle = spell.origin().add(along.scale(4));
		int step = age / 2;
		if (age % 2 == 0)
			for (int i = -half; i <= half; i++) {
				int y = step - Math.abs(i);
				int top = tall - (Math.abs(i) == half ? 1 : 0) - ((i & 1) == 0 ? 0 : 1);
				if (y < 0 || y >= top) continue;
				BlockPos foot = BlockPos.containing(grounded(middle.add(side.scale(i))));
				// Raised blocks are already part of the terrain, so count from where the wall started.
				while (data.isTemporary(foot.below())) foot = foot.below();
				BlockState rock = rock(level.getBlockState(foot.below()));
				grow(foot.above(y), rock, y);
				grow(BlockPos.containing(Vec3.atCenterOf(foot).add(along)).above(y - 1), rock, y);
				for (Entity e : near(Vec3.atCenterOf(foot.above(y)), 1.1)) if (!(e instanceof DebrisEntity)) shove(e, new Vec3(0, 0.45, 0));
				if (y == 0) DebrisEntity.fling(level, Vec3.atCenterOf(foot).add(0, 0.7, 0), level.getBlockState(foot.below()), scatter(0.2).add(0, 0.4, 0), false);
			}
		if (age % 5 == 0 && step < half + tall) impact(grounded(middle), 0.7f + 0.3f * spell.power());
		if (step > half + tall + 4) done = true;
	}

	private void grow(BlockPos pos, BlockState state, int height) {
		if (open(pos) || level.getBlockState(pos).canBeReplaced()) data.raise(level, pos, state, RAISED_TICKS - height * 5 + random.nextInt(20));
	}

	private BlockState rock(BlockState ground) {
		if (ground.is(BlockTags.SAND)) return Blocks.SANDSTONE.defaultBlockState();
		return (switch (random.nextInt(6)) {
			case 0 -> Blocks.COBBLESTONE;
			case 1 -> Blocks.TUFF;
			case 2 -> Blocks.ANDESITE;
			default -> Blocks.STONE;
		}).defaultBlockState();
	}

	// ---------------------------------------------------------------- what the elements do

	private void act(Entity e, Vec3 dir, double strength) {
		double k = strength * spell.power();
		switch (spell.element()) {
			case FIRE -> {
				e.igniteForSeconds(3 + 2 * spell.power());
				shove(e, dir.scale(0.035 * k));
			}
			case WATER -> {
				e.clearFire();
				shove(e, dir.scale(0.12 * k));
			}
			case WIND -> shove(e, dir.scale(0.17 * k).add(0, dir.y > -0.3 ? 0.02 * k : 0, 0));
			case CRYSTAL -> {
				if (e instanceof LivingEntity living && !(e instanceof Player) && age % 6 == 0) living.hurtServer(level, level.damageSources().magic(), (float) (1 + 2 * k));
				shove(e, dir.scale(0.05 * k));
			}
			case LIGHT -> {
				if (e instanceof LivingEntity living && !(e instanceof Player)) living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120));
			}
			default -> shove(e, dir.scale(0.08 * k));
		}
	}

	/** The spell reaches a block. {@code chance} scales how often something happens. */
	private void touch(BlockPos pos, Direction face, Vec3 dir, float chance) {
		BlockState state = level.getBlockState(pos);
		BlockPos outside = pos.relative(face);
		switch (spell.element()) {
			case FIRE -> {
				if (state.is(BlockTags.ICE) || state.is(BlockTags.SNOW)) melt(pos);
				else if (state.is(Blocks.WATER)) steam(pos);
				else if (state.is(BlockTags.LEAVES) || burns(state)) {
					if (spell.power() > 0.7f && random.nextFloat() < 0.12f * chance) DebrisEntity.tear(level, pos, dir.scale(0.3).add(scatter(0.12)).add(0, 0.25, 0), true);
					else ignite(outside);
				} else if (random.nextFloat() < 0.1f * chance) ignite(outside);
			}
			case WATER -> {
				if (state.is(BlockTags.FIRE)) quench(pos);
				else if (state.is(Blocks.LAVA)) level.setBlock(pos, (state.getFluidState().isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState(), Block.UPDATE_ALL);
				else if (breakable(pos, state, 0.12f)) DebrisEntity.tear(level, pos, dir.scale(0.45).add(scatter(0.1)).add(0, 0.15, 0), false);
				else Water.pour(level, outside, 0.2f * chance);
				for (BlockPos p : BlockPos.betweenClosed(outside.offset(-1, -1, -1), outside.offset(1, 1, 1))) if (level.getBlockState(p).is(BlockTags.FIRE)) quench(p.immutable());
			}
			case WIND -> {
				if (state.is(BlockTags.FIRE)) {
					// Wind feeds a fire: it jumps ahead.
					BlockPos ahead = BlockPos.containing(Vec3.atCenterOf(pos).add(dir.scale(1.5 + random.nextDouble() * 2)));
					ignite(ahead);
				} else if (breakable(pos, state, 0.3f) && random.nextFloat() < 0.5f * chance)
					DebrisEntity.tear(level, pos, dir.scale(0.4 + 0.25 * spell.power()).add(scatter(0.15)).add(0, 0.2, 0), false);
			}
			case CRYSTAL -> {
				if (open(outside) && random.nextFloat() < 0.22f * chance) crystal(outside, face);
				else if (breakable(pos, state, 0.9f) && random.nextFloat() < 0.12f * chance) DebrisEntity.tear(level, pos, dir.scale(-0.2).add(scatter(0.2)).add(0, 0.3, 0), false);
			}
			case LIGHT -> { if (age % 3 == 0) light(Vec3.atCenterOf(outside), 60); }
			default -> {}
		}
	}

	private void crystal(BlockPos pos, Direction face) {
		BlockState cluster = Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING, face);
		if (random.nextInt(3) == 0 && open(pos.relative(face))) {
			data.raise(level, pos, (random.nextBoolean() ? Blocks.AMETHYST_BLOCK : Blocks.BLUE_ICE).defaultBlockState(), RAISED_TICKS);
			data.raise(level, pos.relative(face), cluster, RAISED_TICKS - 20);
		} else data.raise(level, pos, cluster, RAISED_TICKS);
		level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.8f + random.nextFloat() * 0.6f);
	}

	/** Everything around a point flies outwards, in the way of its element. */
	private void burst(Vec3 at, float power) {
		impact(at, power);
		double r = 1.6 + 1.3 * power;
		for (Entity e : near(at, r * 1.6)) {
			Vec3 out = e.getBoundingBox().getCenter().subtract(at);
			double d = Math.max(0.5, out.length());
			shove(e, out.scale(0.55 * power / (d * d)).add(0, 0.22, 0));
			if (e instanceof LivingEntity living && !(e instanceof Player)) living.hurtServer(level, level.damageSources().magic(), 4 * power);
			if (spell.element() == Element.FIRE) e.igniteForSeconds(5);
		}
		int rays = Math.round(60 * power);
		for (int i = 0; i < rays; i++) {
			Vec3 dir = scatter(1).normalize();
			BlockHitResult hit = clip(at.subtract(spell.direction().scale(0.3)), at.add(dir.scale(r)));
			if (hit.getType() != HitResult.Type.MISS) touch(hit.getBlockPos(), hit.getDirection(), dir, 1.6f);
		}
		if (spell.element() == Element.WATER) for (int i = 0; i < 8; i++) {
			// Stops at whatever is in between, so it never ends up behind a wall.
			Vec3 from = at.subtract(spell.direction().scale(0.3));
			BlockHitResult hit = clip(from, from.add(scatter(1.6)));
			Water.pour(level, hit.getType() == HitResult.Type.MISS ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection()), 0.7f * power);
		}
		tear(at, spell.direction(), power, (float) r * 0.75f);
		light(at, 20);
	}

	/** A blow against a wall: opens a hole and throws the pieces. */
	private void blow(Vec3 at, Vec3 dir, float power) {
		impact(at, power);
		tear(at.add(dir.scale(0.5)), dir, power, 0.8f + 0.85f * power);
	}

	/** Tears off what the element can break around a point. */
	private void tear(Vec3 at, Vec3 dir, float power, float radius) {
		float force = switch (spell.element()) {
			case EARTH -> 2.6f;
			case CRYSTAL -> 1.6f;
			case FIRE -> 1.1f;
			case WIND -> 0.8f;
			case WATER -> 0.4f;
			case LIGHT -> 0f;
		};
		BlockPos center = BlockPos.containing(at);
		int r = Mth.ceil(radius);
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
			double d = Math.sqrt(p.distToCenterSqr(at));
			if (d > radius * (0.8 + random.nextDouble() * 0.3)) continue;
			BlockPos pos = p.immutable();
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !breakable(pos, state, force * power)) continue;
			Vec3 out = Vec3.atCenterOf(pos).subtract(at);
			Vec3 v = out.scale(0.16 / Math.max(0.5, d)).add(dir.scale(0.12 + 0.2 * random.nextDouble() * power)).add(scatter(0.1)).add(0, 0.2 + 0.22 * random.nextDouble() * power, 0);
			DebrisEntity.tear(level, pos, v, spell.element() == Element.FIRE && random.nextInt(3) == 0);
		}
	}

	/** Loose ground comes off and rises towards a point. */
	private void lift(Vec3 to, double radius) {
		BlockPos pos = BlockPos.containing(grounded(to.add(random.nextGaussian() * radius * 0.6, 0, random.nextGaussian() * radius * 0.6))).below();
		BlockState state = level.getBlockState(pos);
		if (spell.element() == Element.WIND ? !breakable(pos, state, 0.3f) : !breakable(pos, state, 1.2f)) return;
		Vec3 way = to.subtract(Vec3.atCenterOf(pos));
		DebrisEntity.tear(level, pos, new Vec3(way.x * 0.05, 0.32 + Math.min(0.5, Math.max(0, way.y) * 0.06), way.z * 0.05), false);
	}

	// ---------------------------------------------------------------- helpers

	private boolean affects(Entity e) { return !e.isRemoved() && !e.isSpectator() && !(e instanceof CanvasEntity); }

	private java.util.List<Entity> near(Vec3 at, double radius) {
		return level.getEntities((Entity) null, AABB.ofSize(at, radius * 2, radius * 2, radius * 2), e -> affects(e) && e.getBoundingBox().distanceToSqr(at) < radius * radius);
	}

	/** Light has no weight: it shows things, it never moves them. */
	private void shove(Entity e, Vec3 by) {
		if (spell.element() == Element.LIGHT) return;
		if (e instanceof Player p && p.getAbilities().flying) return;
		e.push(by);
		if (by.y > 0.03) e.resetFallDistance();
		e.hurtMarked = true;
	}

	/** Soft enough for a given force. Never the things the player needs, nor what holds the world. */
	private boolean breakable(BlockPos pos, BlockState state, float force) {
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0 && hardness <= force * Math.max(0.7f, spell.power()) && !state.hasBlockEntity() && state.getFluidState().isEmpty()
			&& !state.isAir() && !state.is(BlockTags.FIRE) && !state.is(Blocks.LIGHT) && pos.getY() > level.getMinY() + 1;
	}

	private static boolean burns(BlockState state) { return state.ignitedByLava() || state.is(BlockTags.WOOL) || state.is(BlockTags.LOGS); }

	private boolean open(BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getFluidState().isEmpty() && (state.isAir() || state.is(Blocks.LIGHT) || state.canBeReplaced());
	}

	private void ignite(BlockPos pos) {
		// Whatever is under water boils instead of burning.
		if (Water.take(level, pos, 0.25f) > 0.02f) steam(pos);
		else SpellFires.ignite(level, pos);
	}

	private void quench(BlockPos pos) {
		level.removeBlock(pos, false);
		level.levelEvent(1009, pos, 0);
	}

	private void melt(BlockPos pos) {
		level.removeBlock(pos, false);
		Water.pour(level, pos, 0.5f);
		steam(pos);
	}

	private void steam(BlockPos pos) {
		if (random.nextInt(4) != 0) return;
		level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.04);
		level.levelEvent(1009, pos, 0);
	}

	/** Lights the area for a while with an invisible light block. */
	private void light(Vec3 at, int ticks) {
		if (spell.element() == Element.EARTH || spell.element() == Element.WIND || spell.element() == Element.WATER) return;
		BlockPos pos = BlockPos.containing(at);
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.is(Blocks.LIGHT)) data.raise(level, pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, spell.element() == Element.CRYSTAL ? 10 : 15), ticks);
	}

	private BlockHitResult clip(Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, CollisionContext.empty()));
	}

	/** The ground under a point, or over it if it is inside the terrain. */
	private Vec3 grounded(Vec3 at) { return ground(level, at); }

	static Vec3 ground(net.minecraft.world.level.Level level, Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 1.5, at.z).mutable();
		if (level.getBlockState(pos).blocksMotion()) {
			for (int i = 0; i < 8 && level.getBlockState(pos).blocksMotion(); i++) pos.move(0, 1, 0);
			return new Vec3(at.x, pos.getY(), at.z);
		}
		for (int i = 0; i < 24 && !level.getBlockState(pos.below()).blocksMotion(); i++) pos.move(0, -1, 0);
		return new Vec3(at.x, pos.getY(), at.z);
	}

	private Vec3 jitter(Vec3 dir, float spread) { return dir.add(scatter(spread)).normalize(); }

	private Vec3 scatter(double k) { return new Vec3(random.nextGaussian() * k * 0.6, random.nextGaussian() * k * 0.6, random.nextGaussian() * k * 0.6); }

	private void impact(Vec3 at, float power) {
		dev.tamara1001.witchcraft.mob.Brushbuddy.onImpact(level, at, power);
		for (var player : PlayerLookup.around(level, at, 96)) ServerPlayNetworking.send(player, new ImpactPayload(spell.element(), at, power));
		sound(at, switch (spell.element()) {
			case FIRE -> SoundEvents.GENERIC_EXPLODE.value();
			case WATER -> SoundEvents.PLAYER_SPLASH_HIGH_SPEED;
			case WIND -> SoundEvents.WIND_CHARGE_BURST.value();
			case EARTH -> SoundEvents.MACE_SMASH_GROUND_HEAVY;
			case CRYSTAL -> SoundEvents.AMETHYST_BLOCK_BREAK;
			case LIGHT -> SoundEvents.AMETHYST_BLOCK_CHIME;
		}, 0.8f + power * 0.5f, 1.1f - power * 0.12f);
	}

	private void hum() {
		SoundEvent event = switch (spell.element()) {
			case FIRE -> SoundEvents.BLAZE_SHOOT;
			case WATER -> SoundEvents.PLAYER_SWIM;
			case WIND -> SoundEvents.BREEZE_SHOOT;
			case CRYSTAL, LIGHT -> SoundEvents.AMETHYST_BLOCK_CHIME;
			case EARTH -> SoundEvents.ROOTED_DIRT_BREAK;
		};
		sound(spell.form() == Spell.Form.VORTEX ? spell.vortexAt(age) : spell.origin(), event, 0.7f, 0.7f);
	}

	private void sound(Vec3 at, SoundEvent event, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, event, SoundSource.PLAYERS, volume, pitch * (0.92f + level.getRandom().nextFloat() * 0.16f));
	}
}
