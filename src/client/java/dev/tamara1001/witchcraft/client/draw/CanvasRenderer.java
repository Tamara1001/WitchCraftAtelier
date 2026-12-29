package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasFrame;
import dev.tamara1001.witchcraft.canvas.PenItem;
import dev.tamara1001.witchcraft.client.fx.ShaderPacks;
import dev.tamara1001.witchcraft.spell.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Draws a canvas: the drawn side, the back and, over both, the glow of the ink. */
public class CanvasRenderer extends EntityRenderer<CanvasEntity, CanvasRenderer.State> {
	private static final Identifier BACK = WitchCraft.id("textures/canvas/back.png");
	/** Half the thickness of the paper, in blocks. */
	private static final float HALF = 0.006f;

	private static final Identifier FLOW = WitchCraft.id("textures/canvas/flow.png");
	private static final int FLIP_TICKS = 9, FLOW_TICKS = 50;

	private final ItemModelResolver items;

	public CanvasRenderer(EntityRendererProvider.Context context) {
		super(context);
		items = context.getItemModelResolver();
	}

	public static class State extends EntityRenderState {
		Identifier sheet, mask;
		CanvasFrame frame;
		float halfWidth, halfHeight;
		int glow, glowAge, color;
		/** Sides of the paper as it is seen, which turns when it is flipped, and how much it bobs in the air. */
		Vec3 right, forward;
		float bob;
		/** Ticks since the view opened or the canvas was flipped: the arrows show then where the spell will go. */
		float flow;
		boolean drawing;
		/** Open page of a notebook, or -1 if it is a single sheet. */
		int page;
		final ItemStackRenderState pen = new ItemStackRenderState();
		Vec3 penAt;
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
		state.page = canvas.style().pages > 1 ? canvas.page() : -1;
		state.glow = canvas.glow();
		state.glowAge = Math.min(30000, canvas.tickCount - canvas.glowSince);
		state.color = 0xFF000000 | Element.ofSigil(canvas.sigil()).ramp[2];
		float flipped = canvas.tickCount - canvas.flippedSince + partialTicks;
		float t = Mth.clamp(flipped / FLIP_TICKS, 0, 1), eased = t * t * (3 - 2 * t);
		// The second half comes back from the other side, so the drawing always ends up facing the artist.
		double angle = Math.PI * (eased < 0.5f ? eased : eased - 1);
		state.right = state.frame.right().scale(Math.cos(angle)).add(state.frame.forward().scale(Math.sin(angle)));
		state.forward = state.frame.forward().scale(Math.cos(angle)).subtract(state.frame.right().scale(Math.sin(angle)));
		state.drawing = DrawFocus.drawingOn(canvas);
		state.bob = canvas.floating() && !DrawFocus.active() ? Mth.sin((canvas.tickCount + partialTicks) * 0.06f + canvas.getId()) * 0.025f : 0;
		state.flow = Math.min(flipped - FLIP_TICKS * 0.5f, canvas.tickCount + partialTicks);
		extractPen(canvas, state);
		if (flipped < FLIP_TICKS) state.penAt = null;
		if (state.glow == CanvasEntity.ACTIVE) state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
	}

	/** The pen in the player's hand, with its tip where the mouse is. */
	private void extractPen(CanvasEntity canvas, State state) {
		state.penAt = null;
		var player = Minecraft.getInstance().player;
		if (!state.drawing || DrawFocus.pen == null || player == null) return;
		ItemStack pen = player.getMainHandItem().getItem() instanceof PenItem ? player.getMainHandItem() : player.getOffhandItem();
		if (!(pen.getItem() instanceof PenItem)) return;
		items.updateForNonLiving(state.pen, pen, ItemDisplayContext.NONE, canvas);
		state.penAt = state.frame.point(canvas.style(), DrawFocus.pen).subtract(state.frame.center())
			.subtract(state.frame.forward().scale(HALF + DrawFocus.penLift * 0.03));
	}

