package dev.tamara1001.witchcraft.core.math;

/** Immutable 3D vector. In seal space, X and Y lie on the paper and Z leaves it on the inked side. */
public record Vec3(float x, float y, float z) {
	public static final Vec3 ZERO = new Vec3(0f, 0f, 0f);
	public static final Vec3 FORWARD = new Vec3(0f, 0f, 1f);

	public Vec3 plus(Vec3 o) { return new Vec3(x + o.x, y + o.y, z + o.z); }
	public Vec3 minus(Vec3 o) { return new Vec3(x - o.x, y - o.y, z - o.z); }
	public Vec3 times(float k) { return new Vec3(x * k, y * k, z * k); }
	public Vec3 div(float k) { return new Vec3(x / k, y / k, z / k); }
	public float dot(Vec3 o) { return x * o.x + y * o.y + z * o.z; }
	public float sqrMagnitude() { return dot(this); }
	public float magnitude() { return (float) Math.sqrt(sqrMagnitude()); }
	public Vec3 normalized() { float m = magnitude(); return m > 1e-5f ? div(m) : ZERO; }
}
