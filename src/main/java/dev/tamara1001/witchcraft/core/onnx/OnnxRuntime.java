package dev.tamara1001.witchcraft.core.onnx;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs a small convolutional network in plain Java. The official runtime adds about 55 MB of native libraries
 * to the jar; this model needs only fourteen simple operators, so the mod carries only those.
 *
 * <p>Stateless after construction: any number of threads can call {@link #run}.
 */
public final class OnnxRuntime {
	private final OnnxModel model;

	public OnnxRuntime(OnnxModel model) { this.model = model; }

	/** Evaluates the graph for one input and returns the graph outputs by name. */
	public Map<String, Tensor> run(Tensor input) {
		var values = new HashMap<>(model.initializers);
		values.put(model.inputs.get(0), input);
		for (var node : model.nodes) {
			Tensor[] in = node.inputs().stream().map(values::get).toArray(Tensor[]::new);
			values.put(node.outputs().get(0), evaluate(node, in));
		}
		values.keySet().retainAll(model.outputs);
		return values;
	}

	private static Tensor evaluate(OnnxModel.Node node, Tensor[] in) {
		return switch (node.op()) {
			// Half precision values are widened when the file is read, so casts between float types do nothing.
			case "Cast" -> in[0];
			case "Conv" -> conv(in[0], in[1], in[2], (int) node.integers("strides")[0], (int) node.integers("pads")[0]);
			case "Relu" -> relu(in[0]);
			case "MaxPool" -> maxPoolHalf(in[0]);
			case "ReduceMean" -> spatialMean(in[0]);
			case "Gemm" -> dense(in[0], in[1], in[2]);
			case "Reshape" -> in[0].withShape(Arrays.stream(in[1].longs()).mapToInt(d -> (int) d).toArray());
			case "Shape" -> shapeOf(in[0], (int) node.integer("start", 0), (int) node.integer("end", in[0].shape().length));
			case "Concat" -> concatLongs(in);
			case "Slice" -> sliceColumns(in[0], (int) in[1].longs()[0], (int) in[2].longs()[0]);
			case "ReduceL2" -> rowNorm(in[0]);
			case "Max" -> atLeast(in[0], in[1].floats()[0]);
			case "Expand" -> expandColumns(in[0], (int) in[1].longs()[1]);
			case "Div" -> divide(in[0], in[1]);
			default -> throw new UnsupportedOperationException("ONNX operator " + node.op());
		};
	}

	/**
	 * Square-kernel convolution, one image. The inner loop adds a scaled input row to an output row, which is
	 * the shape the JIT turns into SIMD code.
	 */
	static Tensor conv(Tensor input, Tensor weight, Tensor bias, int stride, int pad) {
		int inChannels = input.shape()[1], height = input.shape()[2], width = input.shape()[3];
		int outChannels = weight.shape()[0], kernel = weight.shape()[2];
		int outHeight = (height + 2 * pad - kernel) / stride + 1, outWidth = (width + 2 * pad - kernel) / stride + 1;
		float[] x = input.floats(), w = weight.floats(), out = new float[outChannels * outHeight * outWidth];

		for (int o = 0; o < outChannels; o++) {
			int plane = o * outHeight * outWidth;
			Arrays.fill(out, plane, plane + outHeight * outWidth, bias.floats()[o]);
			for (int c = 0; c < inChannels; c++)
				for (int ky = 0; ky < kernel; ky++)
					for (int kx = 0; kx < kernel; kx++) {
						float k = w[((o * inChannels + c) * kernel + ky) * kernel + kx];
						// Output columns whose sample falls inside the image.
						int from = Math.max(0, Math.ceilDiv(pad - kx, stride));
						int to = Math.min(outWidth, Math.floorDiv(width - 1 + pad - kx, stride) + 1);
						for (int row = 0; row < outHeight; row++) {
							int y = row * stride + ky - pad;
							if (y < 0 || y >= height) continue;
							addScaledRow(x, (c * height + y) * width + from * stride + kx - pad, stride, k, out, plane + row * outWidth + from, to - from);
						}
					}
		}
		return Tensor.ofFloats(out, 1, outChannels, outHeight, outWidth);
	}

	private static void addScaledRow(float[] x, int xAt, int stride, float k, float[] out, int outAt, int count) {
		if (stride == 1) for (int i = 0; i < count; i++) out[outAt + i] += k * x[xAt + i];
		else for (int i = 0; i < count; i++) out[outAt + i] += k * x[xAt + i * stride];
	}

	private static Tensor relu(Tensor input) {
		float[] out = input.floats().clone();
		for (int i = 0; i < out.length; i++) out[i] = Math.max(0f, out[i]);
		return Tensor.ofFloats(out, input.shape());
	}

	private static Tensor maxPoolHalf(Tensor input) {
		int channels = input.shape()[1], height = input.shape()[2], width = input.shape()[3];
		int outHeight = height / 2, outWidth = width / 2;
		float[] x = input.floats(), out = new float[channels * outHeight * outWidth];
		int write = 0;
		for (int c = 0; c < channels; c++)
			for (int row = 0; row < outHeight; row++)
				for (int col = 0; col < outWidth; col++) {
					int at = (c * height + row * 2) * width + col * 2;
					out[write++] = Math.max(Math.max(x[at], x[at + 1]), Math.max(x[at + width], x[at + width + 1]));
				}
		return Tensor.ofFloats(out, 1, channels, outHeight, outWidth);
	}

	private static Tensor spatialMean(Tensor input) {
		int channels = input.shape()[1], area = input.shape()[2] * input.shape()[3];
		var out = new float[channels];
		for (int c = 0; c < channels; c++) {
			float sum = 0f;
			for (int i = 0; i < area; i++) sum += input.floats()[c * area + i];
			out[c] = sum / area;
		}
		return Tensor.ofFloats(out, 1, channels, 1, 1);
	}

	private static Tensor dense(Tensor input, Tensor weight, Tensor bias) {
		int outputs = weight.shape()[0], inputs = weight.shape()[1];
		var out = bias.floats().clone();
		for (int o = 0; o < outputs; o++)
			for (int i = 0; i < inputs; i++) out[o] += weight.floats()[o * inputs + i] * input.floats()[i];
		return Tensor.ofFloats(out, 1, outputs);
	}

	private static Tensor shapeOf(Tensor input, int from, int to) {
		long[] dims = Arrays.stream(input.shape(), from, to).asLongStream().toArray();
		return Tensor.ofLongs(dims, dims.length);
	}

	private static Tensor concatLongs(Tensor[] parts) {
		long[] all = Arrays.stream(parts).flatMapToLong(p -> Arrays.stream(p.longs())).toArray();
		return Tensor.ofLongs(all, all.length);
	}

	private static Tensor sliceColumns(Tensor input, int from, int to) {
		return Tensor.ofFloats(Arrays.copyOfRange(input.floats(), from, to), 1, to - from);
	}

	private static Tensor rowNorm(Tensor input) {
		float sum = 0f;
		for (float v : input.floats()) sum += v * v;
		return Tensor.ofFloats(new float[] { (float) Math.sqrt(sum) }, 1, 1);
	}

	private static Tensor atLeast(Tensor input, float floor) {
		return Tensor.ofFloats(new float[] { Math.max(input.floats()[0], floor) }, input.shape());
	}

	private static Tensor expandColumns(Tensor input, int columns) {
		var out = new float[columns];
		Arrays.fill(out, input.floats()[0]);
		return Tensor.ofFloats(out, 1, columns);
	}

	private static Tensor divide(Tensor a, Tensor b) {
		var out = a.floats().clone();
		for (int i = 0; i < out.length; i++) out[i] /= b.floats()[i];
		return Tensor.ofFloats(out, a.shape());
	}

}
