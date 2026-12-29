package dev.tamara1001.witchcraft.client.draw;

import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasFrame;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.core.math.Vec2;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Rotations;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The camera of the drawing view. It glides from the player's eyes to a spot right in front of the canvas, and back
 * when the view closes, so the paper is always seen straight on.
 */
public final class DrawFocus {
	private static final double GLIDE_SECONDS = 0.35;

	private static CanvasEntity canvas;
	private static Ink ink = Ink.EMPTY;
	private static boolean open;
	private static double progress;
	private static long lastFrame;
	private static float distance;
	/** Where the pen is over the paper, or null, and how far from it: 0 while it draws. */
	static Vec2 pen;
	static float penLift = 1;

	private DrawFocus() {}

	static void open(CanvasEntity target) {
		canvas = target;
		ink = target.ink();
		open = true;
		lastFrame = System.nanoTime();
		var style = target.style();
		// Far enough for the sheet to take most of the height of the screen.
		double fov = Math.tan(Minecraft.getInstance().options.fov().get() * Mth.DEG_TO_RAD / 2);
		distance = (float) Math.max(style.height, style.width * 0.7) / 2 / (float) fov / 0.72f;
	}

	static void close() {
		open = false;
		pen = null;
	}

	static boolean drawingOn(CanvasEntity entity) { return open && entity == canvas; }

	/** True while the camera is away from the player's head. */
	public static boolean active() { return canvas != null && progress > 0.001; }

	static void zoom(float by) { distance = Mth.clamp(distance * (1 + by), 0.15f, 4f); }

	/** While drawing, the player's own ink is shown right away instead of waiting for the server. */
	static Ink inkOf(CanvasEntity entity) { return open && entity == canvas ? ink : entity.ink(); }

	static void setInk(Ink value) { ink = value; }

	public record View(Vec3 at, float yaw, float pitch) {}

	/** Called once per frame with the camera the game wanted. Returns the one to use, or null to leave it. */
	public static View update(Vec3 at, float yaw, float pitch) {
		if (canvas == null) return null;
		long now = System.nanoTime();
		double step = (now - lastFrame) / 1e9 / GLIDE_SECONDS;
		lastFrame = now;
		if (canvas.isRemoved()) open = false;
		progress = Mth.clamp(progress + (open ? step : -step), 0, 1);
		if (progress <= 0 && !open) {
			canvas = null;
			return null;
		}
		CanvasFrame frame = canvas.frame();
		Rotations r = canvas.rotations();
		Vec3 target = frame.center().subtract(frame.forward().scale(distance));
		float t = (float) (progress * progress * (3 - 2 * progress));
		return new View(at.lerp(target, t), yaw + Mth.wrapDegrees(r.y() - yaw) * t, Mth.lerp(t, pitch, r.x()));
	}

	/** The point of the canvas under the mouse, in ink units, or null. Coordinates in GUI pixels. */
	static Vec2 pick(double mouseX, double mouseY) {
		var game = Minecraft.getInstance();
		Camera camera = game.gameRenderer.mainCamera();
		double tan = Math.tan(camera.getFov() * Mth.DEG_TO_RAD / 2);
		double w = game.getWindow().getGuiScaledWidth(), h = game.getWindow().getGuiScaledHeight();
		Vector3f dir = new Vector3f(camera.forwardVector())
			.add(new Vector3f(camera.leftVector()).mul((float) ((1 - 2 * mouseX / w) * tan * game.getWindow().getWidth() / game.getWindow().getHeight())))
			.add(new Vector3f(camera.upVector()).mul((float) ((1 - 2 * mouseY / h) * tan)));
		return canvas.frame().pick(canvas.style(), camera.position(), new Vec3(dir).normalize());
	}
}
