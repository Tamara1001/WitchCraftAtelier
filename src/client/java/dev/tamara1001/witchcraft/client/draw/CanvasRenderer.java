package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasFrame;
import dev.tamara1001.witchcraft.spell.Element;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Draws a canvas: the drawn side, the back and, over both, the glow of the ink. */
public class CanvasRenderer extends EntityRenderer<CanvasEntity, CanvasRenderer.State> {
	private static final Identifier BACK = WitchCraft.id("textures/canvas/back.png");
	/** Half the thickness of the paper, in blocks. */
	private static final float HALF = 0.006f;

	public CanvasRenderer(EntityRendererProvider.Context context) { super(context); }

	public static class State extends EntityRenderState {
		Identifier sheet, mask;
		CanvasFrame frame;
		float halfWidth, halfHeight;
		int glow, glowAge, color;
	}

	@Override public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(CanvasEntity canvas, State state, float partialTicks) {
		super.extractRenderState(canvas, state, partialTicks);
		var textures = CanvasTextures.of(canvas);
		state.sheet = textures.sheet;
		state.mask = textures.mask;
		state.frame = canvas.frame();
		state.halfWidth = canvas.style().width / 2;
		state.halfHeight = canvas.style().height / 2;
		state.glow = canvas.glow();
		state.glowAge = Math.min(30000, canvas.tickCount - canvas.glowSince);
		state.color = 0xFF000000 | Element.ofSigil(canvas.sigil()).ramp[2];
		if (state.glow == CanvasEntity.ACTIVE) state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector out, CameraRenderState camera) {
		int light = state.lightCoords;
		out.submitCustomGeometry(poses, RenderTypes.entityCutout(state.sheet), (pose, buffer) ->
			quad(pose, buffer, state, -HALF, false, -1, OverlayTexture.NO_OVERLAY, light));
		out.submitCustomGeometry(poses, RenderTypes.entityCutout(BACK), (pose, buffer) ->
			quad(pose, buffer, state, HALF, true, -1, OverlayTexture.NO_OVERLAY, light));
		if (state.glow != CanvasEntity.DARK) {
			int data = OverlayTexture.pack(state.glowAge, state.glow);
			out.submitCustomGeometry(poses, SealInk.GLOW.apply(state.mask), (pose, buffer) -> {
				quad(pose, buffer, state, -HALF * 2, false, state.color, data, light);
				quad(pose, buffer, state, HALF * 2, true, state.color, data, light);
			});
		}
		super.submit(state, poses, out, camera);
	}

	/** One side of the paper, {@code depth} blocks along the viewer's direction. Lit as if it faced up, so ink reads the same from any side. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, State s, float depth, boolean back, int color, int overlay, int light) {
		int[][] corners = back ? new int[][] {{1, -1}, {-1, -1}, {-1, 1}, {1, 1}} : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
		for (int[] c : corners) {
			Vec3 p = s.frame.right().scale(c[0] * s.halfWidth).add(s.frame.up().scale(c[1] * s.halfHeight)).add(s.frame.forward().scale(depth));
			buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(c[0] < 0 ? 0 : 1, c[1] < 0 ? 1 : 0)
				.setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
		}
	}
}
