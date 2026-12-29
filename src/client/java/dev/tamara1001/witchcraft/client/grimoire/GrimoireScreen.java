package dev.tamara1001.witchcraft.client.grimoire;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.client.WitchCraftClient;
import dev.tamara1001.witchcraft.client.draw.DrawScreen;
import dev.tamara1001.witchcraft.net.ActionPayload;
import dev.tamara1001.witchcraft.seal.SpellBook;
import dev.tamara1001.witchcraft.spell.Element;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** The grimoire: every recipe and glyph, and the guide to trace them on a canvas. */
public class GrimoireScreen extends Screen {
	private static final Identifier BOOK = WitchCraft.id("textures/gui/grimoire.png");
	private static final int WIDTH = 340, HEIGHT = 210, PAGE = 140, LEFT = 20, RIGHT = 180, TOP = 18;
	private static final int INK = 0xFF3A2A33, SOFT = 0xFF7A6250, ACCENT = 0xFF8C3B2E;
	private static final List<String> SIGILS = List.of("fire", "water", "wind-directs-air", "earth", "light", "crystal", "aeroform", "wind-underfoot");
	private static final List<String> SIGNS = List.of("column", "dispersion", "levitation", "pull", "convergence", "weave", "crush", "orb", "region", "float",
		"collection", "gather", "billowing", "repetition", "focus", "empower", "entwine", "cool");

	private enum Chapter { SPELLS, GLYPHS, MAGIC }

	// The book opens where it was left.
	private static Chapter chapter = Chapter.SPELLS;
	private static int spell, glyph, sheet;

	private final CanvasEntity canvas;
	private final List<SpellBook.Recipe> spells = List.copyOf(SpellBook.all());
	private final List<String> glyphs;
	private int x, y;

	/** {@code canvas} is the one that will show the guides, or null. */
	public GrimoireScreen(CanvasEntity canvas) {
		super(Component.translatable("grimoire.witchcraft.title"));
		this.canvas = canvas;
		glyphs = new java.util.ArrayList<>(SIGILS);
		glyphs.addAll(SIGNS);
	}

	@Override
	protected void init() {
		x = (width - WIDTH) / 2;
		y = (height - HEIGHT) / 2 + 4;
	}

	@Override public boolean isPauseScreen() { return false; }

	@Override
	public void onClose() {
		if (canvas != null && !canvas.isRemoved()) minecraft.gui.setScreen(new DrawScreen(canvas));
		else super.onClose();
	}

