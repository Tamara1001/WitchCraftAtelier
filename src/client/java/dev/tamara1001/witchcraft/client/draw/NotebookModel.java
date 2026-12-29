package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.core.math.Vec2;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * What a notebook has around its open page: a leather cover, the edge of the other pages, rings, a ribbon and one
 * numbered tab per page. Sizes in blocks, measured from the middle of the page; depth grows away from the reader.
 */
public final class NotebookModel {
	public static final Identifier PARTS = WitchCraft.id("textures/canvas/notebook_parts.png");
	/** Depth of the outer side of the cover. */
	static final float BACK = 0.045f;
	private static final float TEXTURE = 128, HALF_WIDTH = CanvasStyle.NOTEBOOK.width / 2, HALF_HEIGHT = CanvasStyle.NOTEBOOK.height / 2;
	private static final int PAGES = CanvasStyle.NOTEBOOK.pages, RINGS = 6;
	private static final float TAB_STEP = (CanvasStyle.NOTEBOOK.height - 0.04f) / PAGES, TAB_OUT = 0.07f;

	/** A piece of the texture, in texels. */
	private record Patch(int x, int y, int w, int h) {}
	private static final Patch COVER = new Patch(0, 0, 72, 92), EDGE = new Patch(72, 0, 16, 64), GOLD = new Patch(88, 0, 8, 8), LEATHER = new Patch(96, 0, 16, 16), RIBBON = new Patch(112, 0, 6, 24);

	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private final Vec3 right, up, forward, normal;
	private final int light;

	private NotebookModel(PoseStack.Pose pose, VertexConsumer buffer, Vec3 right, Vec3 up, Vec3 forward, Vec3 normal, int light) {
		this.pose = pose;
		this.buffer = buffer;
		this.right = right;
		this.up = up;
		this.forward = forward;
		this.normal = normal;
		this.light = light;
	}

	/** The three directions are the ones the reader sees; their length is the scale. {@code normal} is the side the light comes from. */
	public static void draw(PoseStack.Pose pose, VertexConsumer buffer, Vec3 right, Vec3 up, Vec3 forward, Vec3 normal, int page, int light) {
		new NotebookModel(pose, buffer, right, up, forward, normal, light).draw(page);
	}

	/** The page whose tab is at a point of the paper, in ink units, or -1. */
	static int tabAt(CanvasStyle style, Vec2 at) {
		if (style.pages < 2 || at == null) return -1;
		float out = (at.x() - style.unitWidth()) * style.side(), down = (style.unitHeight() - at.y()) * style.side() - 0.02f;
		return out <= 0 || out > TAB_OUT + 0.03f || down < 0 || down >= TAB_STEP * PAGES ? -1 : (int) (down / TAB_STEP);
	}

	private void draw(int page) {
		float w = HALF_WIDTH, h = HALF_HEIGHT;
		box(-w - 0.045f, -h - 0.03f, 0.031f, w + 0.03f, h + 0.03f, BACK, LEATHER, COVER, LEATHER, -1);
		box(-w + 0.004f, -h - 0.006f, 0, w + 0.006f, h + 0.006f, 0.03f, EDGE, EDGE, EDGE, -1);
		box(-0.02f, -h - 0.1f, 0.012f, 0.02f, -h, 0.016f, RIBBON, RIBBON, RIBBON, -1);
		for (int i = 0; i < PAGES; i++) {
			float top = h - 0.02f - i * TAB_STEP;
			boolean open = i == page;
			Patch tab = new Patch(i * 12, 96, 12, 14);
			// The open page's tab sticks out, and the others stay in the shade.
			box(w - 0.004f, top - TAB_STEP + 0.007f, open ? 0.002f : 0.014f, w + TAB_OUT + (open ? 0.02f : 0), top, open ? 0.008f : 0.02f, tab, tab, tab, open ? -1 : 0xFFB4ACB4);
		}
		for (int i = 0; i < RINGS; i++) {
			float y = h - 2 * h * (i + 0.5f) / RINGS, a = y - 0.007f, b = y + 0.007f;
			box(-w - 0.06f, a, -0.022f, -w + 0.022f, b, -0.012f, GOLD, GOLD, GOLD, -1);
			box(-w - 0.06f, a, -0.012f, -w - 0.05f, b, 0.05f, GOLD, GOLD, GOLD, -1);
			box(-w - 0.05f, a, BACK, -w + 0.022f, b, 0.052f, GOLD, GOLD, GOLD, -1);
		}
	}

	private void box(float x0, float y0, float d0, float x1, float y1, float d1, Patch front, Patch back, Patch side, int tint) {
		quad(new float[][] {{x0, y0, d0}, {x1, y0, d0}, {x1, y1, d0}, {x0, y1, d0}}, front, tint, 1);
		quad(new float[][] {{x1, y0, d1}, {x0, y0, d1}, {x0, y1, d1}, {x1, y1, d1}}, back, tint, 1);
		quad(new float[][] {{x0, y0, d1}, {x0, y0, d0}, {x0, y1, d0}, {x0, y1, d1}}, side, tint, 0.8f);
		quad(new float[][] {{x1, y0, d0}, {x1, y0, d1}, {x1, y1, d1}, {x1, y1, d0}}, side, tint, 0.8f);
		quad(new float[][] {{x0, y1, d0}, {x1, y1, d0}, {x1, y1, d1}, {x0, y1, d1}}, side, tint, 0.95f);
		quad(new float[][] {{x0, y0, d1}, {x1, y0, d1}, {x1, y0, d0}, {x0, y0, d0}}, side, tint, 0.65f);
	}

	/** Corners from the bottom left, the way a clock does not go, as seen from outside. */
	private void quad(float[][] corners, Patch patch, int tint, float shade) {
		int color = net.minecraft.util.ARGB.scaleRGB(tint, shade);
		for (int i = 0; i < 4; i++) {
			float[] c = corners[i];
			Vec3 p = right.scale(c[0]).add(up.scale(c[1])).add(forward.scale(c[2]));
			float u = patch.x + (i == 1 || i == 2 ? patch.w : 0), v = patch.y + (i < 2 ? patch.h : 0);
			buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(u / TEXTURE, v / TEXTURE)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
		}
	}
}
