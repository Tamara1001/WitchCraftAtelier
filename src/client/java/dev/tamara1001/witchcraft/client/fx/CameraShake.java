package dev.tamara1001.witchcraft.client.fx;

import net.minecraft.util.Mth;

/** Shake of the camera, in degrees. It fades by itself. */
public final class CameraShake {
	private static final float MAX = 2.4f;
	private static float amount, previous;

	private CameraShake() {}

	public static void add(float degrees) { amount = Math.min(MAX, amount + degrees); }

	static void tick() {
		previous = amount;
		amount = amount < 0.02f ? 0 : amount * 0.82f;
	}

	public static float amount(float partialTicks) { return Mth.lerp(partialTicks, previous, amount); }

	/** Two unrelated waves, one per axis. */
	public static float wave(int axis) {
		double t = System.nanoTime() / 1e9;
		return (float) (Math.sin(t * (axis == 0 ? 61 : 53)) * 0.6 + Math.sin(t * (axis == 0 ? 37 : 43) + 2) * 0.4);
	}
}