	// ---------------------------------------------------------------- pages

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		g.blit(RenderPipelines.GUI_TEXTURED, BOOK, x, y, 0, 0, WIDTH, HEIGHT, 512, 256);
		for (Chapter c : Chapter.values()) {
			int tx = tabX(c), up = c == chapter ? 3 : 0;
			g.fill(tx, y - 13 - up, tx + 62, y + 3, 0xFF4A2B22);
			g.fill(tx + 1, y - 12 - up, tx + 61, y + 3, c == chapter ? 0xFFEBDDBD : 0xFFB99B6C);
			g.text(font, title(c), tx + 31 - font.width(title(c)) / 2, y - 8 - up, c == chapter ? ACCENT : INK, false);
		}
		switch (chapter) {
			case SPELLS -> spells(g, mouseX, mouseY);
			case GLYPHS -> glyphs(g, mouseX, mouseY);
			case MAGIC -> magic(g);
		}
	}

	private void spells(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int first = sheet * ROWS;
		for (int i = first; i < Math.min(spells.size(), first + ROWS); i++) {
			var recipe = spells.get(i);
			int ry = y + TOP + (i - first) * ROW;
			boolean hover = inside(mouseX, mouseY, x + LEFT, ry, PAGE, ROW);
			if (i == spell || hover) g.fill(x + LEFT - 2, ry, x + LEFT + PAGE, ry + ROW - 1, i == spell ? 0x50C98A3C : 0x25C98A3C);
			g.fill(x + LEFT, ry + 4, x + LEFT + 5, ry + 9, 0xFF000000 | Element.ofSigil(recipe.sigil()).ramp[2]);
			g.text(font, name(recipe), x + LEFT + 9, ry + 3, i == spell ? ACCENT : INK, false);
			String stars = "✦".repeat(recipe.difficulty());
			g.text(font, stars, x + LEFT + PAGE - font.width(stars) - 2, ry + 3, 0xFFC98A3C, false);
		}
		pager(g, (spells.size() + ROWS - 1) / ROWS);

		var recipe = spells.get(spell);
		String key = "spell.witchcraft." + recipe.id();
		g.text(font, name(recipe), x + RIGHT + (PAGE - font.width(name(recipe))) / 2, y + TOP, ACCENT, false);
		SealPictures.spell(g, recipe, x + RIGHT + (PAGE - 88) / 2, y + TOP + 10, 88, 0x3A2A33);
		small(g, Component.translatable(key + ".description"), x + RIGHT, y + TOP + 100, INK);
		small(g, Component.translatable(key + ".how_to"), x + RIGHT, y + TOP + 126, SOFT);
		boolean traced = canvas != null && canvas.guide().equals(recipe.id()), hover = onTrace(mouseX, mouseY);
		var label = Component.translatable(canvas == null ? "grimoire.witchcraft.need_canvas" : traced ? "grimoire.witchcraft.untrace" : "grimoire.witchcraft.trace");
		if (canvas != null) g.fill(x + RIGHT + 30, y + HEIGHT - 31, x + RIGHT + PAGE - 30, y + HEIGHT - 17, hover ? 0xFFA84B38 : ACCENT);
		g.text(font, label, x + RIGHT + (PAGE - font.width(label)) / 2, y + HEIGHT - 28, canvas == null ? SOFT : 0xFFFFF1D0, false);
	}

	private void glyphs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		g.text(font, Component.translatable("grimoire.witchcraft.sigils"), x + LEFT, y + TOP, ACCENT, false);
		g.text(font, Component.translatable("grimoire.witchcraft.signs"), x + LEFT, y + TOP + 66, ACCENT, false);
		for (int i = 0; i < glyphs.size(); i++) {
			int gx = glyphX(i), gy = glyphY(i);
			if (i == glyph || inside(mouseX, mouseY, gx, gy, CELL, CELL)) g.fill(gx, gy, gx + CELL - 1, gy + CELL - 1, i == glyph ? 0x50C98A3C : 0x25C98A3C);
			SealPictures.glyph(g, glyphs.get(i), gx + 1, gy + 1, CELL - 3, 0x3A2A33);
		}
		String key = "glyph.witchcraft." + glyphs.get(glyph);
		var name = Component.translatable(key);
		g.text(font, name, x + RIGHT + (PAGE - font.width(name)) / 2, y + TOP, ACCENT, false);
		SealPictures.glyph(g, glyphs.get(glyph), x + RIGHT + (PAGE - 66) / 2, y + TOP + 12, 66, 0x3A2A33);
		int used = small(g, Component.translatable(key + ".description"), x + RIGHT, y + TOP + 82, INK);
		if (net.minecraft.locale.Language.getInstance().has(key + ".how_to")) small(g, Component.translatable(key + ".how_to"), x + RIGHT, y + TOP + 86 + used, SOFT);
	}

	private void magic(GuiGraphicsExtractor g) {
		for (int i = 1; i <= 4; i++) {
			int px = i < 3 ? x + LEFT : x + RIGHT, py = y + TOP + (i % 2 == 1 ? 0 : 90);
			g.textWithWordWrap(font, Component.translatable("grimoire.witchcraft.magic." + i), px, py, PAGE, INK, false);
		}
		SealPictures.spell(g, SpellBook.get("gust"), x + RIGHT + 45, y + TOP + 132, 50, 0x3A2A33);
	}

	/** Text at three quarters of its size. Returns the height it took. */
	private int small(GuiGraphicsExtractor g, Component text, int tx, int ty, int color) {
		g.pose().pushMatrix();
		g.pose().translate(tx, ty);
		g.pose().scale(0.75f, 0.75f);
		int wide = (int) (PAGE / 0.75f), lines = font.split(text, wide).size();
		g.textWithWordWrap(font, text, 0, 0, wide, color, false);
		g.pose().popMatrix();
		return (int) (lines * 9 * 0.75f);
	}

	private void pager(GuiGraphicsExtractor g, int sheets) {
		var text = "‹  " + (sheet + 1) + "/" + sheets + "  ›";
		g.text(font, text, x + LEFT + (PAGE - font.width(text)) / 2, y + HEIGHT - 28, SOFT, false);
	}

	// ---------------------------------------------------------------- layout and input

	private static final int ROW = 13, ROWS = 11, CELL = 23;

	private static Component title(Chapter c) { return Component.translatable("grimoire.witchcraft." + c.name().toLowerCase(java.util.Locale.ROOT)); }
	private static Component name(SpellBook.Recipe recipe) { return Component.translatable("spell.witchcraft." + recipe.id()); }
	private int tabX(Chapter c) { return x + 24 + c.ordinal() * 66; }
	private int glyphX(int i) { return x + LEFT + (i < SIGILS.size() ? i : i - SIGILS.size()) % 6 * CELL; }
	private int glyphY(int i) { return y + TOP + 11 + (i < SIGILS.size() ? i / 6 * CELL : 66 + (i - SIGILS.size()) / 6 * CELL); }
	private boolean onTrace(double mx, double my) { return canvas != null && inside(mx, my, x + RIGHT + 30, y + HEIGHT - 31, PAGE - 60, 14); }
	private static boolean inside(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

	private void flip() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f)); }

	private void turn(int by) {
		if (chapter == Chapter.GLYPHS) glyph = Math.floorMod(glyph + by, glyphs.size());
		else if (chapter == Chapter.SPELLS) sheet = Math.floorMod(sheet + by, (spells.size() + ROWS - 1) / ROWS);
		flip();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		for (Chapter c : Chapter.values())
			if (inside(mx, my, tabX(c), y - 16, 62, 19)) {
				chapter = c;
				flip();
				return true;
			}
		if (chapter == Chapter.SPELLS) {
			int row = (int) Math.floor((my - y - TOP) / ROW), i = sheet * ROWS + row;
			if (inside(mx, my, x + LEFT, y + TOP, PAGE, ROW * ROWS) && i < spells.size()) {
				spell = i;
				flip();
			} else if (inside(mx, my, x + LEFT, y + HEIGHT - 32, PAGE, 16)) turn(mx < x + LEFT + PAGE / 2.0 ? -1 : 1);
			else if (onTrace(mx, my)) {
				String id = spells.get(spell).id();
				ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.GUIDE, canvas.getId(), canvas.guide().equals(id) ? "" : id));
				onClose();
			}
		} else if (chapter == Chapter.GLYPHS)
			for (int i = 0; i < glyphs.size(); i++)
				if (inside(mx, my, glyphX(i), glyphY(i), CELL, CELL)) {
					glyph = i;
					flip();
				}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (scrollY != 0) turn(scrollY > 0 ? -1 : 1);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_Z || event.key() == InputConstants.KEY_LEFT) turn(-1);
		else if (event.key() == InputConstants.KEY_X || event.key() == InputConstants.KEY_RIGHT) turn(1);
		else if (WitchCraftClient.GRIMOIRE.matches(event) || event.key() == InputConstants.KEY_ESCAPE) onClose();
		return true;
	}
}
