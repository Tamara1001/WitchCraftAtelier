package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.Ink;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the drawing after a change. {@code penUp} asks for a reading, which may cast the seal. */
public record InkPayload(int canvas, int page, Ink ink, boolean penUp) implements CustomPacketPayload {
	public static final Type<InkPayload> TYPE = new Type<>(WitchCraft.id("ink"));
	public static final StreamCodec<FriendlyByteBuf, InkPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, InkPayload::canvas,
		ByteBufCodecs.VAR_INT, InkPayload::page,
		Ink.STREAM_CODEC, InkPayload::ink,
		ByteBufCodecs.BOOL, InkPayload::penUp,
		InkPayload::new);

	@Override public Type<InkPayload> type() { return TYPE; }
}
