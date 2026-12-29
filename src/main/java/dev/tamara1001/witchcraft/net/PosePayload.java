package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.core.Rotations;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Client to server: the player moved, turned or flipped the canvas they are drawing on. */
public record PosePayload(int canvas, Vec3 at, Rotations rotation, boolean flipped) implements CustomPacketPayload {
	public static final Type<PosePayload> TYPE = new Type<>(WitchCraft.id("pose"));
	public static final StreamCodec<FriendlyByteBuf, PosePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, PosePayload::canvas,
		Vec3.STREAM_CODEC, PosePayload::at,
		Rotations.STREAM_CODEC, PosePayload::rotation,
		ByteBufCodecs.BOOL, PosePayload::flipped,
		PosePayload::new);

	@Override public Type<PosePayload> type() { return TYPE; }
}
