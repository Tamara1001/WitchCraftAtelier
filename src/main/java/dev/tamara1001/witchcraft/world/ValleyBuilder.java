package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.challenge.Challenges;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Builds the valley of the original game out of code: a green clearing ringed by cliffs, with the atelier tower on its
 * mound and a place for each element. This class raises the land and what grows on it, and calls the builders of each
 * place in order. The work is spread over ticks so the game keeps running.
 */
public final class ValleyBuilder {
	private static final int COLUMNS_PER_TICK = 320;

	private static ValleyBuilder running;

	private final ServerLevel level;
	private final Site site;
	private final Consumer<ServerLevel> onDone;
	private final Random random = new Random(1001);
	private final Deque<Runnable> later = new ArrayDeque<>();
	private int column;

	private ValleyBuilder(ServerLevel level, BlockPos origin, Consumer<ServerLevel> onDone) {
		this.level = level;
		this.onDone = onDone;
		site = new Site(level, origin);
	}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> { if (running != null && running.level == level && !running.step()) running = null; });
	}

	/** {@code origin} is the ground level at the middle of the valley. */
	public static void start(ServerLevel level, BlockPos origin, Consumer<ServerLevel> onDone) {
		AtelierData.of(level).stopRecording();
		Challenges.stop(level);
		for (Entity e : level.getEntities((Entity) null, new AABB(origin).inflate(Terrain.RADIUS, 80, Terrain.RADIUS), e -> !(e instanceof Player))) e.discard();
		running = new ValleyBuilder(level, origin, onDone);
		running.plan();
	}

	/** Takes a player to the middle of the tower, looking at the closed door. */
	public static void welcome(ServerPlayer player, BlockPos origin) {
		player.teleportTo(player.level(), origin.getX() + 0.5, origin.getY() + Terrain.ground(0, Zone.TOWER.z) + 1.1, origin.getZ() + Zone.TOWER.z - 3.5, java.util.Set.of(), 0, 0, true);
	}

	private boolean step() {
		int side = Terrain.RADIUS * 2 + 1;
		if (column < side * side) {
			for (int i = 0; i < COLUMNS_PER_TICK && column < side * side; i++, column++) column(column % side - Terrain.RADIUS, column / side - Terrain.RADIUS);
			return true;
		}
		Runnable next = later.poll();
		if (next != null) {
			next.run();
			return true;
		}
		AtelierData.of(level).startRecording();
		Challenges.start(level, site.origin);
		onDone.accept(level);
		return false;
	}

	private void plan() {
		new TowerBuilder(site, random).plan(later);
		new ZoneBuilder(site, random).plan(later);
		new CastleBuilder(site, random).plan(later);
		later.add(this::gallery);
		for (int i = 0; i < 7; i++) later.add(() -> trees(26));
		for (int i = 0; i < 4; i++) later.add(() -> rim(45));
		later.add(this::lamps);
		later.add(this::rocks);
		for (int i = 0; i < 3; i++) later.add(() -> plants(1500));
		later.add(() -> Challenges.build(site));
		later.add(() -> Stores.fill(site));
		later.add(this::inhabitants);
	}

	// ---------------------------------------------------------------- land

	private void column(int x, int z) {
		if (Math.hypot(x, z) > Terrain.RADIUS) return;
		int h = Terrain.ground(x, z);
		double depth = Terrain.lakeDepth(x, z), path = Terrain.toPath(x, z);
		boolean cliff = Terrain.rim(x, z) > Terrain.CLIFF - 1, shore = depth > -0.28;
		for (int y = -7; y <= Math.max(h, 0) + 1 || y < 52; y++) {
			BlockState state;
			if (y > h) state = (depth > 0 && y <= -1 ? Blocks.WATER : Blocks.AIR).defaultBlockState();
			else if (y == -7) state = Blocks.STONE.defaultBlockState();
			else if (cliff && (h > 2 || y < h)) state = rock(x, y, z, y == h);
			else if (shore) state = (y < h - 1 ? Blocks.SANDSTONE : depth > 0 && random.nextInt(4) == 0 ? Blocks.CLAY : Blocks.SAND).defaultBlockState();
			else if (y < h) state = (y < h - 2 ? Blocks.STONE : Blocks.DIRT).defaultBlockState();
			else state = (path < 1.7 ? trail(path) : path < 2.6 && random.nextInt(3) == 0 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
			site.put(x, y, z, state);
		}
	}

	private Block trail(double path) {
		int n = random.nextInt(10);
		return path < 0.8 ? n < 7 ? Blocks.DIRT_PATH : Blocks.PACKED_MUD : n < 5 ? Blocks.DIRT_PATH : n < 8 ? Blocks.COARSE_DIRT : Blocks.GRAVEL;
	}

	/** Cream cliffs in wavy layers, with grass on top. */
	static BlockState rock(int x, int y, int z, boolean top) {
		if (top) {
			// Ledges and the plateau are green; only the steep parts show the stone.
			int slope = Math.abs(Terrain.ground(x + 1, z) - Terrain.ground(x - 1, z)) + Math.abs(Terrain.ground(x, z + 1) - Terrain.ground(x, z - 1));
			if (slope < 5) return (Math.floorMod(x * 5 + z * 3, 7) < 2 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState();
		}
		int band = Math.floorMod((int) (y + Terrain.noise(x * 0.6, z * 0.6) * 3), 11);
		return (switch (band) {
			case 0, 1, 2 -> Blocks.SMOOTH_SANDSTONE;
			case 3, 4 -> Blocks.SANDSTONE;
			case 5 -> Blocks.CALCITE;
			case 6, 7 -> Blocks.END_STONE;
			case 8 -> Blocks.CUT_SANDSTONE;
			default -> Blocks.SANDSTONE;
		}).defaultBlockState();
	}

	// ---------------------------------------------------------------- nature

	private void trees(int tries) {
		for (int i = 0; i < tries; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = 18 + Math.sqrt(random.nextDouble()) * 43;
			int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
			if (!Terrain.free(x, z, 3) || site.hides(x, z, 5) || !roomy(x, z)) continue;
			// Pines at the foot of the cliffs, leafy trees towards the middle.
			if (r > 44 || random.nextInt(3) == 0) pine(x, z, 9 + random.nextInt(8));
			else if (Zone.PLAZA.from(x, z) < 24 && random.nextInt(2) == 0 || Zone.MEADOW.from(x, z) < 20) round(x, z, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, 5 + random.nextInt(2), 3.4);
			else if (random.nextInt(3) == 0) round(x, z, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 6 + random.nextInt(3), 2.5);
			else round(x, z, Blocks.OAK_LOG, random.nextInt(4) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES, 5 + random.nextInt(3), 3.2);
		}
	}

	/** No other trunk or leaves over this spot. */
	private boolean roomy(int x, int z) {
		int h = Terrain.ground(x, z);
		for (int dx = -3; dx <= 3; dx += 3) for (int dz = -3; dz <= 3; dz += 3) for (int y = 1; y <= 5; y += 2) if (!site.get(x + dx, h + y + 1, z + dz).isAir()) return false;
		return true;
	}

	/** Tall stylised pines in stacked cones. */
	private void pine(int x, int z, int tall) {
		for (int y = 1; y < tall - 2; y++) site.on(x, y, z, Blocks.SPRUCE_LOG);
		for (int y = 3; y <= tall + 1; y++) {
			double t = (double) (y - 3) / (tall - 2), skirt = 1 - ((y - 3) % 3) / 3.0;
			double w = (1 - t) * 3.4 + skirt * 1.1 * (1 - t * 0.6);
			for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++)
				if (Math.hypot(dx, dz) <= w && (dx != 0 || dz != 0 || y >= tall - 2)) leaf(x + dx, Terrain.ground(x, z) + y, z + dz, Blocks.SPRUCE_LEAVES);
		}
	}

	/** A trunk with a few round clouds of leaves. */
	private void round(int x, int z, Block log, Block leaves, int trunk, double size) {
		int h = Terrain.ground(x, z);
		for (int y = 1; y <= trunk; y++) site.put(x, h + y, z, log);
		double turn = random.nextDouble() * Math.PI * 2;
		cloud(x, h + trunk + 1, z, size, leaves);
		for (int i = 0; i < 3; i++) {
			double a = turn + i * 2.1, d = size * 0.75;
			cloud(x + (int) Math.round(Math.cos(a) * d), h + trunk - random.nextInt(2), z + (int) Math.round(Math.sin(a) * d), size * 0.72, leaves);
		}
	}

	private void cloud(int cx, int cy, int cz, double size, Block leaves) {
		int n = (int) Math.ceil(size);
		for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++)
			if (x * x + y * y * 1.9 + z * z <= size * size - random.nextDouble() * size * 0.9) leaf(cx + x, cy + y, cz + z, leaves);
	}

	private void leaf(int x, int y, int z, Block leaves) { if (site.get(x, y, z).isAir()) site.put(x, y, z, Site.leaves(leaves)); }

	/** Bushes on the ledges and small pines along the top of the cliffs. */
	private void rim(int tries) {
		for (int i = 0; i < tries; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = 62 + random.nextDouble() * 27;
			int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r), h = Terrain.ground(x, z);
			if (Zone.EARTH.from(x, z) < 26 && h < 16 || Zone.CAVE.from(x, z) < 9 || Math.abs(z - 13) < 5 && x < 0) continue;
			if (!site.get(x, h, z).is(Blocks.GRASS_BLOCK) && !site.get(x, h, z).is(Blocks.MOSS_BLOCK) || !site.get(x, h + 1, z).isAir()) continue;
			if (r > 78 && random.nextInt(3) > 0) pine(x, z, 6 + random.nextInt(6));
			else cloud(x, h + 1, z, 1.3 + random.nextDouble(), random.nextInt(3) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
		}
	}

	/** Lanterns along the paths, on alternate sides. */
	private void lamps() {
		int side = 1;
		for (int[] p : Terrain.PATHS) {
			double dx = p[2] - p[0], dz = p[3] - p[1], len = Math.hypot(dx, dz);
			for (double d = 4; d < len - 2; d += 9, side = -side) {
				int x = (int) Math.round(p[0] + dx * d / len - dz / len * 2.8 * side), z = (int) Math.round(p[1] + dz * d / len + dx / len * 2.8 * side);
				if (Terrain.toPath(x, z) < 1.7 || Terrain.lakeDepth(x, z) > -0.1 || !site.get(x, Terrain.ground(x, z) + 1, z).isAir() || Zone.TOWER.from(x, z) < 11 || Zone.PLAZA.from(x, z) < 8) continue;
				site.on(x, 1, z, Blocks.COBBLESTONE_WALL);
				site.on(x, 2, z, Blocks.SPRUCE_FENCE);
				site.on(x, 3, z, Blocks.SPRUCE_FENCE);
				site.on(x, 4, z, Blocks.LANTERN);
			}
		}
	}

	private void rocks() {
		for (int i = 0; i < 90; i++) {
			double a = random.nextDouble() * Math.PI * 2, r = i < 55 ? 55 + random.nextDouble() * 8 : 20 + random.nextDouble() * 38;
			int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
			if (Terrain.toPath(x, z) < 4 || Terrain.lakeDepth(x, z) > -0.35 || !clearOfZones(x, z)) continue;
			boulder(site, random, x, z, r > 50 ? 1 + random.nextDouble() * 1.5 : 0.7 + random.nextDouble() * 0.7, r > 50 ? Blocks.SANDSTONE : Blocks.MOSSY_COBBLESTONE, r > 50 ? Blocks.SMOOTH_SANDSTONE : Blocks.ANDESITE);
		}
	}

	private static boolean clearOfZones(int x, int z) {
		for (Zone zone : Zone.values()) if (zone.from(x, z) < zone.radius + 2) return false;
		return true;
	}

	static void boulder(Site site, Random random, int cx, int cz, double r, Block a, Block b) {
		for (int x = -3; x <= 3; x++) for (int y = 0; y <= 3; y++) for (int z = -3; z <= 3; z++)
			if (x * x + y * y * 1.4 + z * z <= r * r + random.nextDouble() * 0.7) site.put(cx + x, Terrain.ground(cx, cz) + y, cz + z, random.nextInt(3) == 0 ? a : b);
	}

	private void plants(int tries) {
		Block[] flowers = {Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.WHITE_TULIP, Blocks.PINK_TULIP};
		Block[] tall = {Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.TALL_GRASS, Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.LILAC};
		for (int i = 0; i < tries; i++) {
			int x = random.nextInt(134) - 67, z = random.nextInt(134) - 67, h = Terrain.ground(x, z);
			if (!site.get(x, h, z).is(Blocks.GRASS_BLOCK) || !site.get(x, h + 1, z).isAir() || site.hides(x, z, 1.6)) continue;
			boolean shade = !site.get(x, h + 4, z).isAir() || !site.get(x, h + 6, z).isAir(), meadow = Zone.MEADOW.from(x, z) < 17 || Zone.PLAZA.from(x, z) < 14;
			double patch = Terrain.noise(x * 2.3 + 40, z * 2.3);
			int n = random.nextInt(100);
			// Flowers grow in patches of one kind instead of being sprinkled everywhere.
			if (!shade && (patch > 0.42 || meadow && patch > 0.1) && n < 55) site.put(x, h + 1, z, flowers[Math.floorMod((int) Math.floor(Terrain.noise(x * 0.7, z * 0.7) * 9), flowers.length)]);
			else if (n < 8 && site.get(x, h + 2, z).isAir()) site.tall(x, h + 1, z, tall[random.nextInt(shade ? 2 : tall.length)]);
			else if (shade) site.put(x, h + 1, z, n < 45 ? Blocks.FERN : n < 52 ? Blocks.BROWN_MUSHROOM : n < 70 ? Blocks.LEAF_LITTER : Blocks.SHORT_GRASS);
			else site.put(x, h + 1, z, n < 14 ? Blocks.BUSH : n < 22 ? Blocks.FERN : Blocks.SHORT_GRASS);
		}
	}

	/** A row of sheets floating between the square and the castle, to try a spell of each kind without carrying anything. */
	private void gallery() {
		double y = Terrain.ground(0, 23) + 2.5;
		site.floating(-5, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "water_jet");
		site.floating(-2, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "blaze");
		site.floating(3, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "gust");
		site.floating(6, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "thrown_rock");
		// The ones at the ends are blank, for whatever people come up with.
		site.floating(-8, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "");
		site.floating(9, y, 23.5, Direction.NORTH, CanvasStyle.LARGE, "");
	}

	/** Only one: it is a character, not a herd. */
	private void inhabitants() {
		var buddy = ModContent.BRUSHBUDDY.create(level, EntitySpawnReason.COMMAND);
		BlockPos at = site.at(2, Terrain.ground(2, 20) + 1, 20);
		buddy.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		level.addFreshEntity(buddy);
	}
}
