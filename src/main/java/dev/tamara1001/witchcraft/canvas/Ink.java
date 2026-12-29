package dev.tamara1001.witchcraft.canvas;

import com.mojang.serialization.Codec;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/** Everything drawn on one page. Immutable, so it can be read from another thread while the player keeps drawing. */
public record Ink(List<InkStroke> strokes) {
	public static final int MAX_POINTS = 7000, MAX_STROKES = 240;
	public static final Ink EMPTY = new Ink(List.of());
	public static final Codec<Ink> CODEC = InkStroke.CODEC.listOf().xmap(Ink::new, Ink::strokes);
	public static final StreamCodec<FriendlyByteBuf, Ink> STREAM_CODEC = StreamCodec.ofMember(Ink::write, Ink::read);

	public Ink { strokes = List.copyOf(strokes); }

	public static Ink of(DrawingSession session, Pen pen, int color) {
		var list = new ArrayList<InkStroke>();
		for (Stroke s : session.strokes) list.add(InkStroke.of(pen, color, s.points));
		return new Ink(list);
	}

	public boolean isEmpty() { return strokes.isEmpty(); }

	public int pointCount() { return strokes.stream().mapToInt(s -> s.points().length).sum(); }

	/** The server only accepts drawings of a sane size. */
	public boolean fits() { return strokes.size() <= MAX_STROKES && pointCount() <= MAX_POINTS; }

	public Ink with(InkStroke stroke) {
		var list = new ArrayList<>(strokes);
		list.add(stroke);
		return new Ink(list);
	}

	public Ink without(int index) {
		var list = new ArrayList<>(strokes);
		list.remove(index);
		return new Ink(list);
	}

	public DrawingSession toSession() {
		var session = new DrawingSession();
		for (InkStroke s : strokes) session.addStroke(s.toStroke());
		return session;
	}

	private void write(FriendlyByteBuf out) {
		out.writeVarInt(strokes.size());
		for (InkStroke s : strokes) s.write(out);
	}

	private static Ink read(FriendlyByteBuf in) {
		int count = in.readVarInt();
		if (count < 0 || count > MAX_STROKES) throw new IllegalArgumentException("Too many strokes: " + count);
		var list = new ArrayList<InkStroke>(count);
		for (int i = 0; i < count; i++) list.add(InkStroke.read(in));
		return new Ink(list);
	}
}
