package dev.tamara1001.witchcraft.canvas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.math.Mathf;
import dev.tamara1001.witchcraft.core.math.Vec2;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** One immutable pen stroke. Each point is packed in an int: 16 bits per axis over the 0..1 canvas square. */
public record InkStroke(int pen, int color, int[] points) {
	public static final Codec<InkStroke> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("pen").forGetter(InkStroke::pen),
		Codec.INT.fieldOf("color").forGetter(InkStroke::color),
		Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream).fieldOf("points").forGetter(InkStroke::points)
	).apply(i, InkStroke::new));

	public static int pack(Vec2 p) {
		return Math.round(Mathf.clamp01(p.x()) * 65535f) << 16 | Math.round(Mathf.clamp01(p.y()) * 65535f);
	}

	public static Vec2 unpack(int p) { return new Vec2((p >>> 16) / 65535f, (p & 0xffff) / 65535f); }

	public static InkStroke of(Pen pen, int color, List<Vec2> points) {
		return new InkStroke(pen.ordinal(), color, points.stream().mapToInt(InkStroke::pack).toArray());
	}

	public Vec2 point(int i) { return unpack(points[i]); }

	public Stroke toStroke() {
		var list = new ArrayList<Vec2>(points.length);
		for (int p : points) list.add(unpack(p));
		return new Stroke(list);
	}

	/** Whether the stroke passes within {@code radius} of a point. */
	public boolean touches(Vec2 at, float radius) {
		for (int i = 0; i < points.length; i++) {
			Vec2 a = point(i), b = point(Math.min(i + 1, points.length - 1));
			Vec2 ab = b.minus(a);
			float t = ab.sqrMagnitude() < 1e-9f ? 0f : Mathf.clamp01(at.minus(a).dot(ab) / ab.sqrMagnitude());
			if (Vec2.distance(a.plus(ab.times(t)), at) <= radius) return true;
		}
		return false;
	}

	void write(FriendlyByteBuf out) {
		out.writeByte(pen);
		out.writeInt(color);
		out.writeVarInt(points.length);
		for (int p : points) out.writeInt(p);
	}

	static InkStroke read(FriendlyByteBuf in) {
		int pen = in.readByte(), color = in.readInt(), count = in.readVarInt();
		if (count < 0 || count > Ink.MAX_POINTS) throw new IllegalArgumentException("Stroke too long: " + count);
		int[] points = new int[count];
		for (int i = 0; i < count; i++) points[i] = in.readInt();
		return new InkStroke(pen, color, points);
	}

	@Override public boolean equals(Object o) {
		return o instanceof InkStroke s && pen == s.pen && color == s.color && Arrays.equals(points, s.points);
	}
	@Override public int hashCode() { return 31 * (31 * pen + color) + Arrays.hashCode(points); }
}
