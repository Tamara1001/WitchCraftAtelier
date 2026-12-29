package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Deque;
import java.util.Random;

/**
 * A village with its castle, made to be destroyed: thin walls, tall towers and nothing harder than stone bricks, so
 * every element does something to it. {@code /atelier reset} puts it back.
 */
final class CastleBuilder {
	private static final int CX = Zone.CASTLE.x, FRONT = 44, BACK = 57, SIDE = 10;

	private final Site site;
	private final Random random;

	CastleBuilder(Site site, Random random) {
		this.site = site;
		this.random = random;
	}

	void plan(Deque<Runnable> later) {
		later.add(this::ground);
		later.add(this::walls);
		later.add(() -> { tower(CX - SIDE, FRONT, 9); tower(CX + SIDE, FRONT, 9); });
		later.add(() -> { tower(CX - SIDE, BACK - 1, 11); tower(CX + SIDE, BACK - 1, 11); });
		later.add(this::keep);
		later.add(() -> new House(site, random, CX - 8, 37, 3, 2, 3, Direction.EAST, DyeColor.YELLOW, Blocks.BRICK_STAIRS, Blocks.BRICKS).build(false));
		later.add(() -> new House(site, random, CX + 8, 37, 3, 2, 3, Direction.WEST, DyeColor.LIGHT_BLUE, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS).build(false));
		later.add(this::yard);
	}

	private Block stone() {
		int n = random.nextInt(12);
		return n < 8 ? Blocks.STONE_BRICKS : n < 10 ? Blocks.CRACKED_STONE_BRICKS : n == 10 ? Blocks.ANDESITE : Blocks.MOSSY_STONE_BRICKS;
	}

	private void ground() {
		for (int x = CX - SIDE - 2; x <= CX + SIDE + 2; x++) for (int z = FRONT - 2; z <= BACK + 2; z++) {
			for (int y = Math.min(0, Terrain.ground(x, z)); y <= 0; y++) site.put(x, y, z, y < 0 ? Blocks.DIRT : Blocks.GRASS_BLOCK);
			for (int y = 1; y < 24; y++) site.put(x, y, z, Blocks.AIR);
			if (x > CX - SIDE && x < CX + SIDE && z > FRONT && z < BACK) site.put(x, 0, z, random.nextInt(3) == 0 ? Blocks.GRAVEL : random.nextInt(4) == 0 ? Blocks.COARSE_DIRT : Blocks.COBBLESTONE);
		}
		for (int z = 36; z <= FRONT; z++) for (int x = CX - 1; x <= CX + 1; x++) site.on(x, 0, z, random.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.COBBLESTONE);
	}

	private void wall(int x, int z, boolean along) {
		for (int y = 1; y <= 5; y++) site.put(x, y, z, stone());
		if (Math.floorMod(along ? x - CX : z, 2) == 0) site.put(x, 6, z, Blocks.STONE_BRICKS);
	}

