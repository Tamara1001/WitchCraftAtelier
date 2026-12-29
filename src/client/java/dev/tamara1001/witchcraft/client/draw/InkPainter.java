package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.canvas.InkStroke;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.core.math.Vec2;

/** Draws strokes on an image with hard pixels, one stamp of the nib at a time. */
public final class InkPainter {
	/** What to do with every pixel the nib touches. */
	public interface Pixel { void set(int x, int y); }

	private InkPainter() {}

	public static void paint(NativeImage image, CanvasStyle style, Ink ink) {
		for (InkStroke stroke : ink.strokes()) paint(image, style, stroke);
	}

	public static void paint(NativeImage image, CanvasStyle style, InkStroke stroke) {
		int base = 0xFF000000 | stroke.color(), light = lighten(base);
		// A few lighter pixels make the ink look absorbed by the paper instead of printed.
		trace(style, stroke, (x, y) -> image.setPixel(x, y, (x * 7 + y * 13 + (x * y) % 5) % 11 == 0 ? light : base));
	}

	/** Dotted, for guides. */
	public static void dots(NativeImage image, CanvasStyle style, Ink ink, int color) {
		for (InkStroke stroke : ink.strokes()) trace(style, stroke, (x, y) -> { if ((x + y) % 2 == 0) image.setPixel(x, y, color); });
	}

	public static void trace(CanvasStyle style, InkStroke stroke, Pixel out) {
		int w = style.pixelWidth(), h = style.pixelHeight();
		float side = style.side() * CanvasStyle.PIXELS_PER_BLOCK;
		Pen pen = Pen.byOrdinal(stroke.pen());
		int count = stroke.points().length;
		if (count == 0) return;
		float total = 0;
		for (int i = 1; i < count; i++) total += Vec2.distance(stroke.point(i - 1), stroke.point(i)) * side;
		float done = 0;
		for (int i = 0; i < count; i++) {
			Vec2 a = stroke.point(Math.max(0, i - 1)).times(side), b = stroke.point(i).times(side);
			float length = Vec2.distance(a, b);
			int steps = Math.max(1, (int) Math.ceil(length * 2));
			for (int s = 0; s <= steps; s++) {
				Vec2 p = Vec2.lerp(a, b, (float) s / steps);
				float along = total < 1 ? 0.5f : (done + length * s / steps) / total;
				stamp(p.x(), h - p.y(), pen.width * CanvasStyle.PIXELS_PER_BLOCK * pen.pressure(along), pen.flat, w, h, out);
			}
			done += length;
		}
	}

	private static void stamp(float cx, float cy, float width, boolean flat, int w, int h, Pixel out) {
		float r = width / 2;
		if (r <= 0.8f) {
			put((int) cx, (int) cy, w, h, out);
			if (r > 0.6f) put((int) (cx + 0.5f), (int) cy, w, h, out);
			return;
		}
		for (int y = (int) Math.floor(cy - r); y <= cy + r; y++)
			for (int x = (int) Math.floor(cx - r); x <= cx + r; x++) {
				float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
				// A flat nib is a thin bar at 45 degrees; the rest are discs.
				boolean inside = flat
					? Math.abs(dx + dy) <= Math.max(1.6f, width * 0.35f) && Math.abs(dx - dy) <= width
					: dx * dx + dy * dy <= r * r;
				if (inside) put(x, y, w, h, out);
			}
	}

	private static void put(int x, int y, int w, int h, Pixel out) {
		if (x >= 0 && y >= 0 && x < w && y < h) out.set(x, y);
	}

	private static int lighten(int color) {
		int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
		return 0xFF000000 | r + (255 - r) / 6 << 16 | g + (255 - g) / 6 << 8 | b + (255 - b) / 6;
	}
}
