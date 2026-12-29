package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/** Fire: light the three braziers and the flames climb to the top of the beacon, which is seen from the whole valley. */
public final class Braziers extends Challenge {
	public static final int[][] BOWLS = {{-27, 47}, {-22, 49}, {-17, 47}};
	/** The beacon: middle, and height of the bowl at its top. */
	public static final int X = -22, Z = 56, TOP = 14;
	private static final int RING = 6, ALL = (1 << BOWLS.length) - 1;

	private long lastLit;

	public Braziers(Site site) { super(site, "fire", Element.FIRE); }

	@Override
	public void arm() {
		for (int i = 0; i < BOWLS.length; i++) {
			bowl(i, false);
			extinguish("flame." + i);
		}
		for (int ring = 0; ring < 4; ring++) ring(ring, false);
		top(false);
		for (int x = -14; x <= 14; x++) for (int z = -20; z <= 6; z++) for (int y = 1; y <= 5; y++) if (site.get(X + x, y, Z + z).is(Blocks.FIRE)) site.put(X + x, y, Z + z, Blocks.AIR);
	}

	private void bowl(int i, boolean lit) { site.put(BOWLS[i][0], 3, BOWLS[i][1], Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, lit)); }

	private void ring(int ring, boolean lit) {
		var bulb = Blocks.COPPER_BULB.waxed().unaffected().defaultBlockState().setValue(CopperBulbBlock.LIT, lit);
		for (int[] side : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) site.put(X + side[0], 2 + ring * 3, Z + side[1], bulb);
	}

	private void top(boolean lit) {
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) site.put(X + x, TOP, Z + z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, lit).setValue(CampfireBlock.SIGNAL_FIRE, lit));
		extinguish("flame.top");
	}

	/** A flame bigger than a block. */
	private void flame(double x, double y, double z, float size, String tag) {
		extinguish(tag);
		site.prop(site.point(x + 0.5, y, z + 0.5), Blocks.FIRE.defaultBlockState(), new Vector3f(-size / 2, 0, -size / 2), new Vector3f(size, size * 1.15f, size), tag);
	}

	private void extinguish(String tag) {
		for (var flame : site.level.getEntitiesOfClass(Display.BlockDisplay.class, box(X - 12, 0, Z - 14, X + 12, TOP + 4, Z + 5), d -> d.entityTags().contains(tag))) flame.discard();
	}

	@Override
	protected void feel(Spell spell, int age) {
		long now = site.level.getGameTime();
		if (now - lastLit < RING) return;
		for (int i = 0; i < BOWLS.length; i++) {
			int x = BOWLS[i][0], z = BOWLS[i][1];
			if ((progress() & 1 << i) != 0 || !reaches(spell, age, new AABB(site.point(x, 1, z), site.point(x + 1, 4.5, z + 1)))) continue;
			lastLit = now;
			progress(progress() | 1 << i);
			bowl(i, true);
			flame(x, 3.3, z, 1.5f, "flame." + i);
			dust(ParticleTypes.FLAME, x + 0.5, 4, z + 0.5, 30, 0.4, 0.06);
			dust(ParticleTypes.LAVA, x + 0.5, 4, z + 0.5, 8, 0.3, 0);
			sound(x, 3, z, SoundEvents.FIRECHARGE_USE, 2, 0.8f);
			chime(x, 3, z, Integer.bitCount(progress()) - 1);
			if (progress() == ALL) solve(true);
			return;
		}
	}

	@Override
	protected void run(int age) {
		int start = 16;
		if (age >= start && age < start + RING * 4 && (age - start) % RING == 0) {
			int ring = (age - start) / RING, y = 2 + ring * 3;
			ring(ring, true);
			dust(ParticleTypes.FLAME, X + 0.5, y + 0.5, Z + 0.5, 60, 1.3, 0.05);
			sound(X, y, Z, SoundEvents.BLAZE_SHOOT, 3, 0.6f + ring * 0.15f);
			chime(X, y, Z, ring + 2);
		}
		if (age == start + RING * 5) {
			top(true);
			flame(X, TOP + 0.4, Z, 4.5f, "flame.top");
			dust(ParticleTypes.EXPLOSION, X + 0.5, TOP + 1, Z + 0.5, 4, 0.8, 0);
			dust(ParticleTypes.LAVA, X + 0.5, TOP + 1, Z + 0.5, 60, 1, 0);
			dust(ParticleTypes.FLAME, X + 0.5, TOP + 1, Z + 0.5, 150, 0.6, 0.22);
			sound(X, TOP, Z, SoundEvents.GENERIC_EXPLODE.value(), 4, 0.7f);
		}
		if (age > start + RING * 5 && age % 8 == 0) dust(ParticleTypes.FLAME, X + 0.5, TOP + 2, Z + 0.5, 5, 1, 0.03);
	}
}
