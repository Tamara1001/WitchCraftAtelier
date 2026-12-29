package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.challenge.Braziers;
import dev.tamara1001.witchcraft.challenge.Challenges.Emblem;
import dev.tamara1001.witchcraft.challenge.Cistern;
import dev.tamara1001.witchcraft.challenge.CrystalCave;
import dev.tamara1001.witchcraft.challenge.SealedTemple;
import dev.tamara1001.witchcraft.challenge.Windmill;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;

import java.util.Deque;
import java.util.Random;

/** Everything around the tower: the plaza, the place of each element and the corners to rest. The parts that move belong to the challenges. */
final class ZoneBuilder {
	private final Site site;
	private final Random random;

	ZoneBuilder(Site site, Random random) {
		this.site = site;
		this.random = random;
	}

	void plan(Deque<Runnable> later) {
		later.add(this::plaza);
		later.add(this::lake);
		later.add(this::cistern);
		later.add(this::fire);
		later.add(this::wind);
		later.add(this::earth);
		later.add(this::cave);
		later.add(this::meadow);
		later.add(this::circle);
		later.add(() -> new House(site, random, Zone.CABIN_NORTH.x, Zone.CABIN_NORTH.z, 4, 3, 4, Direction.SOUTH, DyeColor.WHITE, Blocks.BRICK_STAIRS, Blocks.BRICKS).build(true));
		later.add(() -> new House(site, random, Zone.CABIN_FOREST.x, Zone.CABIN_FOREST.z, 4, 3, 4, Direction.EAST, DyeColor.WHITE, Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE).build(true));
		later.add(this::stall);
	}

	private Block pick(Block... blocks) { return blocks[random.nextInt(blocks.length)]; }

	// ---------------------------------------------------------------- plaza

