package dev.tamara1001.witchcraft.water;

import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.net.WaterPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The water that spells leave in each level: joins the {@link WaterGrid} with blocks, entities and players. */
public final class Water implements WaterGrid.Terrain {
	private static final Map<ServerLevel, Water> LEVELS = new HashMap<>();

	private final ServerLevel level;
	private final WaterGrid grid = new WaterGrid(this);
	/** Who already knows all the water there is. The rest have just joined or come from another dimension. */
	private final Set<ServerPlayer> told = new HashSet<>();
	private int time;

	private Water(ServerLevel level) { this.level = level; }

	private static Water of(ServerLevel level) { return LEVELS.computeIfAbsent(level, Water::new); }

	public static void pour(ServerLevel level, BlockPos pos, float amount) { of(level).grid.add(pos.getX(), pos.getY(), pos.getZ(), amount); }

	public static float take(ServerLevel level, BlockPos pos, float amount) { return of(level).grid.take(pos.getX(), pos.getY(), pos.getZ(), amount); }

	public static float depth(ServerLevel level, BlockPos pos) { return of(level).grid.volume(pos.getX(), pos.getY(), pos.getZ()); }

	public static void clear(ServerLevel level) { of(level).grid.clear(); }

	public static void forget() { LEVELS.clear(); }

	public static void tick(ServerLevel level) {
		Water water = LEVELS.get(level);
		if (water != null && !water.grid.isEmpty()) water.tick();
	}

	private void tick() {
		time++;
		grid.step();
		carry();
		if (time % 2 != 0) return;
		var news = new WaterPayload.Builder();
		grid.changes(news::add);
		var everything = new WaterPayload.Builder();
		told.retainAll(level.players());
		for (var player : level.players()) {
			boolean arrived = told.add(player);
			if (arrived && everything.isEmpty()) grid.everything(everything::add);
			var payload = arrived ? everything : news;
			if (!payload.isEmpty()) ServerPlayNetworking.send(player, payload.build());
		}
	}

	/** Puts entities out and drags them along with the current. */
	private void carry() {
		int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		float[] strongest = {0.12f};
		BlockPos.MutableBlockPos loud = new BlockPos.MutableBlockPos();
		grid.forEach((x, y, z, v) -> {
			box[0] = Math.min(box[0], x);
			box[1] = Math.min(box[1], y);
			box[2] = Math.min(box[2], z);
			box[3] = Math.max(box[3], x);
			box[4] = Math.max(box[4], y);
			box[5] = Math.max(box[5], z);
			float flow = Math.abs(grid.flowX(x, y, z)) + Math.abs(grid.flowZ(x, y, z));
			if (flow > strongest[0]) {
				strongest[0] = flow;
				loud.set(x, y, z);
			}
		});
		if (box[0] > box[3]) return;
		if (strongest[0] > 0.12f && time % 18 == 0)
			level.playSound(null, loud, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, Math.min(0.8f, strongest[0] * 2), 0.9f + level.getRandom().nextFloat() * 0.3f);
		for (Entity e : level.getEntities((Entity) null, new AABB(box[0], box[1], box[2], box[3] + 1, box[4] + 1, box[5] + 1), e -> !e.isSpectator() && !(e instanceof CanvasEntity))) {
			int x = e.getBlockX(), y = (int) Math.floor(e.getY() + 0.05), z = e.getBlockZ();
			float depth = grid.volume(x, y, z);
			if (depth < 0.06f || e.getY() - y > depth) continue;
			if (e.isOnFire()) {
				e.clearFire();
				level.playSound(null, e, SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.5f, 1.4f);
			}
			if (e instanceof Player p && p.getAbilities().flying) continue;
			Vec3 drag = new Vec3(grid.flowX(x, y, z), 0, grid.flowZ(x, y, z)).scale(0.22);
			boolean floats = !(e instanceof Player) && depth > 0.5f;
			if (drag.lengthSqr() < 4e-4 && !floats) continue;
			e.push(drag.add(0, floats ? 0.05 * depth : 0, 0));
			// Players move themselves and have to be told every time. For the rest now and then is enough, and far less traffic.
			if (e instanceof Player || (time + e.getId()) % 5 == 0) e.hurtMarked = true;
		}
	}

	@Override
	public WaterGrid.Kind at(int x, int y, int z) {
		BlockPos pos = new BlockPos(x, y, z);
		if (y < level.getMinY()) return WaterGrid.Kind.SINK;
		if (y > level.getMaxY() || !level.hasChunkAt(pos)) return WaterGrid.Kind.SOLID;
		var state = level.getBlockState(pos);
		if (state.isAir()) return WaterGrid.Kind.OPEN;
		if (!state.getFluidState().isEmpty()) return WaterGrid.Kind.SINK;
		var shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() || shape.max(Direction.Axis.Y) < 0.3 ? WaterGrid.Kind.OPEN : WaterGrid.Kind.SOLID;
	}

	@Override
	public void wet(int x, int y, int z) {
		BlockPos pos = new BlockPos(x, y, z);
		if (!level.getBlockState(pos).is(BlockTags.FIRE)) return;
		level.removeBlock(pos, false);
		level.levelEvent(1009, pos, 0);
	}
}