	private void walls() {
		for (int x = CX - SIDE + 2; x <= CX + SIDE - 2; x++) {
			wall(x, FRONT, true);
			wall(x, BACK - 1, true);
			// A walk behind the battlements.
			site.put(x, 4, FRONT + 1, Site.topSlab(Blocks.SPRUCE_SLAB));
		}
		for (int z = FRONT + 2; z <= BACK - 3; z++) {
			wall(CX - SIDE, z, false);
			wall(CX + SIDE, z, false);
		}
		// The gate, between two turrets.
		for (int x = -3; x <= 3; x++) for (int y = 1; y <= 8; y++) {
			boolean open = Math.abs(x) <= 1 && y <= 4, arch = Math.abs(x) == 1 && y == 4;
			for (int z = FRONT - 1; z <= FRONT + 1; z++) site.put(CX + x, y, z, open && !arch ? Blocks.AIR : y == 8 ? Math.abs(x) % 2 == 1 ? Blocks.STONE_BRICKS : Blocks.AIR : stone());
		}
		for (int x = -1; x <= 1; x++) site.put(CX + x, 4, FRONT, Blocks.OAK_FENCE);
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 3; y <= 6; y++) site.put(CX + side * 2, y, FRONT - 2, Blocks.WOOL.pick(y == 5 ? DyeColor.YELLOW : DyeColor.BLUE));
			site.put(CX + side * 4, 3, FRONT - 1, Site.hanging(Blocks.LANTERN));
			site.put(CX + side * 4, 4, FRONT - 1, Blocks.OAK_FENCE);
		}
	}

	private void tower(int cx, int cz, int tall) {
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2, wall = Math.abs(x) == 2 || Math.abs(z) == 2;
			if (corner) continue;
			for (int y = 1; y <= tall; y++) {
				boolean slit = (y == 4 || y == tall - 1) && (x == 0 || z == 0);
				site.put(cx + x, y, cz + z, wall ? slit ? Blocks.GLASS : stone() : y % 4 == 0 ? Blocks.OAK_PLANKS : Blocks.AIR);
			}
		}
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			double d = Math.hypot(x, z);
			if (d < 3.3 && d > 1.5) site.put(cx + x, tall + 1, cz + z, Blocks.OAK_PLANKS);
			for (int y = 0; y < 7; y++) if (d <= 3.5 * (1 - y / 7.0) + 0.3 && d > 3.5 * (1 - y / 7.0) - 1.4) site.put(cx + x, tall + 2 + y, cz + z, (x + y + z) % 4 == 0 ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE);
		}
		site.put(cx, tall + 2, cz, Blocks.LANTERN);
		flag(cx, tall + 9, cz, DyeColor.YELLOW);
	}

	private void flag(int x, int y, int z, DyeColor color) {
		for (int k = 0; k < 4; k++) site.put(x, y + k, z, Blocks.OAK_FENCE);
		for (int k = 1; k <= 3; k++) for (int h = 2; h <= 3; h++) if (k < 3 || h == 3) site.put(x + k, y + h, z, Blocks.WOOL.pick(color));
	}

	/** The hall: two floors with their furniture and a steep roof. */
	private void keep() {
		int z0 = 50, z1 = 55, half = 5, tall = 9;
		for (int x = -half; x <= half; x++) for (int z = z0; z <= z1; z++) for (int y = 1; y <= tall; y++) {
			boolean corner = Math.abs(x) == half && (z == z0 || z == z1), wall = Math.abs(x) == half || z == z0 || z == z1;
			boolean window = (y == 6 || y == 7 || y == 3) && (z == z0 && Math.abs(x) % 2 == 1 && Math.abs(x) < 5 && (y > 3 || Math.abs(x) == 3) || Math.abs(x) == half && z == 52);
			Block block = !wall ? y == 5 ? Blocks.OAK_PLANKS : Blocks.AIR : corner ? Blocks.STONE_BRICKS : window ? Blocks.STAINED_GLASS.pick(y == 3 ? DyeColor.YELLOW : DyeColor.LIGHT_BLUE) : y == 5 || y == tall ? Blocks.STRIPPED_OAK_WOOD : y < 5 ? stone() : Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE);
			site.put(CX + x, y, z, block);
		}
		for (int k = 0; k < 4; k++) for (int x = -half - 1; x <= half + 1; x++) {
			int y = tall + 1 + k * 2, a = z0 - 1 + k, b = z1 + 1 - k;
			for (int step = 0; step < 2; step++) for (int z : new int[] {a, b}) site.put(CX + x, y + step, z, (x + k * 2 + step) % 5 == 0 ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE);
			if (Math.abs(x) == half) for (int z = a + 1; z < b; z++) for (int step = 0; step < 2; step++) site.put(CX + x, y + step, z, Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE));
		}
		for (int x = -half; x <= half; x += 2) site.put(CX + x, tall + 9, 52, Blocks.OAK_FENCE);
		flag(CX - half, tall + 9, 53, DyeColor.RED);
		flag(CX + half, tall + 9, 53, DyeColor.RED);
		site.door(CX, 1, z0, Blocks.OAK_DOOR, Direction.NORTH);
		for (int x = -2; x <= 2; x++) site.put(CX + x, 1, 53, x == 0 ? Site.stairs(Blocks.OAK_STAIRS, Direction.SOUTH) : Site.topSlab(Blocks.OAK_SLAB));
		for (int x = -1; x <= 1; x++) for (int z = 51; z <= 52; z++) site.put(CX + x, 1, z, Blocks.CARPET.pick(DyeColor.RED));
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 1; y <= 3; y++) site.put(CX + side * 4, y, 54, Blocks.BOOKSHELF);
			site.put(CX + side * 4, 1, 51, Blocks.BARREL);
			site.put(CX + side * 2, 2, 53, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
			site.put(CX + side * 3, 4, 52, Site.hanging(Blocks.LANTERN));
			site.put(CX + side * 3, 8, 52, Blocks.OAK_FENCE);
			site.put(CX + side * 3, 7, 52, Site.hanging(Blocks.LANTERN));
			site.put(CX + side * 3, 9, 52, Blocks.OAK_PLANKS);
		}
		TowerBuilder.bed(site, CX, 6, 53, Direction.SOUTH, DyeColor.BLUE);
	}

	/** Life between the walls: a well, a stall, hay and laundry. */
	private void yard() {
		int wx = CX - 5, wz = 47;
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) site.put(wx + x, 1, wz + z, x == 0 && z == 0 ? Blocks.WATER : Blocks.COBBLESTONE);
		for (int side = -1; side <= 1; side += 2) for (int y = 2; y <= 3; y++) site.put(wx + side, y, wz, Blocks.OAK_FENCE);
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) site.put(wx + x, 4, wz + z, Blocks.OAK_SLAB);
		int sx = CX + 5;
		for (int x = -1; x <= 2; x++) {
			site.put(sx + x, 1, 47, x % 2 == 0 ? Blocks.BARREL : Blocks.HAY_BLOCK);
			for (int z = 46; z <= 48; z++) site.put(sx + x, 4, z, Blocks.WOOL.pick(Math.floorMod(x, 2) == 0 ? DyeColor.RED : DyeColor.WHITE));
		}
		for (int x = -1; x <= 2; x += 3) for (int y = 1; y <= 3; y++) for (int z = 46; z <= 48; z += 2) site.put(sx + x, y, z, Blocks.OAK_FENCE);
		site.put(sx, 2, 47, Blocks.POTTED_RED_TULIP);
		for (int[] hay : new int[][] {{CX - 8, 53}, {CX - 8, 54}, {CX - 7, 54}, {CX + 8, 52}, {CX + 8, 53}}) for (int y = 1; y <= 1 + random.nextInt(2); y++) site.put(hay[0], y, hay[1], Blocks.HAY_BLOCK);
		site.easel(CX - 4, Terrain.ground(CX - 4, 32) + 1, 32, Direction.NORTH, CanvasStyle.POSTER, "earth_crush");
		site.easel(CX + 1, Terrain.ground(CX + 1, 31) + 1, 31, Direction.NORTH, CanvasStyle.POSTER, "thrown_rock");
		site.easel(CX + 6, Terrain.ground(CX + 6, 32) + 1, 32, Direction.NORTH, CanvasStyle.POSTER, "fire_twister");
		site.easel(CX + 10, Terrain.ground(CX + 10, 32) + 1, 32, Direction.NORTH, CanvasStyle.POSTER, "");
		site.board(CX - 8, Terrain.ground(CX - 8, 31) + 1, 31, Direction.NORTH, "castle");
	}
}
