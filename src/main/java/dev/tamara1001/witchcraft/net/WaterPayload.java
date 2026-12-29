package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: cells of spell water whose level changed. Level 0 means it is gone. */
public record WaterPayload(long[] cells, byte[] levels) implements CustomPacketPayload {
	public static final Type<WaterPayload> TYPE = new Type<>(WitchCraft.id("water"));
	public static final StreamCodec<FriendlyByteBuf, WaterPayload> CODEC = StreamCodec.of((out, p) -> {
		out.writeLongArray(p.cells);
		out.writeByteArray(p.levels);
	}, in -> new WaterPayload(in.readLongArray(), in.readByteArray()));

	@Override public Type<WaterPayload> type() { return TYPE; }

	public static final class Builder {
		private final LongArrayList cells = new LongArrayList();
		private final ByteArrayList levels = new ByteArrayList();
		private WaterPayload built;

		public void add(long cell, int level) {
			cells.add(cell);
			levels.add((byte) level);
		}

		public boolean isEmpty() { return cells.isEmpty(); }

		public WaterPayload build() { return built == null ? built = new WaterPayload(cells.toLongArray(), levels.toByteArray()) : built; }
	}
}
