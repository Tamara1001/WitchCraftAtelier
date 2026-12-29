package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;

/** Wind: blow on the sails until the mill is at full speed, and every bell of the meadow rings. */
public final class Windmill extends Challenge {
	/** Middle of the mill, height of the axle and distance from the middle to the sails. */
	public static final int X = 30, Z = 44, AXLE = 10, FRONT = 5;
	public static final int[][] BELLS = {{20, 31}, {22, 40}, {36, 32}, {38, 40}};
	/** Ticks of wind it takes. */
	private static final int PUSH = 26;

	private final Wheel sails;

	public Windmill(Site site) {
		super(site, "wind", Element.WIND);
		sails = new Wheel(site, "sails", site.point(X + 0.5, AXLE + 0.5, Z - FRONT + 0.1), false, 0.008f);
	}

	private void lamps(boolean lit) {
		for (int[] b : BELLS) site.on(b[0], 5, b[1], Blocks.COPPER_BULB.waxed().unaffected().defaultBlockState().setValue(CopperBulbBlock.LIT, lit));
	}

	@Override
	public void arm() {
		lamps(false);
		sails.push(0);
	}

	@Override
	protected void feel(Spell spell, int age) {
		if (running() || !reaches(spell, age, box(X - 7, 1, Z - FRONT - 1, X + 8, AXLE + 8, Z - FRONT + 1))) return;
		progress(progress() + 1);
		sails.push(0.02f + 0.1f * progress() / PUSH);
		if (progress() % 6 == 0) {
			dust(ParticleTypes.GUST, X + 0.5, AXLE - 3, Z - FRONT, 1, 2.5, 0);
			sound(X, AXLE, Z - FRONT, SoundEvents.BREEZE_SHOOT, 1.2f, 0.6f + 0.6f * progress() / PUSH);
		}
		if (progress() >= PUSH) solve(true);
	}

	@Override
	protected void idle() {
		if (site.level.getGameTime() % 40 == 0) sails.push(0);
		sails.tick();
	}

	@Override
	protected void run(int age) {
		sails.push(age < duration() - 160 ? 0.15f : 0);
		sails.tick();
		if (age == 10) {
			lamps(true);
			sound(X, AXLE, Z - FRONT, SoundEvents.WIND_CHARGE_BURST.value(), 3, 0.7f);
			dust(ParticleTypes.GUST_EMITTER_LARGE, X + 0.5, AXLE, Z - FRONT - 1, 1, 0, 0);
		}
		if (age >= 14 && age < duration() - 160 && (age - 14) % 9 == 0) {
			// A peal first, then a slow round.
			int i = (age - 14) / 9;
			if (i < 12 || i % 4 == 0) ring(BELLS[(i < 12 ? i : i / 4) % BELLS.length]);
		}
		if (age % 2 == 0 && age < duration() - 160) dust(ParticleTypes.CHERRY_LEAVES, X + 0.5, AXLE + 2, Z - FRONT - 2, 3, 6, 0.1);
	}

	private void ring(int[] at) {
		var pos = site.at(at[0], dev.tamara1001.witchcraft.world.Terrain.ground(at[0], at[1]) + 4, at[1]);
		if (site.level.getBlockState(pos).getBlock() instanceof BellBlock bell) bell.attemptToRing(site.level, pos, Direction.NORTH);
		dust(ParticleTypes.NOTE, at[0] + 0.5, 5, at[1] + 0.5, 1, 0.3, 1);
	}

	/** Hangs the sails. They are entities, so it is done only once. */
	public static void build(Site site) { new Windmill(site).sails.build(); }
}
