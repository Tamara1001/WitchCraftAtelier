package dev.tamara1001.witchcraft.world;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fire lit by spells. It looks like any other fire but it follows its own rules: it burns out by itself, jumps only a
 * couple of times and eats a few leaves on its way, so a spell can't take the whole valley with it.
 */
public final class SpellFires {
	private static final int MAX = 180, MAX_JUMPS = 2;
	private static final Map<ServerLevel, Map<BlockPos, Integer>> FIRES = new HashMap<>();

	private SpellFires() {}

	public static void ignite(ServerLevel level, BlockPos pos) { ignite(level, pos.immutable(), 0); }

	private static void ignite(ServerLevel level, BlockPos pos, int jumps) {
		var fires = FIRES.computeIfAbsent(level, l -> new LinkedHashMap<>());
		BlockState there = level.getBlockState(pos);
		if (fires.size() >= MAX || !there.getFluidState().isEmpty() || !(there.isAir() || there.is(Blocks.LIGHT) || there.canBeReplaced()) || there.is(BlockTags.FIRE)) return;
		BlockState fire = BaseFireBlock.getState(level, pos);
		if (!fire.canSurvive(level, pos)) return;
		// Over grass and flowers it leaves nothing behind.
		if (!there.isAir()) level.removeBlock(pos, false);
		AtelierData.of(level).raise(level, pos, fire, 70 + level.getRandom().nextInt(90));
		fires.put(pos, jumps);
	}

	/** Whether a fire is ours, and Minecraft should leave it alone. */
	public static boolean owns(ServerLevel level, BlockPos pos) {
		var fires = FIRES.get(level);
		return fires != null && fires.containsKey(pos);
	}

	public static void tick(ServerLevel level) {
		var fires = FIRES.get(level);
		if (fires == null || fires.isEmpty() || level.getGameTime() % 5 != 0) return;
		RandomSource random = level.getRandom();
		for (var e : Map.copyOf(fires).entrySet()) {
			BlockPos pos = e.getKey();
			if (!level.getBlockState(pos).is(BlockTags.FIRE)) {
				fires.remove(pos);
				for (Direction side : Direction.values()) {
					BlockPos fuel = pos.relative(side);
					if (random.nextInt(4) == 0 && level.getBlockState(fuel).is(BlockTags.LEAVES)) level.destroyBlock(fuel, false);
				}
			} else if (e.getValue() < MAX_JUMPS && random.nextInt(22) == 0) {
				BlockPos to = pos.offset(random.nextInt(3) - 1, random.nextInt(3) - 1 + random.nextInt(2), random.nextInt(3) - 1);
				for (Direction side : Direction.values())
					if (level.getBlockState(to.relative(side)).ignitedByLava()) {
						ignite(level, to, e.getValue() + 1);
						break;
					}
			}
		}
	}

	public static void clear(ServerLevel level) { FIRES.remove(level); }

	public static void forget() { FIRES.clear(); }
}
