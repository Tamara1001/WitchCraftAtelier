package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** After an impact the ground ripples: copies of the blocks around it hop one ring after another. The world doesn't change. */
final class GroundWave {
	private static final int HOP_TICKS = 9, MAX_BLOCKS = 260;
	private static final List<Hop> HOPS = new ArrayList<>();
	private static int now;

	private record Hop(MovingBlockRenderState block, int start, float height, float tiltX, float tiltZ) {}

	private GroundWave() {}

	static void clear() { HOPS.clear(); }

	static void tick(ClientLevel level) {
		now++;
		HOPS.removeIf(h -> now > h.start + HOP_TICKS || level.getBlockState(h.block.blockPos.below()) != h.block.blockState);
	}

	static void start(ClientLevel level, Vec3 at, float power) {
		int radius = Math.min(8, 2 + Math.round(2.2f * power));
		BlockPos center = BlockPos.containing(at);
		for (int dx = -radius; dx <= radius; dx++)
			for (int dz = -radius; dz <= radius; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > radius || d < 1 || HOPS.size() >= MAX_BLOCKS) continue;
				BlockPos.MutableBlockPos pos = center.offset(dx, 2, dz).mutable();
				for (int i = 0; i < 5 && !level.getBlockState(pos).blocksMotion(); i++) pos.move(0, -1, 0);
				BlockState state = level.getBlockState(pos);
				if (!state.isCollisionShapeFullBlock(level, pos) || state.getRenderShape() != RenderShape.MODEL || level.getBlockState(pos.above()).blocksMotion()) continue;
				var block = new MovingBlockRenderState();
				block.blockState = state;
				block.randomSeedPos = pos.immutable();
				// Lit from the air above, or it would be black.
				block.blockPos = pos.above().immutable();
				block.biome = level.getBiome(pos);
				block.cardinalLighting = level.cardinalLighting();
				block.lightEngine = level.getLightEngine();
				float height = (float) (Math.min(1.1, 0.3 + 0.3 * power) * (1 - d / (radius + 1)));
				HOPS.add(new Hop(block, now + (int) (d * 1.3), height, (float) (dz / d) * height * 22, (float) (-dx / d) * height * 22));
			}
	}

	static void submit(LevelRenderContext context) {
		if (HOPS.isEmpty()) return;
		float partial = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack poses = context.poseStack();
		for (Hop hop : HOPS) {
			float t = (now + partial - hop.start) / HOP_TICKS;
			if (t <= 0 || t >= 1) continue;
			float wave = (float) Math.sin(t * Math.PI);
			BlockPos pos = hop.block.randomSeedPos;
			poses.pushPose();
			poses.translate(pos.getX() + 0.5 - camera.x, pos.getY() + 0.5 + wave * hop.height - camera.y, pos.getZ() + 0.5 - camera.z);
			poses.mulPose(Axis.XP.rotationDegrees(hop.tiltX * wave));
			poses.mulPose(Axis.ZP.rotationDegrees(hop.tiltZ * wave));
			poses.scale(1.002f, 1.002f, 1.002f);
			poses.translate(-0.5, -0.5, -0.5);
			context.submitNodeCollector().submitMovingBlock(poses, hop.block, 0);
			poses.popPose();
		}
	}
}
