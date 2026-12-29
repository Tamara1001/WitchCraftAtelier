package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: every spell in progress ends now. */
public record ClearPayload() implements CustomPacketPayload {
	public static final ClearPayload INSTANCE = new ClearPayload();
	public static final Type<ClearPayload> TYPE = new Type<>(WitchCraft.id("clear"));
	public static final StreamCodec<FriendlyByteBuf, ClearPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override public Type<ClearPayload> type() { return TYPE; }
}
