package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.net.WaterPayload;
import dev.tamara1001.witchcraft.water.WaterGrid;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the water that spells leave. The server sends how full each cell is; here every corner takes the average of
 * the cells around it, so the steps of the simulation turn into one continuous surface that moves smoothly.
 */
public final class WaterSurface {
	private static final Identifier TEXTURE = WitchCraft.id("textures/effect/water.png"), FALLING = WitchCraft.id("textures/effect/water_jet.png");
	private static final int FRAMES = 8;
	private static final double FAR = 72;
	/** Corners in the order they are drawn, and the side that goes from each one to the next. */
	private static final int[] CX = {0, 0, 1, 1}, CZ = {0, 1, 1, 0}, SX = {-1, 0, 1, 0}, SZ = {0, 1, 0, -1};

	private static final Long2ObjectOpenHashMap<Cell> CELLS = new Long2ObjectOpenHashMap<>();
	private static final Random RANDOM = new Random();
	private static int time;

	private static final class Cell {
		final int x, y, z;
		final float[] corner = new float[4], before = new float[4];
		final boolean[] open = new boolean[4];
		float target, shown;
		int light;
		boolean covered, falls, fresh = true;

		Cell(long key) {
			x = WaterGrid.x(key);
			y = WaterGrid.y(key);
			z = WaterGrid.z(key);
		}
	}

	private WaterSurface() {}

	static void clear() { CELLS.clear(); }

	public static void receive(WaterPayload p) {
		for (int i = 0; i < p.cells().length; i++) {
			int level = p.levels()[i] & 255;
			Cell cell = CELLS.get(p.cells()[i]);
			if (cell == null) {
				if (level == 0) continue;
				CELLS.put(p.cells()[i], cell = new Cell(p.cells()[i]));
			}
			cell.target = Math.min(1, level / (float) WaterGrid.LEVELS);
		}
	}

	private static Cell cell(int x, int y, int z) { return CELLS.get(WaterGrid.pack(x, y, z)); }

	private static boolean solid(ClientLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
		return level.getBlockState(pos.set(x, y, z)).blocksMotion();
	}

	static void tick(ClientLevel level) {
		time++;
		if (CELLS.isEmpty()) return;
		CELLS.values().removeIf(c -> c.target == 0 && c.shown < 0.015f);
		for (Cell c : CELLS.values()) c.shown += (c.target - c.shown) * 0.4f;
		var pos = new BlockPos.MutableBlockPos();
		for (Cell c : CELLS.values()) {
			Cell under = cell(c.x, c.y - 1, c.z), over = cell(c.x, c.y + 1, c.z);
			c.falls = !solid(level, pos, c.x, c.y - 1, c.z) && (under == null || under.shown < 0.85f);
			c.covered = over != null && !over.falls;
			c.light = LightCoordsUtil.getLightCoords(level, pos.set(c.x, c.y, c.z).immutable());
			for (int i = 0; i < 4; i++) {
				c.before[i] = c.corner[i];
				c.corner[i] = height(level, pos, c.x + CX[i], c.y, c.z + CZ[i]);
				if (c.fresh) c.before[i] = 0;
				c.open[i] = cell(c.x + SX[i], c.y, c.z + SZ[i]) == null && !solid(level, pos, c.x + SX[i], c.y, c.z + SZ[i]);
			}
			c.fresh = false;
			if (c.falls && RANDOM.nextInt(5) == 0) SpellEffects.drop(new Vec3(c.x + RANDOM.nextDouble(), c.y + 0.3, c.z + RANDOM.nextDouble()), new Vec3(0, -0.15, 0), 0.6);
		}
	}

	/** Height of the water at a corner of the grid. Dry ground pulls it down, walls don't. */
	private static float height(ClientLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
		float sum = 0;
		int count = 0;
		for (int i = 0; i < 4; i++) {
			int cx = x - CX[i], cz = z - CZ[i];
			Cell c = cell(cx, y, cz);
			if (c != null) {
				Cell over = cell(cx, y + 1, cz);
				if (over != null && !over.falls) return 1;
				sum += c.shown;
				count++;
			} else if (!solid(level, pos, cx, y, cz)) count++;
		}
		return count == 0 ? 0 : sum / count;
	}

