package dev.tamara1001.witchcraft.spell;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What a spell is made of. The colours go from the hottest pixel to the last one before it fades. */
public enum Element {
	FIRE(0xFFF6C2, 0xFFC93C, 0xFF7A1A, 0xC22A12, 0x4A1A1E),
	WATER(0xF2FDFF, 0x9FE3FF, 0x4AA8F0, 0x2A64C8, 0x1C357A),
	WIND(0xFFFFFF, 0xE4F6EE, 0xB5E2D2, 0x7FB9B4, 0x54808C),
	EARTH(0xE8C98E, 0xB98B52, 0x87603A, 0x5C4230, 0x3A2C26),
	CRYSTAL(0xFFFFFF, 0xC4F5FF, 0x7FD0FF, 0x9A86F2, 0x5B46A8),
	LIGHT(0xFFFFFF, 0xFFF7BE, 0xFFE070, 0xF2B24A, 0xB0702E);

	private static final Element[] ALL = values();
	public static final StreamCodec<ByteBuf, Element> STREAM_CODEC = ByteBufCodecs.idMapper(i -> ALL[i], Element::ordinal);

	public final int[] ramp;

	Element(int... ramp) { this.ramp = ramp; }

	public static Element ofSigil(String sigil) {
		return switch (sigil == null ? "" : sigil) {
			case "water" -> WATER;
			case "wind-directs-air", "wind-underfoot", "aeroform" -> WIND;
			case "earth" -> EARTH;
			case "crystal" -> CRYSTAL;
			case "light" -> LIGHT;
			default -> FIRE;
		};
	}

	/** Colour at a point of the particle's life, in hard steps so it reads as pixel art. */
	public int at(float life) { return ramp[Math.clamp((int) (life * ramp.length), 0, ramp.length - 1)]; }
}
