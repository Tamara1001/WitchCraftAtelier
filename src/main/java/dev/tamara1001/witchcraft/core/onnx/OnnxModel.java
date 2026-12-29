package dev.tamara1001.witchcraft.core.onnx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Reads the subset of the ONNX file format the recognizer uses. ONNX is a protobuf message, and the few
 * fields needed here are simpler to walk by hand than to pull in a protobuf runtime and generated classes.
 */
public final class OnnxModel {
	public record Node(String op, List<String> inputs, List<String> outputs, Map<String, Object> attributes) {
		public long integer(String name, long fallback) {
			return attributes.get(name) instanceof Long value ? value : fallback;
		}

		public long[] integers(String name) { return (long[]) attributes.get(name); }
	}

	private static final int TYPE_FLOAT = 1, TYPE_INT64 = 7, TYPE_FLOAT16 = 10;

	public final List<Node> nodes = new ArrayList<>();
	public final Map<String, Tensor> initializers = new HashMap<>();
	public final List<String> inputs = new ArrayList<>();
	public final List<String> outputs = new ArrayList<>();
	private final Function<String, byte[]> externalData;
	private final Map<String, byte[]> externalFiles = new HashMap<>();

	/** @param externalData loads a weights file stored next to the model, by name */
	public OnnxModel(byte[] file, Function<String, byte[]> externalData) {
		this.externalData = externalData;
		Fields model = new Fields(ByteBuffer.wrap(file));
		while (model.next())
			if (model.field == 7) readGraph(model.message());
	}

	private void readGraph(Fields graph) {
		while (graph.next()) {
			switch (graph.field) {
				case 1 -> nodes.add(readNode(graph.message()));
				case 5 -> readInitializer(graph.message());
				case 11 -> inputs.add(readName(graph.message()));
				case 12 -> outputs.add(readName(graph.message()));
				default -> { }
			}
		}
	}

	private static String readName(Fields value) {
		String name = "";
		while (value.next()) if (value.field == 1) name = value.string();
		return name;
	}

	private Node readNode(Fields node) {
		var in = new ArrayList<String>();
		var out = new ArrayList<String>();
		var attributes = new HashMap<String, Object>();
		String op = "";
		while (node.next()) {
			switch (node.field) {
				case 1 -> in.add(node.string());
				case 2 -> out.add(node.string());
				case 4 -> op = node.string();
				case 5 -> readAttribute(node.message(), attributes);
				default -> { }
			}
		}
		return new Node(op, in, out, attributes);
	}

	private void readAttribute(Fields attribute, Map<String, Object> into) {
		String name = "";
		Object value = null;
		var integers = new ArrayList<Long>();
		while (attribute.next()) {
			switch (attribute.field) {
				case 1 -> name = attribute.string();
				case 2 -> value = Float.intBitsToFloat((int) attribute.number);
				case 3 -> value = attribute.number;
				case 4 -> value = attribute.string();
				case 5 -> value = readTensor(attribute.message()).tensor();
				case 8 -> attribute.repeatedLongs(integers);
				default -> { }
			}
		}
		if (!integers.isEmpty()) value = integers.stream().mapToLong(Long::longValue).toArray();
		into.put(name, value);
	}

	private record Named(String name, Tensor tensor) {}

	private void readInitializer(Fields message) {
		Named named = readTensor(message);
		initializers.put(named.name(), named.tensor());
	}

	private Named readTensor(Fields tensor) {
		var dims = new ArrayList<Long>();
		var longs = new ArrayList<Long>();
		var external = new HashMap<String, String>();
		ByteBuffer raw = null;
		String name = "";
		int type = 0;
		while (tensor.next()) {
			switch (tensor.field) {
				case 1 -> tensor.repeatedLongs(dims);
				case 2 -> type = (int) tensor.number;
				case 7 -> tensor.repeatedLongs(longs);
				case 8 -> name = tensor.string();
				case 9 -> raw = tensor.bytes;
				case 13 -> readEntry(tensor.message(), external);
				default -> { }
			}
		}
		int[] shape = dims.stream().mapToInt(Long::intValue).toArray();
		if (external.containsKey("location")) raw = externalSlice(external);
		if (raw != null) raw = raw.slice().order(ByteOrder.LITTLE_ENDIAN);
		int size = Tensor.sizeOf(shape);

		if (type == TYPE_INT64) {
			var values = new long[size];
			for (int i = 0; i < size; i++) values[i] = raw != null ? raw.getLong(i * 8) : longs.get(i);
			return new Named(name, Tensor.ofLongs(values, shape));
		}
		if (raw == null || type != TYPE_FLOAT && type != TYPE_FLOAT16)
			throw new IllegalArgumentException("Unsupported tensor " + name + " of type " + type);
		var values = new float[size];
		for (int i = 0; i < size; i++)
			values[i] = type == TYPE_FLOAT ? raw.getFloat(i * 4) : Float.float16ToFloat(raw.getShort(i * 2));
		return new Named(name, Tensor.ofFloats(values, shape));
	}

	private static void readEntry(Fields entry, Map<String, String> into) {
		String key = "", value = "";
		while (entry.next()) {
			if (entry.field == 1) key = entry.string();
			else if (entry.field == 2) value = entry.string();
		}
		into.put(key, value);
	}

	private ByteBuffer externalSlice(Map<String, String> entry) {
		byte[] file = externalFiles.computeIfAbsent(entry.get("location"), externalData);
		int offset = Integer.parseInt(entry.getOrDefault("offset", "0"));
		int length = Integer.parseInt(entry.getOrDefault("length", String.valueOf(file.length - offset)));
		return ByteBuffer.wrap(file, offset, length);
	}

	/** Cursor over the fields of one protobuf message. */
	private static final class Fields {
		private final ByteBuffer data;
		int field;
		private int wire;
		long number;
		ByteBuffer bytes;

		Fields(ByteBuffer data) { this.data = data.slice().order(ByteOrder.LITTLE_ENDIAN); }

		boolean next() {
			if (!data.hasRemaining()) return false;
			long tag = varint(data);
			field = (int) (tag >>> 3);
			wire = (int) (tag & 7);
			switch (wire) {
				case 0 -> number = varint(data);
				case 1 -> number = data.getLong();
				case 5 -> number = data.getInt();
				case 2 -> {
					int length = (int) varint(data);
					bytes = data.slice(data.position(), length);
					data.position(data.position() + length);
				}
				default -> throw new IllegalArgumentException("Bad protobuf wire type " + wire);
			}
			return true;
		}

		Fields message() { return new Fields(bytes); }

		String string() { return StandardCharsets.UTF_8.decode(bytes.duplicate()).toString(); }

		/** Repeated integers come either one by one or packed in a single block. */
		void repeatedLongs(List<Long> into) {
			if (wire == 0) into.add(number);
			else for (ByteBuffer packed = bytes.duplicate(); packed.hasRemaining(); ) into.add(varint(packed));
		}

		private static long varint(ByteBuffer from) {
			long value = 0;
			for (int shift = 0; ; shift += 7) {
				byte b = from.get();
				value |= (long) (b & 0x7f) << shift;
				if (b >= 0) return value;
			}
		}
	}
}
