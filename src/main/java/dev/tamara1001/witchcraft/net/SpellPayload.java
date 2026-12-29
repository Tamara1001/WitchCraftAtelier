package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.spell.Spell;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a spell started. It carries its seed, so every client (and a replay) draws the same effect
 * without any other packet.
 */
public record SpellPayload(Spell spell) implements CustomPacketPayload {
	public static final Type<SpellPayload> TYPE = new Type<>(WitchCraft.id("spell"));
	public static final StreamCodec<FriendlyByteBuf, SpellPayload> CODEC = StreamCodec.ofMember((p, out) -> p.spell.write(out), in -> new SpellPayload(Spell.read(in)));

	@Override public Type<SpellPayload> type() { return TYPE; }
}
