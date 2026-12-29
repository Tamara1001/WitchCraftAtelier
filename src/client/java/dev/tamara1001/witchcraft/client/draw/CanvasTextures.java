package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasInk;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.client.grimoire.SpellGuides;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** One pair of textures per canvas: the paper with its ink, and a mask of the ink that the glow shader reads. */
public final class CanvasTextures {
	private static final int GUIDE_COLOR = 0xFFC9A675;
	private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
	private static final Map<CanvasStyle, NativeImage> PAPER = new EnumMap<>(CanvasStyle.class);

	private CanvasTextures() {}

	public static final class Entry {
		public final Identifier sheet, mask;
		private final DynamicTexture sheetTexture, maskTexture;
		private final CanvasStyle style;
		private Ink ink;
		private String guide;

		private Entry(int id, CanvasStyle style) {
			this.style = style;
			String name = id < 0 ? "hand" + -id : "" + id;
			sheet = WitchCraft.id("canvas/" + name);
			mask = WitchCraft.id("canvas_mask/" + name);
			sheetTexture = new DynamicTexture(sheet.toString(), style.pixelWidth(), style.pixelHeight(), false);
			maskTexture = new DynamicTexture(mask.toString(), style.pixelWidth(), style.pixelHeight(), true);
			var manager = Minecraft.getInstance().getTextureManager();
			manager.register(sheet, sheetTexture);
			manager.register(mask, maskTexture);
		}

		private void update(Ink ink, String guide) {
			if (ink == this.ink && guide.equals(this.guide)) return;
			this.ink = ink;
			this.guide = guide;
			NativeImage page = sheetTexture.getPixels(), glow = maskTexture.getPixels();
			page.copyFrom(paper(style));
			glow.fillRect(0, 0, glow.getWidth(), glow.getHeight(), 0);
			Ink trace = SpellGuides.guide(guide, style);
			if (trace != null) InkPainter.dots(page, style, trace, GUIDE_COLOR);
			InkPainter.paint(page, style, ink);
			for (var stroke : ink.strokes()) InkPainter.trace(style, stroke, (x, y) -> glow.setPixel(x, y, -1));
			sheetTexture.upload();
			maskTexture.upload();
		}
	}

	public static Entry of(CanvasEntity canvas) { return entry(canvas.getId(), canvas.style(), DrawFocus.inkOf(canvas), canvas.guide()); }

	/** The sheet in one of the player's hands. Entities never have negative ids, so hands use those. */
	public static Entry ofItem(ItemStack stack, boolean mainHand) {
		return entry(mainHand ? -1 : -2, ((CanvasItem) stack.getItem()).style,
			stack.getOrDefault(ModContent.CANVAS_INK, CanvasInk.BLANK).current(), stack.getOrDefault(ModContent.GUIDE, ""));
	}

	private static Entry entry(int id, CanvasStyle style, Ink ink, String guide) {
		Entry entry = ENTRIES.get(id);
		if (entry == null || entry.style != style) {
			release(id);
			ENTRIES.put(id, entry = new Entry(id, style));
		}
		entry.update(ink, guide);
		return entry;
	}

	public static void release(int id) {
		Entry entry = ENTRIES.remove(id);
		if (entry == null) return;
		var manager = Minecraft.getInstance().getTextureManager();
		manager.release(entry.sheet);
		manager.release(entry.mask);
	}

	/** The blank paper comes from a regular texture, so resource packs can change it. */
	private static NativeImage paper(CanvasStyle style) {
		return PAPER.computeIfAbsent(style, s -> {
			var image = new NativeImage(s.pixelWidth(), s.pixelHeight(), false);
			image.fillRect(0, 0, image.getWidth(), image.getHeight(), 0xFFEBDDBD);
			var location = WitchCraft.id("textures/canvas/" + s.id + ".png");
			try (var in = Minecraft.getInstance().getResourceManager().open(location); NativeImage source = NativeImage.read(in)) {
				for (int y = 0; y < image.getHeight(); y++)
					for (int x = 0; x < image.getWidth(); x++)
						image.setPixel(x, y, source.getPixel(x * source.getWidth() / image.getWidth(), y * source.getHeight() / image.getHeight()));
			} catch (IOException e) {
				WitchCraft.LOGGER.warn("Missing paper texture {}", location);
			}
			return image;
		});
	}
}
