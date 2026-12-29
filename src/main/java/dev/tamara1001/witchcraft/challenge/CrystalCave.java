package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Light: crystals that sleep in a dark cave. Each one that gets light keeps it, and with all of them the geode grows. */
public final class CrystalCave extends Challenge {
	/** Middle of the chamber. */
	public static final int X = -51, Z = -60;
	/** Crystals: where they are and how tall. */
	public static final int[][] CRYSTALS = {{3, 6, 4}, {-3, 6, 3}, {-7, 0, 5}, {-3, -6, 4}, {3, -6, 3}};
	private static final Block[] LIGHTS = {Blocks.OCHRE_FROGLIGHT, Blocks.PEARLESCENT_FROGLIGHT, Blocks.SEA_LANTERN, Blocks.VERDANT_FROGLIGHT, Blocks.SHROOMLIGHT};
	private static final int[] COLORS = {0xFFD98A, 0xE8B4F0, 0xA8F0FF, 0xB8F0B0, 0xFFB060};
	private static final int STEP = 9, GROWN = 5, STARS = 34, ALL = (1 << CRYSTALS.length) - 1;

	private long last;

	public CrystalCave(Site site) { super(site, "light", Element.LIGHT); }

	private void crystal(int i, boolean lit) {
		int x = X + CRYSTALS[i][0], z = Z + CRYSTALS[i][1], tall = CRYSTALS[i][2];
		Block inside = lit ? LIGHTS[i] : Blocks.TINTED_GLASS;
		int out = CRYSTALS[i][0] < 0 ? -1 : 1, away = CRYSTALS[i][1] < 0 ? -1 : 1;
		for (int y = 1; y <= tall; y++) site.put(x, y, z, inside);
		for (int y = 1; y <= tall - 2; y++) site.put(x + out, y, z, inside);
		for (int y = 1; y <= tall - 1; y++) site.put(x, y, z + away, inside);
	}

	private void geode(int tall) {
		for (int y = 2; y <= GROWN + 2; y++) site.put(X, y, Z, y - 1 < tall ? Blocks.AMETHYST_BLOCK : y - 1 == tall ? Blocks.AMETHYST_CLUSTER : Blocks.AIR);
	}

	/** Points of the ceiling that shine like a sky. */
	private void star(int i, boolean lit) {
		double a = i * 2.4, r = 1.2 + 6.2 * Math.sqrt((i + 0.5) / STARS);
		int x = X + (int) Math.round(Math.cos(a) * r), z = Z + (int) Math.round(Math.sin(a) * r);
		for (int y = 3; y < 13; y++) {
			var state = site.get(x, y, z);
			if (state.isAir() || state.is(Blocks.LIGHT) || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.TINTED_GLASS)) continue;
			for (Block light : LIGHTS) if (state.is(light) && y < 6) return;
			site.put(x, y, z, lit ? LIGHTS[i % 3 == 0 ? 1 : 2] : Blocks.SMOOTH_BASALT);
			return;
		}
	}

	@Override
	public void arm() {
		for (int i = 0; i < CRYSTALS.length; i++) crystal(i, false);
		for (int i = 0; i < STARS; i++) star(i, false);
		geode(1);
	}

	@Override
	protected void feel(Spell spell, int age) {
		long now = site.level.getGameTime();
		if (now - last < STEP) return;
		for (int i = 0; i < CRYSTALS.length; i++) {
			int x = X + CRYSTALS[i][0], z = Z + CRYSTALS[i][1], tall = CRYSTALS[i][2];
			if ((progress() & 1 << i) != 0) continue;
			AABB box = new AABB(site.point(x, 1, z), site.point(x + 1, tall + 1, z + 1));
			// A light that floats reaches further than a beam, but not through the walls of the cave.
			boolean lit = spell.form() == Spell.Form.HOLD || spell.form() == Spell.Form.ORB
				? age > 12 && box.distanceToSqr(spell.form() == Spell.Form.HOLD ? spell.orbCenter() : spell.orbAt(age)) < 7.5 * 7.5 : reaches(spell, age, box);
			if (!lit) continue;
			last = now;
			progress(progress() | 1 << i);
			crystal(i, true);
			chime(x, 2, z, Integer.bitCount(progress()) - 1);
			dust(ParticleTypes.END_ROD, x + 0.5, tall, z + 0.5, 24, 0.5, 0.06);
			if (progress() == ALL) solve(true);
			return;
		}
	}

	@Override
	protected void run(int age) {
		int start = 14;
		if (age >= start && age < start + GROWN * 6 && (age - start) % 6 == 0) {
			int tall = (age - start) / 6 + 2;
			geode(tall);
			sound(X, tall, Z, SoundEvents.AMETHYST_BLOCK_PLACE, 3, 0.6f + tall * 0.1f);
			dust(ParticleTypes.END_ROD, X + 0.5, tall + 1, Z + 0.5, 16, 0.4, 0.05);
		}
		if (age == start + GROWN * 6) {
			sound(X, 4, Z, SoundEvents.BEACON_ACTIVATE, 3, 1.3f);
			dust(ParticleTypes.END_ROD, X + 0.5, 6, Z + 0.5, 120, 0.3, 0.22);
		}
		if (age > start && (age - start) % 2 == 0 && (age - start) / 2 < STARS) star((age - start) / 2, true);
		// Threads of light from each crystal to the top of the geode.
		if (age > start && age % 3 == 0) {
			Vec3 top = site.point(X + 0.5, Math.min(2.5 + (age - start) / 6.0, GROWN + 2), Z + 0.5);
			for (int i = 0; i < CRYSTALS.length; i++) {
				Vec3 from = site.point(X + CRYSTALS[i][0] + 0.5, CRYSTALS[i][2] + 1, Z + CRYSTALS[i][1] + 0.5);
				for (int k = 0; k < 7; k++) {
					Vec3 p = from.lerp(top, (k + (age / 3 % 4) / 4.0) / 7);
					site.level.sendParticles(new DustParticleOptions(COLORS[i], 0.8f), p.x, p.y, p.z, 1, 0, 0, 0, 0);
				}
			}
		}
	}

	@Override protected boolean clear() { return !anybodyIn(box(X - 1, 1, Z - 1, X + 2, 9, Z + 2)); }
}
