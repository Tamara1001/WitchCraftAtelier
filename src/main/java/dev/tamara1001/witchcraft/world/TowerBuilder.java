package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.challenge.TowerDoor;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.Deque;
import java.util.Random;

/** The atelier: a round tower with a pointed roof. You start inside, and the first spell opens its door. */
final class TowerBuilder {
	private static final int CZ = Zone.TOWER.z, R = 8, FLOOR = 6, FLOORS = 4;
	/** Steps of each flight of stairs, and how much each one turns. */
	private static final int STEPS = 14;
	private static final double TURN = 0.17, FIRST = Math.PI * 0.85, NEXT = 2.62;

	private final Site site;
	private final Random random;
	private final int b = Terrain.ground(0, CZ);

	TowerBuilder(Site site, Random random) {
		this.site = site;
		this.random = random;
	}

	void plan(Deque<Runnable> later) {
		later.add(this::walls);
		later.add(this::roof);
		later.add(this::entrance);
		later.add(this::library);
		later.add(this::laboratory);
		later.add(this::bedroom);
		later.add(this::terrace);
		later.add(this::stairs);
		later.add(this::ivy);
	}

	private BlockState masonry(int x, int y, int z) {
		// Plastered walls over a foot of stone, with a few bare bricks.
		int n = Math.floorMod(((x + z + y * 2) >> 2) * 7 + y * 5 + (x - z >> 3) * 3, 13), up = y - b;
		if (up <= 0) return (n < 6 ? Blocks.STONE_BRICKS : n < 9 ? Blocks.MOSSY_STONE_BRICKS : Blocks.COBBLESTONE).defaultBlockState();
		if (up < FLOOR * FLOORS && up % FLOOR == 0) return Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState();
		if (up <= 2) return (n < 9 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE).defaultBlockState();
		return (n < 9 ? Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE) : n < 12 ? Blocks.MUD_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
	}

