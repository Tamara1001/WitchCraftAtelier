package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Earth: a stone giant keeps its mouth shut with bricks. Break them and it wakes up. */
public final class SealedTemple extends Challenge {
	/** Front of the face, which looks west, and its middle. */
	public static final int X = 56, Z = -30;
	/** Pillars that come out of the ground on both sides of the way. */
	public static final int[] PILLARS = {52, 48, 44, 40};
	public static final int ASIDE = 5;
	private static final int TALL = 5, MOUTH = 2, MOUTH_TOP = 4;

	private long lastEarth = -1000;

	public SealedTemple(Site site) { super(site, "earth", Element.EARTH); }

	/**
	 * The face, from the top to the bottom and from the left to the right of who looks at it: how far each block comes
	 * out. Space is nothing, e the eyes, m the mouth.
	 */
	private static final String[] FACE = {
		"    0000000    ",
		"  00000000000  ",
		" 0000000000000 ",
		" 0011100011100 ",
		"001111101111100",
		"000ee01210ee000",
		"000ee01210ee000",
		"000000121000000",
		"000001222100000",
		"001111111111100",
		"0000mmmmmmm0000",
		"00000mmmmm00000",
		"00000mmmmm00000",
		"00000mmmmm00000"};

	private static BlockState skin(int x, int y, int z) {
		int n = Math.floorMod(x * 7 + y * 13 + z * 29 + (y * z >> 1), 17);
		return (n < 9 ? Blocks.STONE_BRICKS : n < 12 ? Blocks.MOSSY_STONE_BRICKS : n < 15 ? Blocks.ANDESITE : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
	}

	private void face() {
		for (int row = 0; row < FACE.length; row++)
			for (int i = 0; i < 15; i++) {
				char c = FACE[row].charAt(i);
				int y = FACE.length - row, z = Z - 7 + i;
				if (c == ' ') continue;
				if (c == 'm') {
					for (int d = 0; d < 2; d++) site.put(X + d, y, z, y > MOUTH_TOP - 1 && Math.abs(z - Z) > MOUTH ? skin(X, y, z) : (y + z + d) % 3 == 0 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.MUD_BRICKS.defaultBlockState());
					continue;
				}
				for (int d = 0; d < 2; d++) site.put(X + d, y, z, skin(X + d, y, z));
				if (c == 'e') site.put(X, y, z, Blocks.AIR);
				else for (int d = 1; d <= c - '0'; d++) site.put(X - d, y, z, skin(X - d, y, z));
			}
	}

	private void eyes(boolean lit) {
		for (int side = -1; side <= 1; side += 2) for (int y = 8; y <= 9; y++) for (int i = 3; i <= 4; i++)
			site.put(X + 1, y, Z + side * i, i == 3 && y == 8 ? Blocks.COPPER_BULB.waxed().unaffected().defaultBlockState().setValue(CopperBulbBlock.LIT, lit) : (lit ? Blocks.SHROOMLIGHT : Blocks.POLISHED_BLACKSTONE).defaultBlockState());
	}

	/** One pillar with {@code tall} blocks out of the ground. */
	private void pillar(int x, int z, int tall) {
		for (int y = 1; y <= TALL + 1; y++) {
			Block block = y > tall ? Blocks.AIR : y == tall ? Blocks.CHISELED_TUFF_BRICKS : Blocks.TUFF_BRICKS;
			site.put(x, y, z, tall == TALL && y == TALL + 1 ? Blocks.LANTERN : block);
		}
	}

	@Override
	public void arm() {
		face();
		eyes(false);
		for (int x : PILLARS) for (int side = -1; side <= 1; side += 2) pillar(x, Z + side * ASIDE, 0);
	}

	@Override
	protected void feel(Spell spell, int age) { if (spell.origin().distanceTo(site.point(X, 2, Z)) < 40) lastEarth = site.level.getGameTime(); }

	/** Somebody fits through the wall. */
	private boolean open() {
		for (int z = Z - MOUTH; z <= Z + MOUTH; z++) {
			boolean way = true;
			for (int d = 0; d < 2; d++) for (int y = 1; y <= 2; y++) way &= !site.get(X + d, y, z).blocksMotion();
			if (way) return true;
		}
		return false;
	}

	@Override
	protected void idle() {
		long now = site.level.getGameTime();
		if (now % 4 == 0 && now - lastEarth < 160 && open()) solve(true);
	}

	@Override
	protected void run(int age) {
		if (age == 4) {
			// What was left of the wall falls too.
			for (int z = Z - MOUTH; z <= Z + MOUTH; z++) for (int y = 1; y <= MOUTH_TOP; y++) for (int d = 0; d < 2; d++) {
				BlockState rest = site.get(X + d, y, z);
				if (rest.isAir()) continue;
				site.level.levelEvent(2001, site.at(X + d, y, z), Block.getId(rest));
				site.put(X + d, y, z, Blocks.AIR);
			}
		}
		if (age == 12) {
			eyes(true);
			sound(X - 2, 8, Z, SoundEvents.RAVAGER_ROAR, 3, 0.5f);
			sound(X - 2, 8, Z, SoundEvents.RESPAWN_ANCHOR_CHARGE, 2, 0.7f);
			for (int side = -1; side <= 1; side += 2) dust(ParticleTypes.FLAME, X - 0.3, 9, Z + 0.5 + side * 3.5, 25, 0.4, 0.03);
		}
		for (int i = 0; i < PILLARS.length; i++) {
			int step = age - 24 - i * 7;
			if (step < 0 || step % 3 != 0 || step / 3 >= TALL) continue;
			for (int side = -1; side <= 1; side += 2) {
				int z = Z + side * ASIDE;
				pillar(PILLARS[i], z, step / 3 + 1);
				dust(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TUFF.defaultBlockState()), PILLARS[i] + 0.5, 1.2, z + 0.5, 20, 0.5, 0.1);
			}
			if (step == 0) {
				sound(PILLARS[i], 1, Z, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.5f, 0.6f + i * 0.1f);
				chime(PILLARS[i], 2, Z, i);
			}
		}
	}

	@Override protected boolean clear() { return !anybodyIn(box(X - 3, 0, Z - 5, X + 12, 7, Z + 6)); }
}
