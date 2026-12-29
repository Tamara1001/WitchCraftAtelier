package dev.tamara1001.witchcraft.core.onnx;

/** Dense row-major tensor holding either floats or the integers ONNX uses for shapes. */
public record Tensor(float[] floats, long[] longs, int[] shape) {
	public static Tensor ofFloats(float[] values, int... shape) { return new Tensor(values, null, shape); }

	public static Tensor ofLongs(long[] values, int... shape) { return new Tensor(null, values, shape); }

	public static int sizeOf(int[] shape) {
		int size = 1;
		for (int d : shape) size *= d;
		return size;
	}

	public int size() { return sizeOf(shape); }

	public Tensor withShape(int... shape) { return new Tensor(floats, longs, shape); }
}
