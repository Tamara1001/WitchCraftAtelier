package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Server to client: what the seal reads as, for whoever is drawing it. */
public record ReadingPayload(int canvas, String status, List<Label> labels, List<String> warnings) implements CustomPacketPayload {
	/** A recognised glyph and where it is, in ink units. */
	public record Label(String glyph, float confidence, float x, float y, float radius) {
		static final StreamCodec<FriendlyByteBuf, Label> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Label::glyph, ByteBufCodecs.FLOAT, Label::confidence,
			ByteBufCodecs.FLOAT, Label::x, ByteBufCodecs.FLOAT, Label::y, ByteBufCodecs.FLOAT, Label::radius, Label::new);
	}

	public static final Type<ReadingPayload> TYPE = new Type<>(WitchCraft.id("reading"));
	public static final StreamCodec<FriendlyByteBuf, ReadingPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, ReadingPayload::canvas,
		ByteBufCodecs.STRING_UTF8, ReadingPayload::status,
		Label.CODEC.apply(ByteBufCodecs.list(64)), ReadingPayload::labels,
		ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(16)), ReadingPayload::warnings,
		ReadingPayload::new);

	@Override public Type<ReadingPayload> type() { return TYPE; }
}
