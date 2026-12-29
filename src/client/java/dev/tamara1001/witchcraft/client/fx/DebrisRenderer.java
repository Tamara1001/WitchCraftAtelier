package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import org.joml.Quaternionf;

/** A tumbling block. */
public class DebrisRenderer extends EntityRenderer<DebrisEntity, DebrisRenderer.State> {
	public DebrisRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.4f;
	}

	public static class State extends EntityRenderState {
		final MovingBlockRenderState block = new MovingBlockRenderState();
		final Quaternionf spin = new Quaternionf();
	}

	@Override public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(DebrisEntity debris, State state, float partialTicks) {
		super.extractRenderState(debris, state, partialTicks);
		BlockPos pos = lit(debris.level(), BlockPos.containing(debris.getX(), debris.getY() + 0.5, debris.getZ()));
		state.block.randomSeedPos = BlockPos.ZERO;
		state.block.blockPos = pos;
		state.block.blockState = debris.state();
		if (debris.level() instanceof ClientLevel level) {
			state.block.biome = level.getBiome(pos);
			state.block.cardinalLighting = level.cardinalLighting();
			state.block.lightEngine = level.getLightEngine();
		}
		debris.turnOld.slerp(debris.turn, partialTicks, state.spin);
	}

	/** Each face takes the light of the block next to it, so look for the closest place above with nothing around. */
	private static BlockPos lit(Level level, BlockPos pos) {
		for (int up = 0; up < 5; up++) {
			BlockPos at = pos.above(up);
			boolean free = true;
			for (Direction side : Direction.values()) free &= !level.getBlockState(at.relative(side)).isSolidRender();
			if (free) return at;
		}
		return pos.above();
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector out, CameraRenderState camera) {
		if (state.block.blockState.getRenderShape() == RenderShape.MODEL) {
			poses.pushPose();
			poses.translate(0, 0.41, 0);
			poses.mulPose(state.spin);
			poses.scale(0.82f, 0.82f, 0.82f);
			poses.translate(-0.5, -0.5, -0.5);
			out.submitMovingBlock(poses, state.block, state.outlineColor);
			poses.popPose();
		}
		super.submit(state, poses, out, camera);
	}
}