	/** A seal of stone in front of the tower, with a pillar for each element. */
	private void plaza() {
		int cx = Zone.PLAZA.x, cz = Zone.PLAZA.z;
		for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
			double d = Math.hypot(x, z);
			if (d > 7.6) continue;
			boolean ring = d > 5.6 && d < 6.5, cross = d < 5.6 && (x == 0 || z == 0), eye = d < 2.3 && d > 1.4;
			site.on(cx + x, 0, cz + z, ring || eye ? Blocks.CUT_COPPER.waxed().weathered() : cross ? Blocks.CUT_COPPER.waxed().oxidized() : d > 6.5 ? pick(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE) : pick(Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.ANDESITE));
		}
		for (Emblem e : Emblem.values()) {
			site.on(e.x, 1, e.z, Blocks.CHISELED_TUFF_BRICKS);
			for (int y = 2; y < Emblem.HEIGHT; y++) site.on(e.x, y, e.z, Blocks.TUFF_BRICK_WALL);
			site.on(e.x, Emblem.HEIGHT + 1, e.z, Blocks.CUT_COPPER_SLAB.waxed().unaffected());
			for (Direction side : Direction.Plane.HORIZONTAL) site.on(e.x + side.getStepX(), 1, e.z + side.getStepZ(), Site.stairs(Blocks.TUFF_BRICK_STAIRS, side.getOpposite()));
		}
		for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 3; k++) {
			site.on(cx + side * 8, 1, cz - 2 + k * 2 - 4, Site.leaves(k == 1 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
			site.on(cx + side * 7, 1, cz + 6, Site.stairs(Blocks.SPRUCE_STAIRS, side > 0 ? Direction.EAST : Direction.WEST));
			site.on(cx + side * 7, 1, cz + 5, Site.stairs(Blocks.SPRUCE_STAIRS, side > 0 ? Direction.EAST : Direction.WEST));
		}
		site.board(-5, 1, 7, Direction.NORTH, "valley");
	}

	// ---------------------------------------------------------------- water

	private void lake() {
		// Waterfall from the western cliff, and the stream it feeds.
		for (int x = -78; x <= -48; x++)
			for (int z = 11; z <= 16; z++) {
				int h = Terrain.ground(x, z);
				boolean edge = z == 11 || z == 16;
				if (Terrain.lakeDepth(x, z) > 0) continue;
				if (x < -60) {
					site.put(x, h, z, edge ? pick(Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK) : Blocks.WATER);
					if (!edge) for (int y = h; y > Terrain.ground(x + 1, z); y--) site.put(x + 1, y, z, Blocks.WATER);
				} else site.put(x, h, z, edge ? pick(Blocks.SAND, Blocks.GRAVEL, Blocks.MOSSY_COBBLESTONE) : Blocks.WATER);
			}
		// A pier with its posts, and a small roof to sit and look at the waterfall.
		for (int x = -27; x <= -18; x++) for (int z = 13; z <= 15; z++) {
			site.put(x, 0, z, Blocks.SPRUCE_PLANKS);
			if (x % 4 == 0 && z != 14) for (int y = -5; y < 0; y++) site.put(x, y, z, Blocks.STRIPPED_SPRUCE_LOG);
			for (int y = 1; y < 4; y++) site.put(x, y, z, Blocks.AIR);
		}
		for (int z = 13; z <= 15; z += 2) {
			site.put(-27, 1, z, Blocks.SPRUCE_FENCE);
			site.put(-27, 2, z, Blocks.LANTERN);
			site.put(-20, 1, z, Blocks.SPRUCE_FENCE);
		}
		for (int i = 0; i < 90; i++) {
			int x = Zone.LAKE.x + random.nextInt(34) - 17, z = Zone.LAKE.z + random.nextInt(26) - 13;
			double d = Terrain.lakeDepth(x, z);
			if (d > 0.03 && d < 0.3 && site.get(x, 0, z).isAir()) site.put(x, 0, z, Blocks.LILY_PAD);
			else if (d > -0.12 && d <= -0.02 && site.get(x, 0, z).is(Blocks.SAND) && x < -22) for (int y = 1; y <= 1 + random.nextInt(3); y++) site.put(x, y, z, Blocks.SUGAR_CANE);
			else if (d > 0.3 && random.nextInt(2) == 0) site.put(x, Terrain.ground(x, z) + 1, z, Blocks.SEAGRASS);
		}
		site.easel(-16, Terrain.ground(-16, 11) + 1, 11, Direction.EAST, CanvasStyle.LARGE, "wave");
		// Blank, at the end of the pier: whatever is drawn there leaves over the water.
		site.floating(-25.5, 2.4, 14.5, Direction.EAST, CanvasStyle.LARGE, "");
	}

	/** A tank of glass on four pillars, a spout and the wheel it moves. */
	private void cistern() {
		int cx = Cistern.X, cz = Cistern.Z, top = Cistern.BOTTOM + Cistern.LAYERS;
		site.disc(cx + 4, cz, 8, (x, z) -> pick(Blocks.STONE_BRICKS, Blocks.PRISMARINE, Blocks.ANDESITE, Blocks.MOSSY_STONE_BRICKS).defaultBlockState());
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			int ax = Math.abs(x), az = Math.abs(z), a = Math.max(ax, az);
			for (int y = -4; y <= 0; y++) site.put(cx + x, y, cz + z, Blocks.STONE_BRICKS);
			for (int y = 1; y < 11; y++) site.put(cx + x, y, cz + z, Blocks.AIR);
			if (a == 4 && ax != az) site.put(cx + x, 1, cz + z, Site.stairs(Blocks.STONE_BRICK_STAIRS, ax == 4 ? x < 0 ? Direction.EAST : Direction.WEST : z < 0 ? Direction.SOUTH : Direction.NORTH));
			if (a == 4) continue;
			site.put(cx + x, 1, cz + z, a == 3 ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS);
			if (a < 3) continue;
			for (int y = Cistern.BOTTOM; y <= top; y++) site.put(cx + x, y, cz + z, ax == az || y == top ? Blocks.DARK_PRISMARINE : Blocks.GLASS);
			if (ax != az) site.put(cx + x, top + 1, cz + z, Blocks.CUT_COPPER_SLAB.waxed().oxidized());
		}
		// The spout pours on the wheel, and a channel takes the water to the lake.
		int spout = top - 1, z0 = cz + 4;
		site.put(cx, spout - 1, cz + 3, Blocks.DARK_PRISMARINE);
		site.put(cx, spout - 1, z0, Blocks.DARK_PRISMARINE);
		for (int side = -1; side <= 1; side += 2) {
			site.put(cx + side, spout, cz + 3, Blocks.DARK_PRISMARINE);
			for (int y = spout - 1; y <= spout; y++) site.put(cx + side, y, z0, Blocks.DARK_PRISMARINE);
		}
		site.put(cx, spout - 2, z0, Site.eave(Blocks.DARK_PRISMARINE_STAIRS, Direction.NORTH));
		for (int z = z0 + 1; z < 7; z++) for (int x = -2; x <= 2; x++) {
			if (Terrain.lakeDepth(cx + x, z) > 0.12) continue;
			for (int y = 1; y < 8; y++) site.put(cx + x, y, z, Blocks.AIR);
			site.put(cx + x, -3, z, Blocks.STONE_BRICKS);
			site.put(cx + x, -2, z, Blocks.STONE_BRICKS);
			site.put(cx + x, -1, z, Math.abs(x) == 2 ? Blocks.STONE_BRICKS : Blocks.WATER);
			site.put(cx + x, 0, z, Math.abs(x) == 2 ? Blocks.STONE_BRICKS : Blocks.AIR);
		}
		for (int x = -2; x <= 2; x += 4) for (int y = 1; y <= 3; y++) site.put(cx + x, y, cz + 8, Blocks.STRIPPED_SPRUCE_LOG);
		site.easel(cx + 10, 1, cz, Direction.EAST, CanvasStyle.LARGE, "water_jet");
		site.board(cx + 9, 1, cz - 4, Direction.EAST, "water");
	}

	// ---------------------------------------------------------------- fire

	private void fire() {
		int cx = Zone.FIRE.x, cz = Zone.FIRE.z;
		site.disc(cx, cz + 1, 10, (x, z) -> pick(Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.TUFF, Blocks.COARSE_DIRT, Blocks.BLACKSTONE, Blocks.BASALT).defaultBlockState());
		for (int[] bowl : Braziers.BOWLS) {
			site.on(bowl[0], 1, bowl[1], Blocks.CHISELED_POLISHED_BLACKSTONE);
			site.on(bowl[0], 2, bowl[1], Blocks.POLISHED_BLACKSTONE_BRICKS);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				site.on(bowl[0] + side.getStepX(), 1, bowl[1] + side.getStepZ(), Site.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, side.getOpposite()));
				site.on(bowl[0] + side.getStepX(), 2, bowl[1] + side.getStepZ(), Site.eave(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, side.getOpposite()));
			}
		}
		// The beacon: a dark spire with a claw at the top.
		int bx = Braziers.X, bz = Braziers.Z, top = Braziers.TOP;
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			int ax = Math.abs(x), az = Math.abs(z), a = Math.max(ax, az);
			boolean corner = ax == az;
			for (int y = -3; y <= 0; y++) if (a < 4) site.put(bx + x, y, bz + z, Blocks.POLISHED_BLACKSTONE_BRICKS);
			for (int y = 1; y <= top + 5; y++) {
				Block block = Blocks.AIR;
				if (a <= 1 && y < top) block = (x * 3 + y * 5 + z) % 7 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS;
				else if (a == 2 && (ax == 0 || az == 0) && y < top - 1) block = Blocks.POLISHED_BASALT;
				else if (a == 2 && corner && y < 5) block = Blocks.BLACKSTONE;
				else if (a == 3 && corner && y < 3) block = Blocks.BLACKSTONE;
				else if (a == 2 && y == top - 1 || a == 3 && y == top && !corner || a == 2 && y == top) block = Blocks.POLISHED_BLACKSTONE_BRICKS;
				else if (a == 3 && corner && y > top && y < top + 3) block = Blocks.BASALT;
				else if (a == 2 && corner && y == top + 4 || a == 3 && corner && (y == top + 3 || y == top)) block = Blocks.BASALT;
				if (Terrain.ground(bx + x, bz + z) < y || block != Blocks.AIR || a < 4) site.put(bx + x, y, bz + z, block);
			}
		}
		// Things to burn, away from the way.
		for (int[] t : new int[][] {{-9, -3}, {-10, 0}, {-9, 3}}) for (int y = 1; y <= 3; y++) site.on(cx + t[0], y, cz + t[1], y == 3 ? Blocks.TARGET : Blocks.HAY_BLOCK);
		for (int x = 0; x < 2; x++) for (int y = 1; y <= 3 - x; y++) for (int z = 0; z < 2; z++) site.on(cx + 9 + x, y, cz + z, y == 3 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE);
		for (int i = 0; i < 4; i++) deadTree(cx + new int[] {-12, 11, -8, 13}[i], cz + new int[] {5, 6, -9, -4}[i], 3 + random.nextInt(3));
		site.easel(cx, 1, cz - 7, Direction.NORTH, CanvasStyle.LARGE, "fire_wall");
		site.easel(cx + 4, 1, cz - 7, Direction.NORTH, CanvasStyle.LARGE, "fire_twister");
		site.board(cx - 5, 1, cz - 7, Direction.NORTH, "fire");
	}

	private void deadTree(int x, int z, int tall) {
		for (int y = 1; y <= tall; y++) site.on(x, y, z, Blocks.STRIPPED_DARK_OAK_LOG);
		int h = Terrain.ground(x, z);
		for (int i = 0; i < 2; i++) {
			Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(site.level.getRandom());
			site.put(x + side.getStepX(), h + tall - i, z + side.getStepZ(), Site.beam(Blocks.STRIPPED_DARK_OAK_LOG, side.getAxis()));
		}
	}

	// ---------------------------------------------------------------- wind

	private void wind() {
		int mx = Windmill.X, mz = Windmill.Z, tall = 13;
		for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
			// An octagon, measured with the largest of its two norms.
			double d = Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * 0.72);
			for (int y = -4; y <= 0; y++) if (d <= 5) site.put(mx + x, y, mz + z, Blocks.COBBLESTONE);
			for (int y = 1; y <= tall; y++) {
				double r = 4.4 - y * 0.085;
				if (d > r) continue;
				boolean wall = d > r - 1;
				Block block = !wall ? y == 6 ? Blocks.SPRUCE_PLANKS : Blocks.AIR : y <= 2 ? pick(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE)
					: y == 6 || y == tall ? Blocks.STRIPPED_DARK_OAK_WOOD : Math.abs(x) == Math.abs(z) || Math.abs(Math.abs(x) - Math.abs(z)) == 1 && Math.abs(x) + Math.abs(z) > 4 ? Blocks.DARK_OAK_WOOD : Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE);
				site.put(mx + x, y, mz + z, block);
			}
			for (int y = 0; y <= 7; y++) if (d <= 5.2 * Math.pow(1 - y / 8.0, 0.8) + 0.2) site.put(mx + x, tall + 1 + y, mz + z, y == 0 ? Blocks.DARK_OAK_PLANKS : (x + y + z) % 5 == 0 ? Blocks.CUT_COPPER.waxed().weathered() : Blocks.CUT_COPPER.waxed().oxidized());
		}
		site.door(mx, 1, mz - 4, Blocks.SPRUCE_DOOR, Direction.NORTH);
		for (int[] w : new int[][] {{-4, 0}, {4, 0}}) for (int y : new int[] {4, 9}) site.put(mx + w[0] - (y == 9 ? Integer.signum(w[0]) : 0), y, mz + w[1], Blocks.STAINED_GLASS.pick(DyeColor.YELLOW));
		// Inside: the millstone, sacks and the ladder to the loft.
		site.put(mx, 1, mz, Blocks.SMOOTH_STONE);
		site.put(mx, 2, mz, Blocks.GRINDSTONE);
		for (int y = 3; y <= 6; y++) site.put(mx, y, mz, Blocks.STRIPPED_DARK_OAK_LOG);
		site.put(mx + 2, 1, mz + 1, Blocks.HAY_BLOCK);
		site.put(mx + 2, 2, mz + 1, Blocks.HAY_BLOCK);
		site.put(mx + 1, 1, mz + 2, Blocks.BARREL);
		site.put(mx - 2, 1, mz + 1, Blocks.BARREL);
		site.put(mx - 2, 1, mz, Blocks.WOOL.pick(DyeColor.WHITE));
		site.put(mx - 1, 5, mz - 1, Site.hanging(Blocks.LANTERN));
		for (int side = -1; side <= 1; side += 2) site.put(mx + side, 3, mz - 5, Blocks.AIR);
		site.put(mx + 2, 1, mz - 5, Blocks.BARREL);
		site.put(mx + 3, 1, mz - 5, Blocks.HAY_BLOCK);

		for (int[] b : Windmill.BELLS) {
			for (int side = -1; side <= 1; side += 2) {
				for (int y = 1; y <= 5; y++) site.on(b[0] + side, y, b[1], Blocks.STRIPPED_SPRUCE_LOG);
				site.on(b[0] + side, 6, b[1], Site.stairs(Blocks.SPRUCE_STAIRS, side < 0 ? Direction.EAST : Direction.WEST));
			}
			site.on(b[0], 6, b[1], Blocks.SPRUCE_PLANKS);
			site.on(b[0], 5, b[1], Blocks.COPPER_BULB.waxed().unaffected());
			site.on(b[0], 4, b[1], Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING));
		}
		// A field of wheat that ends where the grass begins, and leaves waiting for a gust.
		for (int x = 34; x <= 39; x++) for (int z = 43; z <= 48; z++) if (Math.hypot(x - 36.5, z - 45.5) < 3.4 && Terrain.ground(x, z) == 0) {
			site.put(x, 0, z, Blocks.FARMLAND);
			site.put(x, 1, z, Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 5 + random.nextInt(3)));
		}
		for (int[] pile : new int[][] {{24, 35}, {31, 35}, {35, 36}, {27, 38}}) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 2; y++)
			if (random.nextInt(y + 1) == 0) site.on(pile[0] + dx, y, pile[1] + dz, Site.leaves(random.nextBoolean() ? Blocks.OAK_LEAVES : Blocks.CHERRY_LEAVES));
		site.easel(mx, 1, 30, Direction.NORTH, CanvasStyle.LARGE, "gust");
		site.easel(mx + 4, Terrain.ground(mx + 4, 29) + 1, 29, Direction.NORTH, CanvasStyle.LARGE, "whirl");
		site.board(25, 1, 28, Direction.NORTH, "wind");
	}

	// ---------------------------------------------------------------- earth

	private void earth() {
		int fx = SealedTemple.X, cz = SealedTemple.Z;
		site.disc(Zone.EARTH.x + 2, cz, 10, (x, z) -> Math.abs(z) < 3 ? pick(Blocks.TUFF_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS).defaultBlockState() : random.nextInt(3) == 0 ? pick(Blocks.GRAVEL, Blocks.STONE, Blocks.ANDESITE).defaultBlockState() : null);
		// The hill behind the face, and the room inside it.
		for (int x = fx - 1; x <= fx + 14; x++) for (int z = cz - 11; z <= cz + 11; z++) {
			int dz = Math.abs(z - cz), h = Terrain.ground(x, z), top = Math.max(h, x < fx + 2 ? 0 : (int) (17 - dz * 0.35 + Terrain.noise(x * 2, z * 2) * 2));
			if (x < fx) { if (dz <= 7) for (int y = 1; y <= 16; y++) site.put(x, y, z, Blocks.AIR); continue; }
			for (int y = Math.min(h, 0); y <= top; y++) if (y > h || y >= 0 && x < fx + 4) site.put(x, y, z, ValleyBuilder.rock(x, y, z, false));
			if (x < fx + 2 && dz <= 7) for (int y = 1; y <= 16; y++) site.put(x, y, z, Blocks.AIR);
		}
		for (int x = fx + 2; x <= fx + 10; x++) for (int z = cz - 5; z <= cz + 5; z++) for (int y = 0; y <= 7; y++) {
			int dz = Math.abs(z - cz);
			boolean shell = x == fx + 10 || dz == 5 || y == 0 || y >= 6 - (dz > 2 ? 1 : 0);
			boolean mouth = x == fx + 2 && dz <= 2 && y > 0 && y <= 4;
			site.put(x, y, z, x == fx + 2 && !mouth ? Blocks.TUFF_BRICKS : shell ? y == 0 ? pick(Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS) : pick(Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS, Blocks.CHISELED_TUFF_BRICKS, Blocks.TUFF) : Blocks.AIR);
		}
		// A treasure room: what a giant would keep.
		for (int side = -1; side <= 1; side += 2) {
			for (int x = fx + 4; x <= fx + 8; x += 2) {
				for (int y = 1; y <= 4; y++) site.put(x, y, cz + side * 4, Blocks.POLISHED_DEEPSLATE);
				site.put(x, 3, cz + side * 3, Site.hanging(Blocks.LANTERN));
				site.put(x, 4, cz + side * 3, Site.eave(Blocks.TUFF_BRICK_STAIRS, side > 0 ? Direction.SOUTH : Direction.NORTH));
			}
			for (int x = fx + 5; x <= fx + 7; x += 2) site.put(x, 1, cz + side * 4, pick(Blocks.DECORATED_POT, Blocks.BARREL));
			site.put(fx + 9, 1, cz + side * 2, Blocks.RAW_GOLD_BLOCK);
			site.put(fx + 9, 1, cz + side * 3, Blocks.RAW_COPPER_BLOCK);
			site.put(fx + 9, 2, cz + side * 2, Blocks.RAW_GOLD_BLOCK);
		}
		for (int y = 1; y <= 3; y++) site.put(fx + 9, y, cz, y == 3 ? Blocks.OCHRE_FROGLIGHT : Blocks.GOLD_BLOCK);
		for (int d = -1; d <= 1; d++) site.put(fx + 8, 1, cz + d, Site.stairs(Blocks.POLISHED_TUFF_STAIRS, Direction.EAST));
		// Hair of leaves over the forehead, falling on one side.
		for (int z = cz - 8; z <= cz + 8; z++) for (int x = fx - 1; x <= fx + 3; x++) for (int y = 13; y <= 17; y++)
			if (random.nextInt(5) > 0 && Math.abs(z - cz) + (y - 13) < 11 && (x >= fx || y < 16) && y >= 15 - (z < cz - 4 ? 3 : 0) && site.get(x, y, z).isAir()) site.put(x, y, z, Site.leaves(random.nextInt(5) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
		for (int x : SealedTemple.PILLARS) for (int side = -1; side <= 1; side += 2) {
			int z = cz + side * SealedTemple.ASIDE;
			for (int y = Math.min(0, Terrain.ground(x, z)); y <= 0; y++) site.put(x, y, z, Blocks.CHISELED_TUFF_BRICKS);
		}
		// Ruined walls to knock down.
		int[][] ruins = {{34, -38, 1}, {33, -24, 0}, {43, -20, 1}};
		for (int[] r : ruins) for (int k = 0; k < 6; k++) {
			int height = 4 - Math.abs(k - 2) + random.nextInt(2);
			for (int y = 1; y <= height; y++) site.on(r[0] + (r[2] == 1 ? k : 0), y, r[1] + (r[2] == 1 ? 0 : k), pick(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS));
		}
		for (int[] p : new int[][] {{37, -39}, {46, -41}, {47, -20}, {33, -29}}) ValleyBuilder.boulder(site, random, p[0], p[1], 1.3 + random.nextDouble(), Blocks.ANDESITE, Blocks.STONE);
		site.easel(fx - 8, 1, cz, Direction.WEST, CanvasStyle.LARGE, "earth_crush");
		site.easel(41, Terrain.ground(41, -26) + 1, -26, Direction.WEST, CanvasStyle.LARGE, "stone_wall");
		site.board(fx - 10, Terrain.ground(fx - 10, cz - 3) + 1, cz - 3, Direction.WEST, "earth");
	}

	// ---------------------------------------------------------------- light

	private void cave() {
		int cx = CrystalCave.X, cz = CrystalCave.Z;
		for (int x = -13; x <= 17; x++) for (int z = -13; z <= 13; z++) for (int y = -2; y <= 13; y++) {
			double wobble = Terrain.noise((cx + x) * 3 + y * 2, (cz + z) * 3 - y) * 0.7;
			double room = Math.sqrt((x * x + z * z) / 81.0 + Math.max(0, y - 1.0) * Math.max(0, y - 1.0) / 72.0) * 9 + wobble;
			// The tunnel comes from the east and bends a little to the south.
			double bend = 1 + 3 * Terrain.smooth(5, 15, x), tunnel = x < 5 ? 99 : Math.hypot(z - bend, Math.max(0, y - 1.5) * 1.1) * 2.6 + wobble;
			double d = Math.min(room, tunnel);
			boolean inside = Terrain.ground(cx + x, cz + z) >= y;
			if (y >= 1 && d < 9) site.put(cx + x, y, cz + z, Blocks.AIR);
			else if (d < 11.2 && inside) site.put(cx + x, y, cz + z, y <= 0 ? pick(Blocks.DEEPSLATE, Blocks.TUFF, Blocks.SMOOTH_BASALT) : (Terrain.noise((cx + x) * 2 + y, (cz + z) * 2 + y * 3) > 0.35 ? Blocks.CALCITE : y % 5 == 0 ? Blocks.TUFF : pick(Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE, Blocks.SMOOTH_BASALT)));
		}
		// Dripstone, a still pool, and the basin where the geode sleeps.
		for (int i = 0; i < 26; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = 2.5 + random.nextDouble() * 5.5;
			int x = cx + (int) (Math.cos(a) * r), z = cz + (int) (Math.sin(a) * r);
			for (int y = 5; y < 13; y++) if (!site.get(x, y, z).isAir()) {
				site.put(x, y - 1, z, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
				break;
			}
		}
		for (int x = 3; x <= 6; x++) for (int z = 2; z <= 4; z++) if (x + z < 10 && x + z > 5) site.put(cx + x - 9, 0, cz + z - 7, Blocks.WATER);
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			site.put(cx + x, 0, cz + z, Blocks.SMOOTH_BASALT);
			if (x != 0 || z != 0) site.put(cx + x, 1, cz + z, x == 0 || z == 0 ? Site.stairs(Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.getApproximateNearest(-x, 0, -z)) : Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState());
		}
		site.put(cx, 1, cz, Blocks.CALCITE);
		// The way in: an arch with sleeping crystals and the last two lamps.
		int gx = cx + 11, gz = cz + 3;
		for (int side = -1; side <= 1; side += 2) {
			int z = gz + side * 5;
			for (int k = 0; k < 3; k++) {
				int x = gx + k, h = Terrain.ground(x, z);
				for (int y = 1; y <= 5 - k * 2; y++) site.put(x, h + y, z, Blocks.AMETHYST_BLOCK);
				site.put(x, h + 6 - k * 2, z, Blocks.AMETHYST_CLUSTER);
			}
			int lx = gx + 5, lz = gz + side * 3, h = Terrain.ground(lx, lz);
			site.put(lx, h + 1, lz, Blocks.COBBLED_DEEPSLATE_WALL);
			site.put(lx, h + 2, lz, Blocks.COBBLED_DEEPSLATE_WALL);
			site.put(lx, h + 3, lz, Blocks.LANTERN);
		}
		site.easel(cx + 3, 1, cz, Direction.EAST, CanvasStyle.LARGE, "lantern");
		site.board(-33, Terrain.ground(-33, -52) + 1, -52, Direction.EAST, "light");
	}

	// ---------------------------------------------------------------- corners to rest

	private void meadow() {
		int cx = Zone.MEADOW.x, cz = Zone.MEADOW.z;
		site.disc(cx, cz, 5, (x, z) -> ((x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());
		for (int[] p : new int[][] {{-3, -2}, {3, -2}, {-3, 2}, {3, 2}}) for (int y = 1; y <= 3; y++) site.on(cx + p[0], y, cz + p[1], Blocks.SPRUCE_FENCE);
		int h = Terrain.ground(cx, cz);
		for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) site.put(cx + x, h + (Math.abs(z) == 3 ? 4 : 5), cz + z, Blocks.WOOL.pick(Math.floorMod(x, 2) == 0 ? DyeColor.RED : DyeColor.WHITE));
		for (int x = -1; x <= 1; x++) {
			site.on(cx + x, 1, cz, Site.topSlab(Blocks.SPRUCE_SLAB));
			site.on(cx + x, 1, cz - 1, Site.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
			site.on(cx + x, 1, cz + 1, Site.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
		}
		site.on(cx, 2, cz, Blocks.LANTERN);
		site.on(cx + 1, 2, cz, Blocks.CAKE);
		site.on(cx - 1, 2, cz, Blocks.POTTED_POPPY);
		site.on(cx + 4, 1, cz, Blocks.BARREL);
		site.on(cx + 4, 2, cz, Blocks.POTTED_FERN);
		site.easel(cx - 6, Terrain.ground(cx - 6, cz + 5) + 1, cz + 5, Direction.WEST, CanvasStyle.POSTER, "crystal_dome");
		site.easel(cx - 6, Terrain.ground(cx - 6, cz - 5) + 1, cz - 5, Direction.EAST, CanvasStyle.LARGE, "");
	}

	private void circle() {
		int cx = Zone.CIRCLE.x, cz = Zone.CIRCLE.z;
		site.disc(cx, cz, 4, (x, z) -> random.nextInt(3) == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : null);
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * 2 * i / 8;
			int x = cx + (int) Math.round(Math.cos(a) * 5), z = cz + (int) Math.round(Math.sin(a) * 5), tall = 2 + random.nextInt(3);
			for (int y = 0; y <= tall; y++) site.on(x, y, z, pick(Blocks.MOSSY_COBBLESTONE, Blocks.TUFF, Blocks.TUFF));
		}
		site.on(cx, 0, cz, Blocks.AMETHYST_BLOCK);
		site.on(cx, 1, cz, Blocks.AMETHYST_CLUSTER);
		site.floating(cx + 0.5, Terrain.ground(cx, cz) + 2.9, cz + 0.5, Direction.WEST, CanvasStyle.POSTER, "");
	}

	private void stall() {
		int cx = Zone.STALL.x, cz = Zone.STALL.z;
		site.disc(cx, cz, 4, (x, z) -> pick(Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.PACKED_MUD).defaultBlockState());
		Block[] goods = {Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.PUMPKIN, Blocks.MELON, Blocks.BARREL};
		for (int x = -2; x <= 2; x++) {
			site.on(cx + x, 1, cz, Math.abs(x) == 2 ? Blocks.BARREL : Blocks.CRAFTING_TABLE);
			site.on(cx + x, 1, cz - 2, goods[x + 2]);
		}
		site.on(cx - 1, 2, cz, Blocks.POTTED_RED_TULIP);
		site.on(cx + 1, 2, cz, Blocks.LANTERN);
		for (int x = -2; x <= 2; x += 4) for (int y = 2; y <= 3; y++) site.on(cx + x, y, cz, Blocks.SPRUCE_FENCE);
		for (int x = -3; x <= 3; x++) for (int z = -1; z <= 1; z++) site.on(cx + x, 4, cz + z, Blocks.WOOL.pick(Math.floorMod(x, 2) == 0 ? DyeColor.YELLOW : DyeColor.WHITE));
		site.on(cx + 5, 1, cz + 1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
	}
}
