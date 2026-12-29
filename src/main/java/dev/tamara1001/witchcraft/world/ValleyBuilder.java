package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.block.EaselBlock;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Builds the valley of the original game out of code: a green clearing ringed by cliffs, the atelier tower on its
 * mound, the lake, and a field to try each element. Coordinates are those of the Unity map, one metre per block, with
 * its north towards negative z. The work is spread over ticks so the game keeps running.
 */
public final class ValleyBuilder {
	private static final int RADIUS = 92, CLIFF = 66, COLUMNS_PER_TICK = 260;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final int TOWER_Z = -16, TOWER_R = 8, FLOOR = 6;

	/** Zones: centre, radius of open ground, and what covers it. */
	private enum Zone {
		TOWER(0, TOWER_Z, 15), LAKE(-34, 14, 17), FIRE(-22, 46, 10), WIND(27, 36, 11), EARTH(38, -30, 12), MEADOW(26, 4, 10), CIRCLE(50, 10, 7),
		CABIN_NORTH(-10, -48, 6), CABIN_FOREST(-32, -36, 6), STALL(12, -46, 5);

		final int x, z, radius;

		Zone(int x, int z, int radius) {
			this.x = x;
			this.z = z;
			this.radius = radius;
		}
	}

	/** Dirt paths, as pairs of points. */
	private static final int[][] PATHS = {{0, -6, 0, 24}, {0, 12, -20, 14}, {0, 20, -20, 40}, {0, 20, 24, 32}, {0, 10, 26, 4}, {26, 4, 46, 10}, {6, -8, 34, -26}, {-6, -10, -30, -34}, {-8, -22, -10, -44}, {-8, -44, 12, -46}};

	private static ValleyBuilder running;

	private final ServerLevel level;
	private final BlockPos origin;
	private final Consumer<ServerLevel> onDone;
	private final Random random = new Random(1001);
	private final Deque<Runnable> later = new ArrayDeque<>();
	private int column;