	private void walls() {
		int top = b + FLOOR * FLOORS;
		for (int x = -R - 3; x <= R + 3; x++)
			for (int z = -R - 3; z <= R + 3; z++) {
				double d = Math.hypot(x, z);
				// The foot of the wall flares out.
				if (d < R + 1.6) for (int y = b - 6; y <= b; y++) site.put(x, y, CZ + z, masonry(x, y, z));
				if (d < R + 0.5) {
					boolean wall = d > R - 0.6;
					for (int y = b + 1; y <= top; y++) site.put(x, y, CZ + z, wall ? masonry(x, y, z) : Blocks.AIR.defaultBlockState());
					for (int f = 0; f <= FLOORS; f++) if (!wall) site.put(x, b + f * FLOOR, CZ + z, Math.floorMod(x, 4) == 0 ? Site.beam(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z) : Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
				// Balcony with battlements under the roof.
				if (d < R + 2.6) {
					site.put(x, top, CZ + z, d > R - 0.6 ? Blocks.POLISHED_ANDESITE : Blocks.SPRUCE_PLANKS);
					if (d > R + 1.6) {
						site.put(x, top + 1, CZ + z, Blocks.STONE_BRICKS);
						if (Math.floorMod((int) (Math.atan2(z, x) * 10), 2) == 0) site.put(x, top + 2, CZ + z, Blocks.STONE_BRICK_SLAB);
						site.put(x, top - 1, CZ + z, Site.eave(Blocks.STONE_BRICK_STAIRS, Direction.getApproximateNearest(-x, 0, -z)));
					}
				}
			}
		// Windows on every floor, with shutters and a sill full of flowers.
		Block[] pots = {Blocks.FLOWERING_AZALEA_LEAVES, Blocks.AZALEA_LEAVES, Blocks.CHERRY_LEAVES};
		for (int f = 0; f < FLOORS; f++)
			for (int i = 0; i < 8; i++) {
				double a = Math.PI / 4 * i + Math.PI / 8;
				if (f == 0 && (i == 1 || i == 2)) continue;
				for (int w = -1; w <= 1; w++)
					for (int y = 2; y <= 4; y++) {
						double aw = a + w * 0.125;
						int wx = (int) Math.round(Math.cos(aw) * R), wz = (int) Math.round(Math.sin(aw) * R);
						if (site.get(wx, b + f * FLOOR + y, CZ + wz).isAir()) continue;
						site.put(wx, b + f * FLOOR + y, CZ + wz, w == 0 ? Blocks.GLASS : Blocks.DARK_OAK_PLANKS);
					}
				if (f > 0 && f < FLOORS - 1 || f == 3 && i % 2 == 0)
					site.put((int) Math.round(Math.cos(a) * (R + 1)), b + f * FLOOR + 1, CZ + (int) Math.round(Math.sin(a) * (R + 1)), Site.leaves(pots[(f + i) % 3]));
			}
	}

	private void roof() {
		int y0 = b + FLOOR * FLOORS + 1, tall = 20;
		for (int i = 0; i < 12; i++) {
			double a = Math.PI * 2 * i / 12;
			for (int y = 0; y < 4; y++) site.put((int) Math.round(Math.cos(a) * (R - 1)), y0 + y, CZ + (int) Math.round(Math.sin(a) * (R - 1)), Blocks.STRIPPED_DARK_OAK_LOG);
		}
		for (int y = 0; y <= tall; y++) {
			// A cone that opens like a hat at the brim.
			double t = (double) y / tall, r = (R + 4.5) * Math.pow(1 - t, 1.45) + 0.4;
			for (int x = -14; x <= 14; x++)
				for (int z = -14; z <= 14; z++) {
					double d = Math.hypot(x, z);
					if (d > r || d <= r - 2.4 && (y != 0 || d <= R + 1)) continue;
					// Long rows of tiles that alternate a little, not stripes.
					int n = Math.floorMod((int) (Math.atan2(z, x) * 7) + y / 2 * 3, 7);
					site.put(x, y0 + 4 + y, CZ + z, y == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState() : (n < 4 ? Blocks.CUT_COPPER.waxed().unaffected() : n < 6 ? Blocks.TERRACOTTA : Blocks.CUT_COPPER.waxed().exposed()).defaultBlockState());
				}
		}
		for (int y = 1; y < 5; y++) site.put(0, y0 + 4 + tall + y, CZ, Blocks.DARK_OAK_FENCE);
		for (int x = 1; x <= 3; x++) for (int y = 3; y <= (x == 3 ? 3 : 4); y++) site.put(x, y0 + 4 + tall + y, CZ, Blocks.WOOL.pick(DyeColor.RED));
	}

	/** Ground floor: two pedestals, a clear way and the sealed door. Nothing else asks for attention. */
	private void entrance() {
		int y = b + 1, wall = CZ + R;
		for (int h = 1; h <= 5; h++) for (int x = -2; x <= 2; x++) {
			boolean frame = Math.abs(x) == 2 || h == 5;
			site.put(x, b + h, wall, frame ? Site.beam(Blocks.STRIPPED_DARK_OAK_LOG, h == 5 ? Direction.Axis.X : Direction.Axis.Y) : Blocks.AIR.defaultBlockState());
			site.put(x, b + h, wall + 1, Blocks.AIR);
			if (Math.abs(x) < 2 || h == 5) site.put(x, b + h, wall - 1, h == 5 ? Blocks.DARK_OAK_PLANKS : Blocks.AIR);
		}
		for (int side = -1; side <= 1; side += 2) {
			site.put(side * 3, b + 4, wall + 1, Site.hanging(Blocks.LANTERN));
			site.put(side * 3, b + 5, wall + 1, Blocks.DARK_OAK_FENCE);
			for (int h = 6; h <= 10; h++) site.put(side * 3, b + h, wall, Blocks.WOOL.pick(h == 8 ? DyeColor.YELLOW : DyeColor.RED));
		}
		// Steps down the mound.
		for (int z = wall + 1; z < 9; z++) for (int x = -2; x <= 2; x++) {
			int h = Terrain.ground(x, z);
			boolean edge = Math.abs(x) == 2;
			site.put(x, h, z, edge ? Blocks.MOSSY_STONE_BRICKS : (x + z) % 3 == 0 ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
			if (!edge && Terrain.ground(x, z - 1) > h) site.put(x, h + 1, z, Site.stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
			for (int k = edge ? 1 : 2; k <= 4; k++) if (z > wall + 1) site.put(x, h + k, z, Blocks.AIR);
		}
		for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
			double d = Math.hypot(x, z);
			if (d > 7.3) continue;
			boolean way = Math.abs(x) <= 1 && z > -5;
			site.put(x, b, CZ + z, d > 6 ? Blocks.DARK_OAK_PLANKS : way ? Blocks.SPRUCE_PLANKS : (x + z) % 2 == 0 ? Blocks.STRIPPED_OAK_WOOD : Blocks.OAK_PLANKS);
			if (way) site.put(x, y, CZ + z, Blocks.CARPET.pick(x == 0 ? DyeColor.RED : DyeColor.YELLOW));
		}
		for (int[] p : TowerDoor.PEDESTALS) {
			site.put(p[0], y, CZ + p[1], Blocks.CHISELED_STONE_BRICKS);
			site.put(p[0], y + 4, CZ + p[1], Blocks.IRON_CHAIN);
			site.put(p[0], y + 3, CZ + p[1], Site.hanging(Blocks.LANTERN));
		}
		site.text(site.point(0.5, b + 5.12, wall - 1 - 0.03), Direction.NORTH, Component.translatable("sign.witchcraft.tower"), 0.8f, 4.9f, "board.tower");
		// Shelves and tables stay against the walls.
		for (int z = 2; z <= 4; z++) for (int h = 0; h < 4; h++) site.put(z == 4 ? 5 : 6, y + h, CZ + z, Blocks.BOOKSHELF);
		site.put(6, y, CZ, Blocks.CARTOGRAPHY_TABLE);
		site.put(6, y, CZ - 1, Blocks.BARREL);
		site.put(6, y + 1, CZ - 1, candles(3, DyeColor.WHITE));
		supplies(6, y, CZ - 1);
		site.put(6, y, CZ + 1, Blocks.BARREL);
		site.put(6, y + 1, CZ + 1, Blocks.POTTED_FERN);
		site.put(-5, y, CZ + 4, Blocks.BARREL);
		site.put(-5, y + 1, CZ + 4, Blocks.POTTED_AZALEA);
		for (int side = -1; side <= 1; side += 2) site.put(side * 3, y, CZ + 6, candles(4, DyeColor.YELLOW));
	}

	/** One of everything, for whoever looks inside the barrel. */
	private void supplies(int x, int y, int z) {
		if (!(site.level.getBlockEntity(site.at(x, y, z)) instanceof Container barrel)) return;
		int slot = 0;
		for (Pen pen : Pen.values()) {
			var item = BuiltInRegistries.ITEM.getOptional(WitchCraft.id(pen.id + "_pen"));
			if (item.isPresent()) barrel.setItem(slot++, new ItemStack(item.get()));
		}
		for (var sheet : ModContent.CANVAS_ITEMS.values()) barrel.setItem(slot++, new ItemStack(sheet, 16));
		barrel.setItem(slot++, new ItemStack(ModContent.EASEL_ITEM, 4));
		barrel.setItem(slot, new ItemStack(ModContent.BRUSHBUDDY_EGG));
	}

	private static BlockState candles(int count, DyeColor color) { return Blocks.DYED_CANDLE.pick(color).defaultBlockState().setValue(CandleBlock.LIT, true).setValue(CandleBlock.CANDLES, count); }

	// ---------------------------------------------------------------- upper floors

	private interface Piece { void at(int x, int y, int z, Direction in); }

	/** Goes around the wall of a floor and calls {@code piece} everywhere the stairs leave room. */
	private void around(int floor, double from, double to, Piece piece) {
		int y = b + floor * FLOOR + 1;
		boolean[][] seen = new boolean[17][17];
		for (double a = from; a < to; a += 0.05) {
			int x = (int) Math.round(Math.cos(a) * 6.4), z = (int) Math.round(Math.sin(a) * 6.4);
			if (seen[x + 8][z + 8] || onStairs(floor, a) || Math.hypot(x, z) > R - 0.6) continue;
			seen[x + 8][z + 8] = true;
			piece.at(x, y, CZ + z, Direction.getApproximateNearest(-x, 0, -z));
		}
	}

	private static double start(int floor) { return FIRST + floor * NEXT; }

	/** The flight that leaves a floor, or the hole where the one from below arrives. */
	private static boolean onStairs(int floor, double a) {
		for (int f = floor - 1; f <= floor; f++) {
			if (f < 0) continue;
			double d = a - start(f);
			d -= Math.floor(d / (Math.PI * 2)) * Math.PI * 2;
			if (d < STEPS * TURN + 0.45 || d > Math.PI * 2 - 0.35) return true;
		}
		return false;
	}

	private void rug(int floor, DyeColor inside, DyeColor edge) {
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			double d = Math.hypot(x, z);
			if (d < 4.2) site.put(x, b + floor * FLOOR + 1, CZ + z, Blocks.CARPET.pick(d > 3.3 || d < 1.2 ? edge : inside));
		}
	}

	private void lamp(int floor, Block lantern) {
		int y = b + floor * FLOOR;
		site.put(0, y + 5, CZ, Blocks.IRON_CHAIN);
		site.put(0, y + 4, CZ, Site.hanging(lantern));
	}

	private void library() {
		rug(1, DyeColor.BLUE, DyeColor.LIGHT_BLUE);
		lamp(1, Blocks.LANTERN);
		around(1, 0, Math.PI * 2, (x, y, z, in) -> {
			for (int h = 0; h < 4; h++) site.put(x, y + h, z, h == 1 && random.nextInt(4) == 0 ? Blocks.CHISELED_BOOKSHELF.defaultBlockState() : Blocks.BOOKSHELF.defaultBlockState());
		});
		int y = b + FLOOR + 1;
		site.put(0, y, CZ - 1, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
		for (int[] p : new int[][] {{2, 1}, {-2, 1}, {1, 2}}) site.put(p[0], y, CZ + p[1], random.nextBoolean() ? Blocks.BOOKSHELF : Blocks.CHISELED_BOOKSHELF);
		site.put(2, y + 1, CZ + 1, candles(3, DyeColor.WHITE));
	}

	private void laboratory() {
		rug(2, DyeColor.GREEN, DyeColor.YELLOW);
		lamp(2, Blocks.SOUL_LANTERN);
		Block[] low = {Blocks.BARREL, Blocks.SMITHING_TABLE, Blocks.CAULDRON, Blocks.CARTOGRAPHY_TABLE, Blocks.COPPER_BLOCK.waxed().unaffected(), Blocks.FLETCHING_TABLE};
		int[] n = {0};
		around(2, 0, Math.PI * 2, (x, y, z, in) -> {
			Block base = low[n[0]++ % low.length];
			site.put(x, y, z, base);
			if (base == Blocks.CAULDRON) return;
			site.put(x, y + 1, z, switch (n[0] % 4) {
				case 0 -> Blocks.BREWING_STAND.defaultBlockState();
				case 1 -> Blocks.POTTED_FLOWERING_AZALEA.defaultBlockState();
				case 2 -> candles(2, DyeColor.LIME);
				default -> Blocks.POTTED_FERN.defaultBlockState();
			});
			site.put(x, y + 3, z, Site.eave(Blocks.SPRUCE_STAIRS, in.getOpposite()));
			site.put(x, y + 4, z, Site.leaves(Blocks.AZALEA_LEAVES));
		});
		int y = b + FLOOR * 2 + 1;
		for (int x = -1; x <= 1; x++) site.put(x, y, CZ, Site.topSlab(Blocks.DARK_OAK_SLAB));
		site.put(0, y + 1, CZ, Blocks.BREWING_STAND);
		site.put(1, y + 1, CZ, Blocks.AMETHYST_CLUSTER);
	}

	private void bedroom() {
		rug(3, DyeColor.PURPLE, DyeColor.PINK);
		lamp(3, Blocks.LANTERN);
		int[] n = {0};
		around(3, 0, Math.PI * 2, (x, y, z, in) -> {
			switch (n[0]++ % 5) {
				case 0 -> site.put(x, y, z, Blocks.BARREL);
				case 1 -> { for (int h = 0; h < 3; h++) site.put(x, y + h, z, Blocks.BOOKSHELF); }
				case 2 -> site.put(x, y, z, Blocks.POTTED_FLOWERING_AZALEA);
				case 3 -> { site.put(x, y, z, Site.topSlab(Blocks.SPRUCE_SLAB)); site.put(x, y + 1, z, candles(2, DyeColor.PINK)); }
				default -> { for (int h = 0; h < 2; h++) site.put(x, y + h, z, Blocks.SPRUCE_PLANKS); }
			}
		});
		bed(site, 0, b + FLOOR * 3 + 1, CZ, Direction.NORTH, DyeColor.RED);
		bed(site, 1, b + FLOOR * 3 + 1, CZ, Direction.NORTH, DyeColor.RED);
	}

	/** {@code head} is where the pillow goes. */
	static void bed(Site site, int x, int y, int z, Direction head, DyeColor color) {
		var bed = Blocks.BED.pick(color).defaultBlockState().setValue(BedBlock.FACING, head);
		site.put(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
		site.put(x + head.getStepX(), y, z + head.getStepZ(), bed.setValue(BedBlock.PART, BedPart.HEAD));
	}

	/** Under the roof, open to the whole valley. */
	private void terrace() {
		int y = b + FLOOR * FLOORS + 1;
		for (int i = 0; i < 12; i += 3) {
			double a = Math.PI * 2 * (i + 0.5) / 12;
			int x = (int) Math.round(Math.cos(a) * 9), z = (int) Math.round(Math.sin(a) * 9);
			site.put(x, y + 3, CZ + z, Site.hanging(Blocks.LANTERN));
		}
		site.put(0, y + 3, CZ, Site.hanging(Blocks.LANTERN));
		for (int k = 4; k < 9; k++) site.put(0, y + k, CZ, Blocks.IRON_CHAIN);
		site.easel(0, y, CZ + 8, Direction.NORTH, CanvasStyle.POSTER, "sunbeam");
		site.put(3, y, CZ + 4, Blocks.BARREL);
		site.put(3, y + 1, CZ + 4, Blocks.POTTED_CORNFLOWER);
		site.put(-3, y, CZ - 4, Blocks.CARTOGRAPHY_TABLE);
	}

	/** A spiral that follows the wall, one flight per floor. */
	private void stairs() {
		for (int f = 0; f < FLOORS; f++) {
			int y = b + f * FLOOR + 1;
			for (int i = 0; i < STEPS; i++) {
				double a = start(f) + i * TURN;
				int h = i / 2;
				if (h >= FLOOR) continue;
				for (double r = 4.8; r <= 7.1; r += 0.5) {
					int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
					if (Math.hypot(x, z) > R - 0.6) continue;
					site.put(x, y + h, CZ + z, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, i % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
					for (int k = 1; k <= 3; k++) site.put(x, y + h + k, CZ + z, Blocks.AIR);
				}
			}
		}
	}

	private void ivy() {
		for (int i = 0; i < 26; i++) {
			double a = Math.PI * (0.62 + random.nextDouble() * 1.76);
			int tall = 2 + random.nextInt(9);
			int x = (int) Math.round(Math.cos(a) * (R + 1)), z = (int) Math.round(Math.sin(a) * (R + 1));
			for (int y = 1; y <= tall; y++) if (site.get(x, b + y, CZ + z).isAir() && random.nextInt(6) > 0) site.put(x, b + y, CZ + z, Site.leaves(random.nextInt(4) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
		}
	}
}
