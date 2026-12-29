package dev.tamara1001.witchcraft.canvas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/** All the pages of a canvas and the one that is open. This is what a canvas item keeps when you pick it up. */
public record CanvasInk(List<Ink> pages, int page) {
	public static final CanvasInk BLANK = new CanvasInk(List.of(), 0);
	public static final Codec<CanvasInk> CODEC = RecordCodecBuilder.create(i -> i.group(
		Ink.CODEC.listOf().fieldOf("pages").forGetter(CanvasInk::pages),
		Codec.INT.fieldOf("page").forGetter(CanvasInk::page)
	).apply(i, CanvasInk::new));
	public static final StreamCodec<FriendlyByteBuf, CanvasInk> STREAM_CODEC = StreamCodec.composite(
		Ink.STREAM_CODEC.apply(ByteBufCodecs.list(16)), CanvasInk::pages,
		ByteBufCodecs.VAR_INT, CanvasInk::page,
		CanvasInk::new);

	public CanvasInk { pages = List.copyOf(pages); }

	public Ink current() { return page >= 0 && page < pages.size() ? pages.get(page) : Ink.EMPTY; }

	public boolean isBlank() { return pages.stream().allMatch(Ink::isEmpty); }

	public CanvasInk withCurrent(Ink ink) {
		var list = new ArrayList<>(pages);
		while (list.size() <= page) list.add(Ink.EMPTY);
		list.set(page, ink);
		return new CanvasInk(list, page);
	}

	public CanvasInk turn(int to) { return new CanvasInk(pages, to); }
}
