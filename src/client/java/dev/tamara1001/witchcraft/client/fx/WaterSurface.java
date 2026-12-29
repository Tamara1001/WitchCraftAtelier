package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.net.WaterPayload;
import dev.tamara1001.witchcraft.water.WaterGrid;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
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
import org.joml.Vector3f;
import org.joml.Vector3fc;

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
	private static final List<Cell> MOVED = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static int time;
	private static Vector3fc look = new Vector3f(), up = new Vector3f();

	private static final class Cell {
		final int x, y, z;
		final float[] corner = new float[4], before = new float[4];
		final boolean[] open = new boolean[4];
		float target, shown;
		int light;
		/** Ticks left of looking around. Water at rest only does it now and then. */
		int awake;
		boolean covered, falls, fresh = true;
		/** Sides the water comes over, for a cell it only falls through, and how far down it lands. */
		int lips;
		float floor;

		Cell(long key) {
			x = WaterGrid.x(key);
			y = WaterGrid.y(key);
			z = WaterGrid.z(key);
		}
	}

	private WaterSurface() {}

	static void clear() { CELLS.clear(); }

	public static void receive(WaterPayload p) {
		// It may arrive before the first tick of a new level, which clears everything.
		SpellEffects.enter(Minecraft.getInstance().level);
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
		MOVED.clear();
		CELLS.values().removeIf(c -> {
			if (c.target > 0 || c.shown >= 0.015f) return false;
			MOVED.add(c);
			return true;
		});
		for (Cell c : CELLS.values()) {
			float step = (c.target - c.shown) * (c.falls ? 0.7f : 0.4f);
			if (c.fresh || Math.abs(step) > 0.0015f) MOVED.add(c);
			c.shown += step;
		}
		for (Cell c : MOVED) wake(c);
		var pos = new BlockPos.MutableBlockPos();
		for (Cell c : CELLS.values()) {
			if (!c.falls && c.awake <= 0 && (time + c.x * 3 + c.z * 7) % 20 != 0) {
				if (c.awake == 0) System.arraycopy(c.corner, 0, c.before, 0, 4);
				c.awake = -1;
				continue;
			}
			c.awake = Math.max(0, c.awake - 1);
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
			c.lips = c.falls && over != null && over.falls ? over.lips : 0;
			c.floor = under != null && !under.falls ? under.shown - 1 : 0;
			if (!c.falls) continue;
			for (int i = 0; i < 4; i++) {
				Cell from = cell(c.x + SX[i], c.y, c.z + SZ[i]);
				if (from != null && !from.falls) c.lips |= 1 << i;
			}
			if (RANDOM.nextInt(6) != 0) continue;
			int side = RANDOM.nextInt(4);
			double along = RANDOM.nextDouble(), x = c.lips == 0 ? along : SX[side] == 0 ? along : 0.5 + SX[side] * 0.4, z = c.lips == 0 ? RANDOM.nextDouble() : SZ[side] == 0 ? along : 0.5 + SZ[side] * 0.4;
			if (c.lips == 0 || (c.lips >> side & 1) != 0) SpellEffects.drop(new Vec3(c.x + x, c.y + c.floor + 0.2, c.z + z), new Vec3(0, under == null ? -0.15 : 0.12, 0), 0.6);
		}
	}

	/** The shape of a cell depends on the ones around it. */
	private static void wake(Cell c) {
		for (int dx = -1; dx <= 1; dx++)
			for (int dz = -1; dz <= 1; dz++) wake(c.x + dx, c.y, c.z + dz);
		for (int dy = -1; dy <= 1; dy += 2) wake(c.x, c.y + dy, c.z);
	}

	private static void wake(int x, int y, int z) {
		Cell c = cell(x, y, z);
		if (c != null) c.awake = 2;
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
		look = new Vector3f(Minecraft.getInstance().gameRenderer.mainCamera().forwardVector());
		PoseStack poses = context.poseStack();
		// All of it faces up, so the normal is worked out once and not for every vertex.
		up = poses.last().transformNormal(0, 1, 0, new Vector3f());
		context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.entityTranslucent(TEXTURE), (pose, buffer) -> {
			for (Cell c : CELLS.values()) if (!c.falls && visible(c, camera)) still(pose, buffer, c, camera, partial);
		});
		context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.entityTranslucent(FALLING), (pose, buffer) -> {
			for (Cell c : CELLS.values()) {
				if (!c.falls || !visible(c, camera)) continue;
				if (c.lips != 0) curtain(pose, buffer, c, camera, partial);
				else if (c.target > 0.2f) falling(pose, buffer, c, camera, partial);
			}
		});
	}

	/** Close enough and not behind the camera. */
	private static boolean visible(Cell c, Vec3 camera) {
		double x = c.x + 0.5 - camera.x, y = c.y + 0.5 - camera.y, z = c.z + 0.5 - camera.z;
		return x * x + y * y + z * z < FAR * FAR && x * look.x() + y * look.y() + z * look.z() > -1;
	}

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
		int depth = (int) Mth.lerp(Math.min(1, deep * 2), 165, 255), color = depth << 24 | 0xFFFFFF;
		int frame = time / 3 % FRAMES;
		if (!c.covered) for (int i = 3; i >= 0; i--)
			put(pose, buffer, x + CX[i], y + h[i], z + CZ[i], ((c.x & 1) + CX[i]) * 0.5f, (frame + ((c.z & 1) + CZ[i]) * 0.5f) / FRAMES,
				// It fades towards its edge instead of ending in a step.
				(int) (depth * Mth.clamp((h[i] - 0.012f) * 22, 0, 1)) << 24 | 0xFFFFFF, c.light, 1);
		for (int i = 0; i < 4; i++) {
			if (!c.open[i]) continue;
			int n = i + 1 & 3;
			// The edge of a puddle has no height to show.
			if (h[i] < 0.03f && h[n] < 0.03f) continue;
			put(pose, buffer, x + CX[i], y + h[i], z + CZ[i], 0, frame / (float) FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[i], y + 0.012f, z + CZ[i], 0, (frame + h[i] * 0.5f) / FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[n], y + 0.012f, z + CZ[n], 0.5f, (frame + h[n] * 0.5f) / FRAMES, color, c.light, 0.6f);
			put(pose, buffer, x + CX[n], y + h[n], z + CZ[n], 0.5f, frame / (float) FRAMES, color, c.light, 0.6f);
		}
	}

	/** Water that runs over an edge and comes down close to the wall. */
	private static void curtain(PoseStack.Pose pose, VertexConsumer buffer, Cell c, Vec3 camera, float partial) {
		float x = (float) (c.x - camera.x), y = (float) (c.y - camera.y), z = (float) (c.z - camera.z);
		float run = (time + partial) * 0.09f % 1;
		int color = (int) (255 * Math.min(0.85f, 0.4f + c.shown * 4)) << 24 | 0x9CC8F4;
		for (int i = 0; i < 4; i++) {
			if ((c.lips >> i & 1) == 0) continue;
			int n = i + 1 & 3;
			Cell from = cell(c.x + SX[i], c.y, c.z + SZ[i]);
			boolean edge = from != null && !from.falls;
			float a = edge ? 0.012f + Mth.lerp(partial, c.before[i], c.corner[i]) : 1, b = edge ? 0.012f + Mth.lerp(partial, c.before[n], c.corner[n]) : 1;
			// It leaves the edge with some speed, so it gets away from the wall on its way down.
			float near = edge ? 0 : 0.12f, far = 0.12f, foot = Math.min(0, c.floor);
			float dx = -SX[i], dz = -SZ[i];
			put(pose, buffer, x + CX[i] + dx * near, y + a, z + CZ[i] + dz * near, 0, -a - run, color, c.light, 1);
			put(pose, buffer, x + CX[i] + dx * far, y + foot, z + CZ[i] + dz * far, 0, -foot - run, color, c.light, 0.85f);
			put(pose, buffer, x + CX[n] + dx * far, y + foot, z + CZ[n] + dz * far, 1, -foot - run, color, c.light, 0.85f);
			put(pose, buffer, x + CX[n] + dx * near, y + b, z + CZ[n] + dz * near, 1, -b - run, color, c.light, 1);
		}
	}

	/** A column that gets thinner the less water it carries. */
	private static void falling(PoseStack.Pose pose, VertexConsumer buffer, Cell c, Vec3 camera, float partial) {
		float x = (float) (c.x + 0.5 - camera.x), y = (float) (c.y - camera.y), z = (float) (c.z + 0.5 - camera.z);
		float half = 0.05f + 0.25f * Mth.sqrt(Math.min(1, c.shown)), top = (time + partial) * 0.09f % 1;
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
		int r = (int) ((color >> 16 & 255) * shade), g = (int) ((color >> 8 & 255) * shade), b = (int) ((color & 255) * shade);
		buffer.addVertex(pose, x, y, z).setColor(color & 0xFF000000 | r << 16 | g << 8 | b).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(up.x(), up.y(), up.z());
	}
}