	private static void submitPen(State s, PoseStack poses, SubmitNodeCollector out) {
		Vec3 along = s.frame.forward().scale(-0.8).add(s.frame.right().scale(0.5)).add(s.frame.up().scale(0.45)).normalize();
		poses.pushPose();
		poses.translate(s.penAt.x, s.penAt.y, s.penAt.z);
		poses.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) along.x, (float) along.y, (float) along.z));
		// The camera steps back for bigger sheets, so the pen grows with them.
		float scale = 0.06f + 0.4f * Math.max(s.halfWidth, s.halfHeight);
		poses.scale(scale, scale, scale);
		poses.translate(0, 0.5, 0);
		s.pen.submit(poses, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poses.popPose();
	}

	/** Frames that leave the paper along with the magic: towards the artist or away from them. */
	private static void submitFlow(State s, PoseStack poses, SubmitNodeCollector out) {
		boolean towards = s.frame.out().dot(s.frame.forward()) < 0;
		int rgb = towards ? 0xFFB04A : 0x6FC4FF;
		float side = Math.max(s.halfWidth, s.halfHeight);
		out.submitCustomGeometry(poses, RenderTypes.entityTranslucentEmissive(FLOW), (pose, buffer) -> {
			for (int i = 0; i < 3; i++) {
				float along = (s.flow / 18 + i / 3f) % 1;
				float alpha = 0.7f * Mth.sin(along * Mth.PI) * Mth.clamp((FLOW_TICKS - s.flow) / 12, 0, 1);
				if (alpha < 0.1f) continue;
				Vec3 shift = s.frame.out().scale(side * (0.05 + along * 0.7));
				for (int[] c : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
					Vec3 p = s.frame.right().scale(c[0] * side * 1.2).add(s.frame.up().scale(c[1] * side * 1.2)).add(shift);
					buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor((int) (alpha * 255) << 24 | rgb).setUv(c[0] < 0 ? 0 : 1, c[1] < 0 ? 1 : 0)
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector out, CameraRenderState camera) {
		int light = state.lightCoords;
		poses.pushPose();
		poses.translate(0, state.bob, 0);
		out.submitCustomGeometry(poses, RenderTypes.entityCutout(state.sheet), (pose, buffer) ->
			quad(pose, buffer, state, -HALF, false, -1, OverlayTexture.NO_OVERLAY, light));
		if (state.page < 0) out.submitCustomGeometry(poses, RenderTypes.entityCutout(BACK), (pose, buffer) ->
			quad(pose, buffer, state, HALF, true, -1, OverlayTexture.NO_OVERLAY, light));
		else out.submitCustomGeometry(poses, RenderTypes.entityCutout(NotebookModel.PARTS), (pose, buffer) ->
			NotebookModel.draw(pose, buffer, state.right, state.frame.up(), state.forward, new Vec3(0, 1, 0), state.page, light));
		if (state.glow != CanvasEntity.DARK) {
			// Shader packs only take programs they know: with one, the ink glows like the eyes of a spider and the pulse goes in its colour.
			boolean pack = ShaderPacks.inUse();
			int data = pack ? OverlayTexture.NO_OVERLAY : OverlayTexture.pack(state.glowAge, state.glow);
			int color = pack ? pulse(state) : state.color;
			out.submitCustomGeometry(poses, pack ? RenderTypes.eyes(state.mask) : SealInk.GLOW.apply(state.mask), (pose, buffer) -> {
				quad(pose, buffer, state, -HALF * 2, false, color, data, light);
				quad(pose, buffer, state, state.page < 0 ? HALF * 2 : NotebookModel.BACK + HALF, true, color, data, light);
			});
		}
		poses.popPose();
		if (state.drawing && state.flow > 0 && state.flow < FLOW_TICKS) submitFlow(state, poses, out);
		if (state.penAt != null) submitPen(state, poses, out);
		super.submit(state, poses, out, camera);
	}

	private static int pulse(State s) {
		float level = s.glow == CanvasEntity.PREPARED ? 0.4f + 0.15f * Mth.sin(s.ageInTicks * 0.11f) : 0.85f + 0.15f * Mth.sin(s.ageInTicks * 0.55f);
		return ARGB.scaleRGB(s.color, level);
	}

	/** One side of the paper, {@code depth} blocks along the viewer's direction. Lit as if it faced up, so ink reads the same from any side. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, State s, float depth, boolean back, int color, int overlay, int light) {
		int[][] corners = back ? new int[][] {{1, -1}, {-1, -1}, {-1, 1}, {1, 1}} : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
		for (int[] c : corners) {
			Vec3 p = s.right.scale(c[0] * s.halfWidth).add(s.frame.up().scale(c[1] * s.halfHeight)).add(s.forward.scale(depth));
			buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(c[0] < 0 ? 0 : 1, c[1] < 0 ? 1 : 0)
				.setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
		}
	}
}
