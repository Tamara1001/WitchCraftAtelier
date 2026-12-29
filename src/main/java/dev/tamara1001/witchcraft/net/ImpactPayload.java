package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.spell.Element;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to client: something hit hard here. Drives the shockwave, the jumping ground and the camera shake. */
public record ImpactPayload(Element element, Vec3 at, float power) implements CustomPacketPayload {
	public static final Type<ImpactPayload> TYPE = new Type<>(WitchCraft.id("impact"));
	public static final StreamCodec<FriendlyByteBuf, ImpactPayload> CODEC = StreamCodec.composite(
		Element.STREAM_CODEC, ImpactPayload::element, Vec3.STREAM_CODEC, ImpactPayload::at, ByteBufCodecs.FLOAT, ImpactPayload::power, ImpactPayload::new);

	@Override public Type<ImpactPayload> type() { return TYPE; }
}
