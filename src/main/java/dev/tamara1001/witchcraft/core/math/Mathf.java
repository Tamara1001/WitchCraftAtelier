package dev.tamara1001.witchcraft.core.math;

/** Float math with the semantics the recognition code was tuned with. */
public final class Mathf {
	public static final float PI = (float) Math.PI;
	public static final float Deg2Rad = PI / 180f;
	public static final float Rad2Deg = 180f / PI;
	public static final float Infinity = Float.POSITIVE_INFINITY;
	public static final float Epsilon = Float.MIN_VALUE;

	private Mathf() {}

	public static float abs(float v) { return Math.abs(v); }
	public static int abs(int v) { return Math.abs(v); }
	public static float min(float a, float b) { return Math.min(a, b); }
	public static int min(int a, int b) { return Math.min(a, b); }
	public static float max(float a, float b) { return Math.max(a, b); }
	public static int max(int a, int b) { return Math.max(a, b); }
	public static float min(float a, float b, float... rest) { float m = Math.min(a, b); for (float r : rest) m = Math.min(m, r); return m; }
	public static float max(float a, float b, float... rest) { float m = Math.max(a, b); for (float r : rest) m = Math.max(m, r); return m; }
	public static float sqrt(float v) { return (float) Math.sqrt(v); }
	public static float pow(float b, float e) { return (float) Math.pow(b, e); }
	public static float exp(float v) { return (float) Math.exp(v); }
	public static float log(float v) { return (float) Math.log(v); }
	public static float sin(float v) { return (float) Math.sin(v); }
	public static float cos(float v) { return (float) Math.cos(v); }
	public static float tan(float v) { return (float) Math.tan(v); }
	public static float acos(float v) { return (float) Math.acos(v); }
	public static float asin(float v) { return (float) Math.asin(v); }
	public static float atan(float v) { return (float) Math.atan(v); }
	public static float atan2(float y, float x) { return (float) Math.atan2(y, x); }
	public static float floor(float v) { return (float) Math.floor(v); }
	public static float ceil(float v) { return (float) Math.ceil(v); }
	public static int floorToInt(float v) { return (int) Math.floor(v); }
	public static int ceilToInt(float v) { return (int) Math.ceil(v); }
	/** Rounds half to even, like the original. */
	public static int roundToInt(float v) { return (int) Math.rint(v); }
	public static float round(float v) { return (float) Math.rint(v); }
	public static float sign(float v) { return v >= 0f ? 1f : -1f; }
	public static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }
	public static int clamp(int v, int lo, int hi) { return v < lo ? lo : Math.min(v, hi); }
	public static float clamp01(float v) { return clamp(v, 0f, 1f); }
	public static float lerp(float a, float b, float t) { return a + (b - a) * clamp01(t); }
	public static float inverseLerp(float a, float b, float v) { return a == b ? 0f : clamp01((v - a) / (b - a)); }
	public static float smoothStep(float a, float b, float t) { t = clamp01(t); t = t * t * (3f - 2f * t); return b * t + a * (1f - t); }
	public static float repeat(float t, float length) { return clamp(t - floor(t / length) * length, 0f, length); }
	public static float deltaAngle(float current, float target) { float d = repeat(target - current, 360f); return d > 180f ? d - 360f : d; }
	public static boolean approximately(float a, float b) { return abs(b - a) < Math.max(1e-6f * Math.max(abs(a), abs(b)), 1e-6f); }
}
