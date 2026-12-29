package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: everything a key or a button of the drawing view and the grimoire can ask for. */
public record ActionPayload(Action action, int canvas, String argument) implements CustomPacketPayload {
	public enum Action {
		/** Float the canvas in hand in front of the player. */
		FLOAT,
		PREVIOUS_PAGE, NEXT_PAGE,
		/** Cast the drawing again without touching it. */
		RECAST,
		/** Show a spell of the grimoire as a guide to trace. The argument is its id, or empty to hide it. */
		GUIDE
	}

	public static final Type<ActionPayload> TYPE = new Type<>(WitchCraft.id("action"));
	public static final StreamCodec<FriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.idMapper(i -> Action.values()[i], Action::ordinal), ActionPayload::action,
		ByteBufCodecs.VAR_INT, ActionPayload::canvas,
		ByteBufCodecs.STRING_UTF8, ActionPayload::argument,
		ActionPayload::new);

	@Override public Type<ActionPayload> type() { return TYPE; }
}
