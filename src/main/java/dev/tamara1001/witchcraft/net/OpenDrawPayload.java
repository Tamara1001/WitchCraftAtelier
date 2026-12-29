package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: open the drawing view on this canvas. */
public record OpenDrawPayload(int canvas) implements CustomPacketPayload {
	public static final Type<OpenDrawPayload> TYPE = new Type<>(WitchCraft.id("open_draw"));
	public static final StreamCodec<ByteBuf, OpenDrawPayload> CODEC = ByteBufCodecs.VAR_INT.map(OpenDrawPayload::new, OpenDrawPayload::canvas);

	@Override public Type<OpenDrawPayload> type() { return TYPE; }
}
