package dev.tamara1001.witchcraft.core.math;

/** Immutable 2D vector. On paper, X points right and Y points up. */
public record Vec2(float x, float y) {
	public static final Vec2 ZERO = new Vec2(0f, 0f);
	public static final Vec2 ONE = new Vec2(1f, 1f);
	public static final Vec2 RIGHT = new Vec2(1f, 0f);
	public static final Vec2 LEFT = new Vec2(-1f, 0f);
	public static final Vec2 UP = new Vec2(0f, 1f);
	public static final Vec2 DOWN = new Vec2(0f, -1f);

	public Vec2 plus(Vec2 o) { return new Vec2(x + o.x, y + o.y); }
	public Vec2 minus(Vec2 o) { return new Vec2(x - o.x, y - o.y); }
	public Vec2 times(float k) { return new Vec2(x * k, y * k); }
	public Vec2 times(Vec2 o) { return new Vec2(x * o.x, y * o.y); }
	public Vec2 div(float k) { return new Vec2(x / k, y / k); }
	public Vec2 negate() { return new Vec2(-x, -y); }
	public float dot(Vec2 o) { return x * o.x + y * o.y; }
	/** Z of the 3D cross product. */
	public float cross(Vec2 o) { return x * o.y - y * o.x; }
	public float sqrMagnitude() { return x * x + y * y; }
	public float magnitude() { return (float) Math.sqrt(x * x + y * y); }
	public Vec2 normalized() { float m = magnitude(); return m > 1e-5f ? div(m) : ZERO; }
	/** Counterclockwise quarter turn. */
	public Vec2 perpendicular() { return new Vec2(-y, x); }

	public static float dot(Vec2 a, Vec2 b) { return a.dot(b); }
	public static float distance(Vec2 a, Vec2 b) { return a.minus(b).magnitude(); }
	public static Vec2 lerp(Vec2 a, Vec2 b, float t) { t = Mathf.clamp01(t); return new Vec2(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t); }
	public static Vec2 lerpUnclamped(Vec2 a, Vec2 b, float t) { return new Vec2(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t); }
	public static Vec2 min(Vec2 a, Vec2 b) { return new Vec2(Math.min(a.x, b.x), Math.min(a.y, b.y)); }
	public static Vec2 max(Vec2 a, Vec2 b) { return new Vec2(Math.max(a.x, b.x), Math.max(a.y, b.y)); }
	/** Unsigned angle in degrees. */
	public static float angle(Vec2 a, Vec2 b) {
		float d = (float) Math.sqrt(a.sqrMagnitude() * b.sqrMagnitude());
		return d < 1e-15f ? 0f : (float) Math.acos(Mathf.clamp(a.dot(b) / d, -1f, 1f)) * Mathf.Rad2Deg;
	}
	/** Signed angle in degrees, counterclockwise positive. */
	public static float signedAngle(Vec2 a, Vec2 b) { return angle(a, b) * Mathf.sign(a.cross(b)); }
}
