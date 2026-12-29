package dev.tamara1001.witchcraft.canvas;

import dev.tamara1001.witchcraft.core.math.Vec2;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a canvas is in the world. {@code forward} is the direction of someone looking straight at the paper;
 * right and up are the ones that viewer sees. {@code out} is where the magic comes from: through the paper,
 * away from the viewer, unless the canvas is flipped.
 */
public record CanvasFrame(Vec3 center, Vec3 right, Vec3 up, Vec3 forward, Vec3 out) {
	public static CanvasFrame of(Vec3 center, float pitch, float yaw, float roll, boolean flipped) {
		Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
		double y = yaw * Mth.DEG_TO_RAD;
		Vec3 right0 = new Vec3(-Math.cos(y), 0, -Math.sin(y));
		Vec3 up0 = right0.cross(forward);
		double r = roll * Mth.DEG_TO_RAD, c = Math.cos(r), s = Math.sin(r);
		Vec3 right = right0.scale(c).add(up0.scale(s));
		Vec3 up = up0.scale(c).subtract(right0.scale(s));
		return new CanvasFrame(center, right, up, forward, flipped ? forward.scale(-1) : forward);
	}

	/** A point of the paper, given in ink units, to the world. */
	public Vec3 point(CanvasStyle style, Vec2 ink) {
		float side = style.side();
		return center.add(right.scale((ink.x() - style.unitWidth() / 2) * side)).add(up.scale((ink.y() - style.unitHeight() / 2) * side));
	}

	/** Where a ray crosses the paper, in ink units, or null. */
	public Vec2 pick(CanvasStyle style, Vec3 from, Vec3 direction) {
		double facing = direction.dot(forward);
		if (Math.abs(facing) < 1e-4) return null;
		double t = center.subtract(from).dot(forward) / facing;
		if (t <= 0) return null;
		Vec3 local = from.add(direction.scale(t)).subtract(center);
		float side = style.side();
		return new Vec2((float) (local.dot(right) / side) + style.unitWidth() / 2, (float) (local.dot(up) / side) + style.unitHeight() / 2);
	}

	/** A direction in seal space (x right, y up, z out of the paper) to the world. */
	public Vec3 direction(float x, float y, float z) {
		return right.scale(x).add(up.scale(y)).add(out.scale(z));
	}
}