	static void submit(LevelRenderContext context) {
		if (CELLS.isEmpty()) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack poses = context.poseStack();
		context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.entityTranslucent(TEXTURE), (pose, buffer) -> {
			for (Cell c : CELLS.values()) if (!c.falls && visible(c, camera)) still(pose, buffer, c, camera, partial);
		});
		context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.entityTranslucent(FALLING), (pose, buffer) -> {
			for (Cell c : CELLS.values()) if (c.falls && visible(c, camera)) falling(pose, buffer, c, camera, partial);
		});
	}

	private static boolean visible(Cell c, Vec3 camera) { return camera.distanceToSqr(c.x, c.y, c.z) < FAR * FAR; }

	private static void still(PoseStack.Pose pose, VertexConsumer buffer, Cell c, Vec3 camera, float partial) {
		float x = (float) (c.x - camera.x), y = (float) (c.y - camera.y), z = (float) (c.z - camera.z);
		float[] h = new float[4];
		float deep = 0;
		for (int i = 0; i < 4; i++) {
			// Never flush with the ground, or both would flicker.
			h[i] = 0.012f + Mth.lerp(partial, c.before[i], c.corner[i]) * 0.985f;
			deep += h[i] / 4;
			if (!c.covered) h[i] += 0.02f * Math.min(1, h[i] * 4) * Mth.sin((time + partial) * 0.16f + (c.x + CX[i]) * 1.7f + (c.z + CZ[i]) * 2.3f);
		}
		int depth = (int) Mth.lerp(Math.min(1, deep * 2.5f), 200, 255), color = depth << 24;
		int frame = time / 3 % FRAMES;
		if (!c.covered) for (int i = 3; i >= 0; i--)
			put(pose, buffer, x + CX[i], y + h[i], z + CZ[i], ((c.x & 1) + CX[i]) * 0.5f, (frame + ((c.z & 1) + CZ[i]) * 0.5f) / FRAMES,
				// It fades towards its edge instead of ending in a step.
				(int) (depth * Mth.clamp((h[i] - 0.012f) * 22, 0, 1)) << 24, c.light, 1);
		for (int i = 0; i < 4; i++) {
			if (!c.open[i]) continue;
			int n = i + 1 & 3;
			put(pose, buffer, x + CX[i], y + h[i], z + CZ[i], 0, frame / (float) FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[i], y + 0.012f, z + CZ[i], 0, (frame + h[i] * 0.5f) / FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[n], y + 0.012f, z + CZ[n], 0.5f, (frame + h[n] * 0.5f) / FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[n], y + h[n], z + CZ[n], 0.5f, frame / (float) FRAMES, color, c.light, 0.6f);
		}
	}

	/** A column that gets thinner the less water it carries. */
	private static void falling(PoseStack.Pose pose, VertexConsumer buffer, Cell c, Vec3 camera, float partial) {
		float x = (float) (c.x + 0.5 - camera.x), y = (float) (c.y - camera.y), z = (float) (c.z + 0.5 - camera.z);
		float half = 0.06f + 0.42f * Mth.sqrt(Math.min(1, c.shown)), top = c.y - (time + partial) * -0.45f;
		for (int i = 0; i < 4; i++) {
			int n = i + 1 & 3;
			float ax = x + (CX[i] * 2 - 1) * half, az = z + (CZ[i] * 2 - 1) * half, bx = x + (CX[n] * 2 - 1) * half, bz = z + (CZ[n] * 2 - 1) * half;
			put(pose, buffer, ax, y + 1, az, 0, top + 1, -1, c.light, 0.8f);
			put(pose, buffer, ax, y, az, 0, top, -1, c.light, 0.8f);
			put(pose, buffer, bx, y, bz, half * 2, top, -1, c.light, 0.8f);
			put(pose, buffer, bx, y + 1, bz, half * 2, top + 1, -1, c.light, 0.8f);
		}
	}

	private static void put(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int color, int light, float shade) {
		int k = (int) (shade * 255);
		buffer.addVertex(pose, x, y, z).setColor(color & 0xFF000000 | k << 16 | k << 8 | k).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
	}
}
