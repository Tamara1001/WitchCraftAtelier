package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.water.Water;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;

/** Water: fill the glass cistern. When it overflows, the water falls on a wheel and it starts to turn. */
public final class Cistern extends Challenge {
	/** Middle of the tank; its water goes from {@code BOTTOM} to {@code BOTTOM + LAYERS - 1}. */
	public static final int X = -29, Z = -6, HALF = 2, BOTTOM = 2, LAYERS = 5;
	/** Ticks of water that make the level go up by one. */
	private static final int PER_LAYER = 9;

	private final Wheel wheel;

	public Cistern(Site site) {
		super(site, "water", Element.WATER);
		wheel = new Wheel(site, "waterwheel", site.point(X + 0.5, 3.5, Z + 8.5), true, 0);
	}

	private void layer(int i, boolean full) {
		for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) site.put(X + x, BOTTOM + i, Z + z, full ? Blocks.WATER : Blocks.AIR);
	}

	private void lamps(boolean lit) {
		for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) site.put(X + x * 3, BOTTOM + LAYERS + 1, Z + z * 3, Blocks.COPPER_BULB.waxed().oxidized().defaultBlockState().setValue(CopperBulbBlock.LIT, lit));
	}

	private void spout(boolean open) { site.change(X, BOTTOM + LAYERS - 1, Z + 3, (open ? Blocks.WATER : Blocks.DARK_PRISMARINE).defaultBlockState()); }

	/** The jet that fills the tank also breaks its glass: it mends itself so the water stays inside. */
	private void mend() {
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) != 3) continue;
			for (int y = BOTTOM; y <= BOTTOM + LAYERS; y++) {
				if (x == 0 && z == 3 && y == BOTTOM + LAYERS - 1) continue;
				var wall = (Math.abs(x) == Math.abs(z) || y == BOTTOM + LAYERS || Math.abs(x) == 1 && z == 3 && y == BOTTOM + LAYERS - 1 || x == 0 && z == 3 && y == BOTTOM + LAYERS - 2
					? Blocks.DARK_PRISMARINE : Blocks.GLASS).defaultBlockState();
				if (site.get(X + x, y, Z + z) != wall) site.put(X + x, y, Z + z, wall);
			}
		}
	}

	/** Water that got out while the glass was broken. */
	private void dry() {
		for (int x = -8; x <= 14; x++) for (int z = -10; z <= 3; z++) for (int y = 1; y <= 3; y++)
			if (Math.max(Math.abs(x), Math.abs(z)) > 3) {
				Water.take(site.level, site.at(X + x, y, Z + z), 1);
				if (site.get(X + x, y, Z + z).is(Blocks.WATER)) site.put(X + x, y, Z + z, Blocks.AIR);
			}
	}

	@Override
	public void arm() {
		mend();
		dry();
		spout(false);
		for (int i = LAYERS - 1; i >= 0; i--) layer(i, false);
		lamps(false);
		wheel.push(0);
	}

	@Override
	protected void feel(Spell spell, int age) {
		if (running() || !reaches(spell, age, box(X - 3, 1, Z - 3, X + 4, BOTTOM + LAYERS + 2, Z + 4))) return;
		int before = progress() / PER_LAYER;
		progress(progress() + 1);
		if (site.level.getGameTime() % 10 == 0) mend();
		int now = progress() / PER_LAYER;
		if (site.level.getGameTime() % 3 == 0) dust(ParticleTypes.SPLASH, X + 0.5, BOTTOM + before + 1, Z + 0.5, 12, 1.2, 0.1);
		if (now == before) return;
		layer(before, true);
		sound(X, BOTTOM + before, Z, SoundEvents.PLAYER_SPLASH, 1.5f, 0.7f + before * 0.12f);
		chime(X, BOTTOM + before, Z, before);
		dust(ParticleTypes.BUBBLE_POP, X + 0.5, BOTTOM + now, Z + 0.5, 25, 1.3, 0.02);
		if (now >= LAYERS) solve(true);
	}

	@Override protected void idle() { wheel.tick(); }

	@Override
	protected void run(int age) {
		if (age % 10 == 0) mend();
		if (age == 8) {
			spout(true);
			lamps(true);
			sound(X, 6, Z + 3, SoundEvents.CONDUIT_ACTIVATE, 3, 1.2f);
			sound(X, 6, Z + 3, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2, 0.8f);
		}
		if (age > 24) {
			wheel.push(age < duration() - 60 ? 0.085f : 0);
			if (age % 3 == 0) dust(ParticleTypes.SPLASH, X + 0.5, 5.8, Z + 6, 6, 0.5, 0.1);
			if (age % 5 == 0) dust(ParticleTypes.CLOUD, X + 0.5, 0.3, Z + 5.5, 1, 0.6, 0.01);
			if (age % 26 == 0) sound(X, 3, Z + 8, SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.7f, 0.5f);
			if (age % 40 == 0) sound(X, 1, Z + 6, SoundEvents.WATER_AMBIENT, 1.5f, 1);
		}
		if (age >= duration() - 60) {
			if (age == duration() - 60) spout(false);
			int left = (duration() - 1 - age) / 12;
			if (left < LAYERS && (duration() - 1 - age) % 12 == 0) layer(left, false);
		}
		wheel.tick();
	}

	/** Hangs the wheel. It is made of entities, so it is done only once. */
	public static void build(Site site) { new Cistern(site).wheel.build(); }
}
