package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.math.Vec3;

public final class SpellDirection {
	private static final float ForceTiltMaxDeg = 76f;
	private static final float MinSurfaceMagnitude = 0.001f;

	/** Where the spell points, and how far it leans on each axis in whole degrees. */
	public record Aim(Vec3 direction, float xTiltDeg, float yTiltDeg) {}

	public static Aim fromSurface(Vec2 surface, float force) {
		float magnitude = surface.magnitude();
		if (magnitude < MinSurfaceMagnitude) {
			return new Aim(Vec3.FORWARD, 0f, 0f);
		}

		float tilt = Mathf.clamp01(force) * ForceTiltMaxDeg * Mathf.Deg2Rad;
		float surfaceScale = Mathf.sin(tilt) / magnitude;
		var direction = new Vec3(surface.x() * surfaceScale, surface.y() * surfaceScale, Mathf.cos(tilt));
		float xTiltDeg = Mathf.round(Mathf.atan2(direction.x(), direction.z()) * Mathf.Rad2Deg);
		float yTiltDeg = Mathf.round(Mathf.atan2(direction.y(), direction.z()) * Mathf.Rad2Deg);
		return new Aim(direction, xTiltDeg, yTiltDeg);
	}
}
