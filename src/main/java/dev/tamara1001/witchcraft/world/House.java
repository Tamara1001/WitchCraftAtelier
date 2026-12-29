package dev.tamara1001.witchcraft.world;

import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Random;

/** A small timbered house with a gable roof along the x axis and somebody's things inside. */
record House(Site site, Random random, int cx, int cz, int halfX, int halfZ, int tall, Direction front, DyeColor plaster, Block roof, Block ridge) {
	void build(boolean chimney) {
		int h = Terrain.ground(cx, cz);
		for (int x = -halfX - 1; x <= halfX + 1; x++) for (int z = -halfZ - 1; z <= halfZ + 1; z++) {
			int ax = Math.abs(x), az = Math.abs(z);
			for (int y = 1; y < tall + halfZ + 4; y++) site.put(cx + x, h + y, cz + z, Blocks.AIR);
			if (ax > halfX || az > halfZ) continue;
			boolean wall = ax == halfX || az == halfZ, corner = ax == halfX && az == halfZ;
			for (int y = -3; y <= 0; y++) site.put(cx + x, h + y, cz + z, wall ? Blocks.COBBLESTONE : Blocks.SPRUCE_PLANKS);
			for (int y = 1; y <= tall && wall; y++) {
				boolean window = (y == 2 || y == 3) && (az == halfZ && ax == halfX - 2 || ax == halfX && z == 0);
				boolean post = corner || az == halfZ && ax == 1 && halfX > 3;
				if (y == tall) site.put(cx + x, h + y, cz + z, Site.beam(Blocks.STRIPPED_SPRUCE_LOG, az == halfZ ? Direction.Axis.X : Direction.Axis.Z));
				else site.put(cx + x, h + y, cz + z, post ? Blocks.SPRUCE_LOG : window ? Blocks.STAINED_GLASS_PANE.pick(DyeColor.YELLOW) : y == 1 ? Blocks.STONE_BRICKS : Blocks.DYED_TERRACOTTA.pick(plaster));
			}
		}
		for (int z = -halfZ - 1; z <= halfZ + 1; z++) for (int x = -halfX - 1; x <= halfX + 1; x++) {
			int y = h + tall + 1 + halfZ - Math.abs(z);
			site.put(cx + x, y, cz + z, z == 0 ? ridge.defaultBlockState() : Site.stairs(roof, z < 0 ? Direction.SOUTH : Direction.NORTH));
			if (Math.abs(x) == halfX) for (int k = h + tall + 1; k < y; k++) site.put(cx + x, k, cz + z, z == 0 && k == h + tall + 1 ? Blocks.GLASS : Blocks.DYED_TERRACOTTA.pick(plaster));
		}
		furnish(h);
		int fx = front.getStepX(), fz = front.getStepZ(), dx = cx + fx * halfX, dz = cz + fz * halfZ;
		site.door(dx, h + 1, dz, Blocks.SPRUCE_DOOR, front);
		Direction side = front.getClockWise();
		site.put(dx + fx + side.getStepX(), h + 1, dz + fz + side.getStepZ(), Site.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
		site.put(dx + fx - side.getStepX(), h + 1, dz + fz - side.getStepZ(), Blocks.BARREL);
		site.put(dx + fx - side.getStepX(), h + 2, dz + fz - side.getStepZ(), Blocks.LANTERN);
		if (!chimney) return;
		int bx = cx + halfX - 1, bz = cz - halfZ + 1;
		for (int y = 1; y <= tall + halfZ + 3; y++) site.put(bx, h + y, bz, y == 1 ? Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.SOUTH) : Blocks.BRICKS.defaultBlockState());
		site.put(bx, h + tall + halfZ + 4, bz, Blocks.CAMPFIRE);
	}

	private void furnish(int h) {
		int y = h + 1, x0 = cx - halfX + 1, z0 = cz - halfZ + 1, z1 = cz + halfZ - 1;
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) site.put(cx + x, y, cz + z, Blocks.CARPET.pick(x == 0 && z == 0 ? DyeColor.YELLOW : DyeColor.RED));
		TowerBuilder.bed(site, x0, y, z0 + 1, Direction.NORTH, DyeColor.values()[random.nextInt(16)]);
		site.put(x0 + 1, y, z0, Blocks.BARREL);
		site.put(x0 + 1, y + 1, z0, Blocks.POTTED_FERN);
		for (int k = 0; k < 3; k++) site.put(x0, y + k, z1, Blocks.BOOKSHELF);
		site.put(cx + halfX - 1, y, z1, Blocks.CRAFTING_TABLE);
		site.put(cx + halfX - 2, y, z1, Site.topSlab(Blocks.SPRUCE_SLAB));
		site.put(cx + halfX - 2, y + 1, z1, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
		site.put(cx, h + tall + halfZ, cz, Blocks.IRON_CHAIN);
		for (int k = tall; k < tall + halfZ; k++) site.put(cx, h + k, cz, Blocks.IRON_CHAIN);
		site.put(cx, h + tall - 1, cz, Site.hanging(Blocks.LANTERN));
	}
}