	private ValleyBuilder(ServerLevel level, BlockPos origin, Consumer<ServerLevel> onDone) {
		this.level = level;
		this.origin = origin;
		this.onDone = onDone;
	}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> { if (running != null && running.level == level && !running.step()) running = null; });
	}

	/** {@code origin} is the ground level at the middle of the valley. */
	public static void start(ServerLevel level, BlockPos origin, Consumer<ServerLevel> onDone) {
		AtelierData.of(level).stopRecording();
		for (Entity e : level.getEntities((Entity) null, new AABB(origin).inflate(RADIUS, 80, RADIUS), e -> !(e instanceof Player))) e.discard();
		running = new ValleyBuilder(level, origin, onDone);
		running.plan();
	}

	private boolean step() {
		int side = RADIUS * 2 + 1;
		if (column < side * side) {
			for (int i = 0; i < COLUMNS_PER_TICK && column < side * side; i++, column++) column(column % side - RADIUS, column / side - RADIUS);
			return true;
		}
		Runnable next = later.poll();
		if (next != null) {
			next.run();
			return true;
		}
		AtelierData.of(level).startRecording();
		onDone.accept(level);
		return false;
	}

	private void plan() {
		later.add(this::tower);
		later.add(this::roof);
		later.add(this::interior);
		later.add(this::lake);
		later.add(this::fireField);
		later.add(this::windField);
		later.add(this::earthWorkshop);
		later.add(this::meadow);
		later.add(this::stoneCircle);
		later.add(() -> cabin(Zone.CABIN_NORTH, Direction.SOUTH));
		later.add(() -> cabin(Zone.CABIN_FOREST, Direction.EAST));
		later.add(this::stall);
		for (int i = 0; i < 5; i++) later.add(() -> trees(24));
		later.add(this::plants);
		later.add(this::inhabitants);
	}

	// ---------------------------------------------------------------- terrain

	private static double noise(double x, double z) {
		return Math.sin(x * 0.11 + z * 0.07) * 0.5 + Math.sin(x * 0.05 - z * 0.13 + 1.7) * 0.35 + Math.sin(x * 0.31 + z * 0.27 + 4) * 0.15;
	}

	private static double smooth(double from, double to, double v) {
		double t = Math.clamp((v - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** How far inside the lake a point is: 1 at the middle, 0 at the shore. */
	private static double lakeDepth(double x, double z) {
		double dx = (x - Zone.LAKE.x) / 15.0, dz = (z - Zone.LAKE.z) / 11.0;
		return 1 - Math.sqrt(dx * dx + dz * dz) + noise(x * 2, z * 2) * 0.08;
	}

	private static double toZone(Zone zone, double x, double z) { return Math.hypot(x - zone.x, z - zone.z); }

	/** Height of the ground over the origin. */
	private static int ground(int x, int z) {
		double r = Math.hypot(x, z) + noise(x * 1.7, z * 1.7) * 5;
		double h = noise(x, z) * 1.6 + 0.8;
		for (Zone zone : Zone.values()) if (zone != Zone.TOWER) h *= smooth(zone.radius * 0.8, zone.radius * 1.5, toZone(zone, x, z));
		h += 6 * (1 - smooth(TOWER_R + 3, 24, toZone(Zone.TOWER, x, z)));
		double depth = lakeDepth(x, z);
		if (depth > 0) h = -1 - depth * 5;
		if (r > CLIFF - 6) h += smooth(CLIFF - 6, CLIFF, r) * 3 + smooth(CLIFF, CLIFF + 9, r) * (20 + noise(x * 0.8, z * 0.8) * 9) + smooth(CLIFF + 6, RADIUS, r) * 8;
		return (int) Math.round(h);
	}

	private static double toPath(double x, double z) {
		double best = 99;
		for (int[] p : PATHS) {
			double dx = p[2] - p[0], dz = p[3] - p[1], t = Math.clamp(((x - p[0]) * dx + (z - p[1]) * dz) / (dx * dx + dz * dz), 0, 1);
			best = Math.min(best, Math.hypot(x - p[0] - dx * t, z - p[1] - dz * t));
		}
		return best + noise(x * 3, z * 3) * 0.5;
	}

	private void column(int x, int z) {
		if (Math.hypot(x, z) > RADIUS) return;
		int h = ground(x, z);
		double r = Math.hypot(x, z) + noise(x * 1.7, z * 1.7) * 5, depth = lakeDepth(x, z);
		boolean cliff = r > CLIFF - 1, shore = depth > -0.32;
		for (int y = -7; y <= Math.max(h, 0) + 1 || y < 48; y++) {
			BlockState state;
			if (y > h) state = depth > 0 && y <= -1 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
			else if (y == -7) state = Blocks.STONE.defaultBlockState();
			else if (cliff) state = rock(x, y, z, y == h);
			else if (shore) state = (y < h - 1 ? Blocks.SANDSTONE : Blocks.SAND).defaultBlockState();
			else if (y < h) state = (y < h - 2 ? Blocks.STONE : Blocks.DIRT).defaultBlockState();
			else state = (toPath(x, z) < 1.7 ? random.nextInt(5) == 0 ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState();
			put(x, y, z, state);
		}
	}

	/** Cream cliffs in wavy layers, with grass on top. */
	private BlockState rock(int x, int y, int z, boolean top) {
		if (top && Math.hypot(x, z) > CLIFF + 12) return Blocks.MOSS_BLOCK.defaultBlockState();
		int band = Math.floorMod((int) (y + noise(x, z) * 3), 9);
		return (switch (band) {
			case 0, 1, 2 -> Blocks.SMOOTH_SANDSTONE;
			case 3 -> Blocks.CUT_SANDSTONE;
			case 4, 5 -> Blocks.END_STONE;
			case 6 -> Blocks.CALCITE;
			default -> Blocks.SANDSTONE;
		}).defaultBlockState();
	}

	// ---------------------------------------------------------------- the tower

	private static int base() { return ground(0, TOWER_Z); }

	private BlockState masonry(int x, int y, int z) {
		// Courses of long stones, each one shifted from the one below.
		int n = Math.floorMod(((x + z + y * 2) >> 2) * 7 + y * 5 + (x - z >> 3) * 3, 11);
		return (n < 6 ? Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE) : n < 9 ? Blocks.MUD_BRICKS : n == 9 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState();
	}

	private void tower() {
		int b = base(), top = b + FLOOR * 4;
		for (int x = -TOWER_R - 3; x <= TOWER_R + 3; x++)
			for (int z = -TOWER_R - 3; z <= TOWER_R + 3; z++) {
				double d = Math.hypot(x, z);
				// The foot of the wall flares out.
				if (d < TOWER_R + 1.6) for (int y = b - 6; y <= b; y++) put(x, y, TOWER_Z + z, masonry(x, y, z));
				if (d < TOWER_R + 0.5) {
					boolean wall = d > TOWER_R - 0.6;
					for (int y = b + 1; y <= top; y++) put(x, y, TOWER_Z + z, wall ? masonry(x, y, z) : Blocks.AIR.defaultBlockState());
					for (int f = 0; f < 5; f++) if (!wall) put(x, b + f * FLOOR, TOWER_Z + z, (Math.floorMod(x, 4) == 0 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z) : Blocks.SPRUCE_PLANKS.defaultBlockState()));
				}
				// Balcony with battlements under the roof.
				if (d < TOWER_R + 2.6) {
					put(x, top, TOWER_Z + z, d > TOWER_R - 0.6 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
					if (d > TOWER_R + 1.6) {
						put(x, top + 1, TOWER_Z + z, masonry(x, top, z));
						if (Math.floorMod((int) (Math.atan2(z, x) * 10), 2) == 0) put(x, top + 2, TOWER_Z + z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
						put(x, top - 1, TOWER_Z + z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.getApproximateNearest(-x, 0, -z)));
					}
				}
			}
		// Windows on every floor, with red curtains inside.
		for (int f = 0; f < 4; f++)
			for (int i = 0; i < 8; i++) {
				double a = Math.PI / 4 * i + Math.PI / 8;
				if (f == 0 && i == 2) continue;
				for (int w = -1; w <= 1; w++)
					for (int y = 2; y <= 4; y++) {
						double aw = a + w * 0.125;
						int wx = (int) Math.round(Math.cos(aw) * TOWER_R), wz = (int) Math.round(Math.sin(aw) * TOWER_R);
						if (level.getBlockState(at(wx, b + f * FLOOR + y, TOWER_Z + wz)).isAir()) continue;
						put(wx, b + f * FLOOR + y, TOWER_Z + wz, (w == 0 ? Blocks.GLASS : Blocks.DARK_OAK_PLANKS).defaultBlockState());
					}
			}
		// Way in, towards the south.
		for (int y = 1; y <= 3; y++) for (int x = -1; x <= 1; x++) for (int z = TOWER_R - 1; z <= TOWER_R + 1; z++) put(x, b + y, TOWER_Z + z, x == 0 && y < 3 ? Blocks.AIR.defaultBlockState() : z == TOWER_R ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : Blocks.AIR.defaultBlockState());
		var door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.OPEN, true);
		put(0, b + 1, TOWER_Z + TOWER_R, door);
		put(0, b + 2, TOWER_Z + TOWER_R, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		for (int side = -1; side <= 1; side += 2) {
			put(side * 2, b + 3, TOWER_Z + TOWER_R + 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			put(side * 2, b + 4, TOWER_Z + TOWER_R + 1, Blocks.DARK_OAK_FENCE.defaultBlockState());
			for (int y = 5; y <= 9; y++) put(side * 3, b + y, TOWER_Z + TOWER_R, (y == 7 ? Blocks.WOOL.pick(DyeColor.YELLOW) : Blocks.WOOL.pick(DyeColor.RED)).defaultBlockState());
		}
		// Steps down the mound.
		for (int z = TOWER_Z + TOWER_R + 2; z < 12; z++) for (int x = -1; x <= 1; x++) put(x, ground(x, z), z, Blocks.DIRT_PATH.defaultBlockState());
	}

	private void roof() {
		int b = base() + FLOOR * 4 + 1;
		for (int i = 0; i < 12; i++) {
			double a = Math.PI * 2 * i / 12;
			for (int y = 0; y < 4; y++) put((int) Math.round(Math.cos(a) * (TOWER_R - 1)), b + y, TOWER_Z + (int) Math.round(Math.sin(a) * (TOWER_R - 1)), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
		}
		put(0, b + 3, TOWER_Z, Blocks.SEA_LANTERN.defaultBlockState());
		int tall = 20;
		for (int y = 0; y <= tall; y++) {
			// A cone that opens like a hat at the brim.
			double t = (double) y / tall, r = (TOWER_R + 4.5) * Math.pow(1 - t, 1.45) + 0.4;
			BlockState tile = (y % 5 < 3 ? Blocks.CUT_COPPER.waxed().unaffected() : y % 5 == 3 ? Blocks.TERRACOTTA : Blocks.DYED_TERRACOTTA.pick(DyeColor.RED)).defaultBlockState();
			for (int x = -14; x <= 14; x++)
				for (int z = -14; z <= 14; z++) {
					double d = Math.hypot(x, z);
					if (d <= r && (d > r - 2.4 || y == 0 && d > TOWER_R + 1)) put(x, b + 4 + y, TOWER_Z + z, tile);
				}
		}
		for (int y = 1; y < 5; y++) put(0, b + 4 + tall + y, TOWER_Z, Blocks.DARK_OAK_FENCE.defaultBlockState());
		put(1, b + 4 + tall + 4, TOWER_Z, Blocks.WOOL.pick(DyeColor.RED).defaultBlockState());
		put(2, b + 4 + tall + 4, TOWER_Z, Blocks.WOOL.pick(DyeColor.RED).defaultBlockState());
	}

	private void interior() {
		int y = base() + 1;
		for (int x = -5; x <= 5; x++)
			for (int z = -5; z <= 5; z++) {
				double d = Math.hypot(x, z);
				if (d < 5.2) put(x, y, TOWER_Z + z, (d > 4.3 ? Blocks.CARPET.pick(DyeColor.RED) : d > 3.4 ? Blocks.CARPET.pick(DyeColor.YELLOW) : d < 1.6 ? Blocks.CARPET.pick(DyeColor.YELLOW) : Blocks.CARPET.pick(DyeColor.RED)).defaultBlockState());
			}
		for (int i = 0; i < 14; i++) {
			// The staircase follows the wall.
			double a = Math.PI * 0.85 + i * 0.17;
			for (double r = 4.6; r <= 7; r += 0.6) {
				int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r), h = i / 2;
				if (h >= FLOOR) continue;
				put(x, y + h, TOWER_Z + z, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, i % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
				for (int k = 1; k <= 3; k++) put(x, y + h + k, TOWER_Z + z, Blocks.AIR.defaultBlockState());
			}
		}
		for (int[] shelf : new int[][] {{-6, 2}, {-6, 3}, {-5, 4}, {6, 2}, {6, 3}, {5, 4}}) for (int h = 0; h < 3; h++) put(shelf[0], y + h, TOWER_Z + shelf[1], Blocks.BOOKSHELF.defaultBlockState());
		for (int x = -1; x <= 1; x++) put(x, y, TOWER_Z - 1, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		put(-1, y + 1, TOWER_Z - 1, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true).setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3));
		put(1, y + 1, TOWER_Z - 1, Blocks.POTTED_FERN.defaultBlockState());
		put(0, y, TOWER_Z + 1, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
		put(5, y, TOWER_Z, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
		put(6, y, TOWER_Z - 1, Blocks.BREWING_STAND.defaultBlockState());
		for (int[] lamp : new int[][] {{0, 0}, {-4, 2}, {4, 2}}) {
			put(lamp[0], y + 4, TOWER_Z + lamp[1], Blocks.IRON_CHAIN.defaultBlockState());
			put(lamp[0], y + 3, TOWER_Z + lamp[1], Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		easel(3, y, TOWER_Z + 4, Direction.WEST, CanvasStyle.LARGE, "lantern");
	}

	// ---------------------------------------------------------------- the fields

	private void lake() {
		// Waterfall from the western cliff, and the stream it feeds.
		for (int x = -78; x <= -48; x++)
			for (int z = 12; z <= 15; z++) {
				int h = ground(x, z);
				boolean edge = z == 12 || z == 15;
				if (lakeDepth(x, z) > 0) continue;
				if (x < -60) {
					put(x, h, z, edge ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
					if (!edge) for (int y = h; y > ground(x + 1, z); y--) put(x + 1, y, z, Blocks.WATER.defaultBlockState());
				} else put(x, h, z, edge ? Blocks.SAND.defaultBlockState() : Blocks.WATER.defaultBlockState());
			}
		for (int x = -24; x <= -18; x++) for (int z = 13; z <= 15; z++) put(x, 0, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
		for (int i = 0; i < 22; i++) {
			int x = Zone.LAKE.x + random.nextInt(28) - 14, z = Zone.LAKE.z + random.nextInt(20) - 10;
			double d = lakeDepth(x, z);
			if (d > 0.02 && d < 0.3) put(x, 0, z, Blocks.LILY_PAD.defaultBlockState());
		}
		easel(-17, ground(-17, 11) + 1, 11, Direction.EAST, CanvasStyle.LARGE, "water_jet");
		easel(-17, ground(-17, 18) + 1, 18, Direction.EAST, CanvasStyle.LARGE, "");
	}

	private void fireField() {
		int cx = Zone.FIRE.x, cz = Zone.FIRE.z;
		disc(cx, cz, 9, (x, z) -> (random.nextInt(4) == 0 ? Blocks.GRAVEL : random.nextInt(3) == 0 ? Blocks.PODZOL : Blocks.COARSE_DIRT).defaultBlockState());
		// Straw targets, wooden towers and a block of ice.
		for (int[] t : new int[][] {{-6, 1}, {-7, 5}, {-3, 6}}) for (int y = 1; y <= 3; y++) on(cx + t[0], y, cz + t[1], (y == 3 ? Blocks.TARGET : Blocks.HAY_BLOCK).defaultBlockState());
		for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) for (int y = 1; y <= 6; y++) if (x != 1 || z != 1) on(cx - 1 + x, y, cz + 6 + z, (y % 3 == 0 ? Blocks.OAK_PLANKS : (x + z) % 2 == 0 ? Blocks.OAK_LOG : Blocks.AIR).defaultBlockState());
		for (int x = 0; x < 2; x++) for (int y = 1; y <= 3; y++) on(cx + 5 + x, y, cz + 5, Blocks.PACKED_ICE.defaultBlockState());
		on(cx + 6, 1, cz - 2, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		easel(cx - 2, ground(cx - 2, cz - 5) + 1, cz - 5, Direction.NORTH, CanvasStyle.LARGE, "blaze");
		easel(cx + 2, ground(cx + 2, cz - 5) + 1, cz - 5, Direction.NORTH, CanvasStyle.LARGE, "fire_twister");
	}

	private void windField() {
		int cx = Zone.WIND.x, cz = Zone.WIND.z;
		for (int i = 0; i < 6; i++) {
			double a = Math.PI * 2 * i / 6;
			int x = cx + (int) Math.round(Math.cos(a) * 9), z = cz + (int) Math.round(Math.sin(a) * 9);
			for (int y = 1; y <= 7; y++) on(x, y, z, Blocks.SPRUCE_FENCE.defaultBlockState());
			for (int k = 1; k <= 3; k++) for (int y = 5; y <= 7 - (k > 2 ? 1 : 0); y++) on(x + k, y, z, (i % 2 == 0 ? Blocks.WOOL.pick(DyeColor.WHITE) : Blocks.WOOL.pick(DyeColor.LIGHT_BLUE)).defaultBlockState());
		}
		// Piles of leaves waiting for a gust.
		for (int i = 0; i < 7; i++) {
			int x = cx + random.nextInt(11) - 5, z = cz + random.nextInt(9) - 1;
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 2; y++) if (random.nextInt(y + 1) == 0) on(x + dx, y, z + dz, leaves(random.nextBoolean() ? Blocks.OAK_LEAVES : Blocks.CHERRY_LEAVES));
		}
		easel(cx - 2, ground(cx - 2, cz - 7) + 1, cz - 7, Direction.NORTH, CanvasStyle.LARGE, "gust");
		easel(cx + 2, ground(cx + 2, cz - 7) + 1, cz - 7, Direction.NORTH, CanvasStyle.LARGE, "whirl");
	}

	private void earthWorkshop() {
		int cx = Zone.EARTH.x, cz = Zone.EARTH.z;
		disc(cx, cz, 10, (x, z) -> random.nextInt(3) == 0 ? Blocks.GRAVEL.defaultBlockState() : random.nextInt(3) == 0 ? Blocks.STONE.defaultBlockState() : null);
		// Ruined walls to knock down.
		for (int i = 0; i < 4; i++) {
			int x0 = cx + new int[] {-2, 4, 2, 7}[i], z0 = cz + new int[] {-8, -4, 5, 1}[i];
			boolean along = i % 2 == 0;
			for (int k = 0; k < 6; k++) {
				int tall = 5 - Math.abs(k - 2) - random.nextInt(2);
				for (int y = 1; y <= tall; y++) on(x0 + (along ? k : 0), y, z0 + (along ? 0 : k), (random.nextInt(3) == 0 ? Blocks.MOSSY_STONE_BRICKS : random.nextInt(4) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
			}
		}
		for (int i = 0; i < 5; i++) boulder(cx + random.nextInt(17) - 8, cz + random.nextInt(17) - 8, 1.2 + random.nextDouble() * 1.2);
		easel(cx - 6, ground(cx - 6, cz - 2) + 1, cz - 2, Direction.WEST, CanvasStyle.LARGE, "earth_crush");
		easel(cx - 6, ground(cx - 6, cz + 2) + 1, cz + 2, Direction.WEST, CanvasStyle.LARGE, "stone_wall");
	}

	private void meadow() {
		int cx = Zone.MEADOW.x, cz = Zone.MEADOW.z;
		disc(cx, cz, 5, (x, z) -> ((x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());
		for (int[] p : new int[][] {{-3, -2}, {3, -2}, {-3, 2}, {3, 2}}) for (int y = 1; y <= 3; y++) on(cx + p[0], y, cz + p[1], Blocks.SPRUCE_FENCE.defaultBlockState());
		int h = ground(cx, cz);
		for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) put(cx + x, h + (Math.abs(z) == 3 ? 4 : 5), cz + z, (Math.floorMod(x, 2) == 0 ? Blocks.WOOL.pick(DyeColor.RED) : Blocks.WOOL.pick(DyeColor.WHITE)).defaultBlockState());
		for (int x = -1; x <= 1; x++) on(cx + x, 1, cz, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		on(cx, 2, cz, Blocks.LANTERN.defaultBlockState());
		easel(cx - 7, ground(cx - 7, cz + 5) + 1, cz + 5, Direction.WEST, CanvasStyle.POSTER, "crystal_dome");
	}

	private void stoneCircle() {
		for (int i = 0; i < 8; i++) {
			double a = Math.PI * 2 * i / 8;
			int x = Zone.CIRCLE.x + (int) Math.round(Math.cos(a) * 5), z = Zone.CIRCLE.z + (int) Math.round(Math.sin(a) * 5);
			int tall = 2 + random.nextInt(3);
			for (int y = 0; y <= tall; y++) on(x, y, z, (random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.TUFF).defaultBlockState());
		}
		on(Zone.CIRCLE.x, 1, Zone.CIRCLE.z, Blocks.AMETHYST_CLUSTER.defaultBlockState());
		on(Zone.CIRCLE.x, 0, Zone.CIRCLE.z, Blocks.AMETHYST_BLOCK.defaultBlockState());
	}

	private void cabin(Zone zone, Direction front) {
		int h = ground(zone.x, zone.z);
		for (int x = -4; x <= 4; x++)
			for (int z = -3; z <= 3; z++) {
				boolean corner = Math.abs(x) == 4 && Math.abs(z) == 3, wall = Math.abs(x) == 4 || Math.abs(z) == 3;
				for (int y = -2; y <= 0; y++) put(zone.x + x, h + y, zone.z + z, Blocks.COBBLESTONE.defaultBlockState());
				for (int y = 1; y <= 4; y++) {
					boolean window = y == 2 && (Math.abs(x) == 2 && Math.abs(z) == 3 || Math.abs(x) == 4 && z == 0);
					put(zone.x + x, h + y, zone.z + z, (corner ? Blocks.SPRUCE_LOG : !wall ? Blocks.AIR : window ? Blocks.STAINED_GLASS.pick(DyeColor.YELLOW) : y == 1 ? Blocks.STONE_BRICKS : Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE)).defaultBlockState());
				}
			}
		// Gable roof in red tiles.
		for (int z = -4; z <= 4; z++) for (int x = -5; x <= 5; x++) {
			int y = h + 5 + (4 - Math.abs(z)) - 1;
			put(zone.x + x, y, zone.z + z, z == 0 ? Blocks.BRICKS.defaultBlockState() : Blocks.BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, z < 0 ? Direction.SOUTH : Direction.NORTH));
			if (Math.abs(x) == 4) for (int k = h + 5; k < y; k++) put(zone.x + x, k, zone.z + z, Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE).defaultBlockState());
		}
		int dx = front.getStepX() * 4, dz = front.getStepZ() * 3;
		for (int y = 1; y <= 2; y++) put(zone.x + dx, h + y, zone.z + dz, Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite()).setValue(DoorBlock.HALF, y == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
		put(zone.x, h + 1, zone.z, Blocks.LANTERN.defaultBlockState());
	}

	private void stall() {
		int cx = Zone.STALL.x, cz = Zone.STALL.z;
		for (int x = -2; x <= 2; x++) on(cx + x, 1, cz, (Math.abs(x) == 2 ? Blocks.BARREL : Blocks.CRAFTING_TABLE).defaultBlockState());
		for (int x = -2; x <= 2; x += 4) for (int y = 2; y <= 3; y++) on(cx + x, y, cz, Blocks.SPRUCE_FENCE.defaultBlockState());
		for (int x = -3; x <= 3; x++) for (int z = -1; z <= 1; z++) on(cx + x, 4, cz + z, (Math.floorMod(x, 2) == 0 ? Blocks.WOOL.pick(DyeColor.YELLOW) : Blocks.WOOL.pick(DyeColor.WHITE)).defaultBlockState());
	}

	// ---------------------------------------------------------------- nature

	private boolean free(int x, int z, double margin) {
		if (Math.hypot(x, z) > CLIFF - 5 || toPath(x, z) < 3 || lakeDepth(x, z) > -0.4) return false;
		for (Zone zone : Zone.values()) if (toZone(zone, x, z) < zone.radius + margin) return false;
		return true;
	}

	/** Tall stylised pines in stacked cones. */
	private void trees(int tries) {
		for (int i = 0; i < tries; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = 20 + Math.sqrt(random.nextDouble()) * 42;
			int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
			if (!free(x, z, 3) || level.getBlockState(at(x, ground(x, z) + 2, z)).is(Blocks.SPRUCE_LEAVES) || level.getBlockState(at(x, ground(x, z) + 1, z)).is(Blocks.SPRUCE_LOG)) continue;
			int tall = 9 + random.nextInt(8);
			for (int y = 1; y < tall - 2; y++) on(x, y, z, Blocks.SPRUCE_LOG.defaultBlockState());
			for (int y = 3; y <= tall + 1; y++) {
				double t = (double) (y - 3) / (tall - 2), skirt = 1 - ((y - 3) % 3) / 3.0;
				double w = (1 - t) * 3.4 + skirt * 1.1 * (1 - t * 0.6);
				for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++)
					if (Math.hypot(dx, dz) <= w && (dx != 0 || dz != 0 || y >= tall - 2)) {
						BlockPos p = at(x + dx, ground(x, z) + y, z + dz);
						if (level.getBlockState(p).isAir()) level.setBlock(p, leaves(Blocks.SPRUCE_LEAVES), QUIET);
					}
			}
		}
	}

	private void plants() {
		Block[] flowers = {Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.ALLIUM, Blocks.AZURE_BLUET};
		for (int i = 0; i < 2600; i++) {
			int x = random.nextInt(130) - 65, z = random.nextInt(130) - 65, h = ground(x, z);
			if (!level.getBlockState(at(x, h, z)).is(Blocks.GRASS_BLOCK) || !level.getBlockState(at(x, h + 1, z)).isAir()) continue;
			boolean meadow = toZone(Zone.MEADOW, x, z) < 16;
			put(x, h + 1, z, (random.nextInt(meadow ? 2 : 9) == 0 ? flowers[(int) Math.floorMod(Math.round(noise(x, z) * 4), flowers.length)] : Blocks.SHORT_GRASS).defaultBlockState());
		}
	}

	private void boulder(int cx, int cz, double r) {
		for (int x = -3; x <= 3; x++) for (int y = 0; y <= 3; y++) for (int z = -3; z <= 3; z++)
			if (x * x + y * y * 1.4 + z * z <= r * r + random.nextDouble()) on(cx + x, y, cz + z, (random.nextInt(3) == 0 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState());
	}

	private void inhabitants() {
		for (int[] p : new int[][] {{2, 14}, {24, 10}, {-16, 20}}) {
			var buddy = ModContent.BRUSHBUDDY.create(level, EntitySpawnReason.COMMAND);
			BlockPos at = at(p[0], ground(p[0], p[1]) + 1, p[1]);
			buddy.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
			level.addFreshEntity(buddy);
		}
	}

	// ---------------------------------------------------------------- helpers

	private interface Paint { BlockState at(int x, int z); }

	private void disc(int cx, int cz, double radius, Paint paint) {
		for (int x = (int) -radius; x <= radius; x++) for (int z = (int) -radius; z <= radius; z++)
			if (Math.hypot(x, z) + noise((cx + x) * 3, (cz + z) * 3) <= radius) {
				BlockState state = paint.at(x, z);
				if (state != null) on(cx + x, 0, cz + z, state);
			}
	}

	private static BlockState leaves(Block block) { return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

	private void easel(int x, int y, int z, Direction towardsViewer, CanvasStyle style, String guide) {
		BlockState state = ModContent.EASEL.defaultBlockState().setValue(EaselBlock.FACING, towardsViewer);
		put(x, y, z, state);
		put(x, y + 1, z, Blocks.AIR.defaultBlockState());
		CanvasEntity canvas = EaselBlock.hang(level, at(x, y, z), state, style);
		canvas.setGuide(guide);
	}

	private BlockPos at(int x, int y, int z) { return origin.offset(x, y, z); }

	private void on(int x, int above, int z, BlockState state) { put(x, ground(x, z) + above, z, state); }

	private void put(int x, int y, int z, BlockState state) {
		// Fences and panes need to know who is next to them; everything else is placed as it is.
		boolean joins = state.getBlock() instanceof CrossCollisionBlock;
		BlockPos pos = at(x, y, z);
		if (level.getBlockState(pos) != state) level.setBlock(pos, joins ? Block.updateFromNeighbourShapes(state, level, pos) : state, QUIET);
	}
}
