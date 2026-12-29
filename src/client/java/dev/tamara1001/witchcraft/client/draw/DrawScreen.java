package dev.tamara1001.witchcraft.client.draw;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.canvas.InkStroke;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.canvas.PenItem;
import dev.tamara1001.witchcraft.client.WitchCraftClient;
import dev.tamara1001.witchcraft.client.grimoire.GrimoireScreen;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.net.ActionPayload;
import dev.tamara1001.witchcraft.net.InkPayload;
import dev.tamara1001.witchcraft.net.PosePayload;
import dev.tamara1001.witchcraft.net.ReadingPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Rotations;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** The drawing view: the mouse is the pen, and the world keeps running behind the paper. */
public class DrawScreen extends Screen {
	private static final Identifier TOOLS = WitchCraft.id("textures/gui/tools.png");
	private static final int[] INKS = {0x2B2233, 0x7A2E2A, 0x2C4A86, 0x2F6B45, 0x8A5A1E, 0x6B3C8C};
	private static final int SLOT = 20;

	/** Buttons of the tool bar, in the order of the icons of the texture. The first ones are the pens. */
	private enum Tool { FINE, MEDIUM, BROAD, CHISEL, POSTER, ERASER, UNDO, CLOTH, FLIP, RECAST, GRIMOIRE, DONE }

	// The chosen pen and ink stay between canvases.
	private static Tool tool = Tool.MEDIUM;
	private static int color = INKS[0];

	private final CanvasEntity canvas;
	private final List<Vec2> points = new ArrayList<>();
	private Ink beforeStroke = Ink.EMPTY;
	private boolean drawing, turning, poseChanged;
	private double turnStart;
	private float rollStart;
	private int page, closeIn = -1, scratch, holdE;
	private ReadingPayload reading;

	public DrawScreen(CanvasEntity canvas) {
		super(Component.translatable("screen.witchcraft.draw"));
		this.canvas = canvas;
		page = canvas.page();
		DrawFocus.open(canvas);
		Pen pen = PenItem.held(Minecraft.getInstance().player);
		if (pen != null) tool = Tool.values()[pen.ordinal()];
	}

	public CanvasEntity canvas() { return canvas; }

	public void show(ReadingPayload payload) { if (payload.canvas() == canvas.getId()) reading = payload; }

	/** The seal was cast: leave the paper on screen for a moment and give the camera back. */
	public void onCast(int id) { if (id == canvas.getId()) closeIn = 9; }

	@Override public boolean isPauseScreen() { return false; }
	@Override public boolean isInGameUi() { return true; }
	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {}
	@Override
	public void removed() {
		DrawFocus.close();
		cursor(true);
	}

	@Override
	public void onClose() {
		if (canvas.held()) action(ActionPayload.Action.CLOSE);
		super.onClose();
	}

	/** Over the paper the pen is the cursor. */
	private void cursor(boolean visible) {
		GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, visible ? GLFW.GLFW_CURSOR_NORMAL : GLFW.GLFW_CURSOR_HIDDEN);
	}

	@Override
	public void tick() {
		if (canvas.isRemoved() || closeIn > 0 && --closeIn == 0) {
			onClose();
			return;
		}
		if (canvas.page() != page) {
			page = canvas.page();
			reading = null;
			DrawFocus.setInk(canvas.ink());
		}
		if (poseChanged) {
			poseChanged = false;
			ClientPlayNetworking.send(new PosePayload(canvas.getId(), canvas.position(), canvas.rotations(), canvas.flipped()));
		}
		if (scratch > 0) scratch--;
		if (holdE > 0 && ++holdE >= FloatKey.TICKS) {
			holdE = -1;
			ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.FLOAT, canvas.getId(), ""));
			minecraft.player.sendOverlayMessage(Component.translatable("message.witchcraft.floating"));
		}
	}

	// ---------------------------------------------------------------- ink

	private Ink ink() { return DrawFocus.inkOf(canvas); }

	private void commit(Ink ink, boolean penUp) {
		if (!ink.fits()) {
			minecraft.player.sendOverlayMessage(Component.translatable("message.witchcraft.page_full"));
			DrawFocus.setInk(beforeStroke);
			return;
		}
		DrawFocus.setInk(ink);
		ClientPlayNetworking.send(new InkPayload(canvas.getId(), page, ink, penUp));
	}

	private boolean onPaper(Vec2 p) {
		return p != null && p.x() >= 0 && p.y() >= 0 && p.x() <= canvas.style().unitWidth() && p.y() <= canvas.style().unitHeight();
	}

	private void penTo(double x, double y) {
		Vec2 p = DrawFocus.pick(x, y);
		if (!onPaper(p)) return;
		if (tool == Tool.ERASER) {
			erase(p);
			return;
		}
		float texel = 1f / (canvas.style().side() * dev.tamara1001.witchcraft.canvas.CanvasStyle.PIXELS_PER_BLOCK);
		if (!points.isEmpty() && Vec2.distance(points.getLast(), p) < texel * 0.8f) return;
		points.add(p);
		DrawFocus.setInk(beforeStroke.with(InkStroke.of(Pen.byOrdinal(tool.ordinal()), color, points)));
		if (scratch == 0) {
			scratch = 5;
			sound(SoundEvents.BRUSH_GENERIC, 1.5f + (float) Math.random() * 0.3f, 0.25f);
		}
	}

	private void erase(Vec2 at) {
		Ink ink = ink();
		for (int i = ink.strokes().size() - 1; i >= 0; i--)
			if (ink.strokes().get(i).touches(at, 0.015f)) {
				DrawFocus.setInk(ink.without(i));
				sound(SoundEvents.BRUSH_GENERIC, 0.8f, 0.4f);
				return;
			}
	}

	private void penUp() {
		drawing = false;
		if (tool != Tool.ERASER && points.size() == 1) points.add(points.getFirst().plus(new Vec2(0.002f, 0)));
		if (tool != Tool.ERASER && !points.isEmpty())
			commit(beforeStroke.with(InkStroke.of(Pen.byOrdinal(tool.ordinal()), color, points)), true);
		else if (ink() != beforeStroke) commit(ink(), false);
		points.clear();
	}

	private void sound(net.minecraft.sounds.SoundEvent event, float pitch, float volume) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}

	// ---------------------------------------------------------------- tools

	private void use(Tool chosen) {
		sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.2f);
		beforeStroke = ink();
		switch (chosen) {
			case UNDO -> { if (!ink().isEmpty()) commit(ink().without(ink().strokes().size() - 1), false); }
			case CLOTH -> commit(Ink.EMPTY, false);
			case FLIP -> {
				pose(canvas.rotations(), !canvas.flipped());
				sound(SoundEvents.BOOK_PAGE_TURN, canvas.flipped() ? 0.8f : 1.1f, 1f);
			}
			case RECAST -> action(ActionPayload.Action.RECAST);
			case GRIMOIRE -> minecraft.gui.setScreen(new GrimoireScreen(canvas));
			case DONE -> onClose();
			case ERASER -> tool = chosen;
			default -> {
				Pen pen = Pen.byOrdinal(chosen.ordinal());
				if (!owns(chosen)) {
					minecraft.player.sendOverlayMessage(Component.translatable("message.witchcraft.missing_pen"));
					return;
				}
				tool = chosen;
				ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.PEN, canvas.getId(), pen.id));
			}
		}
	}

	/** Tools that are not pens are always at hand. */
	private boolean owns(Tool t) { return t.ordinal() >= Pen.values().length || PenItem.owns(minecraft.player, Pen.byOrdinal(t.ordinal())); }

	private void action(ActionPayload.Action action) { ClientPlayNetworking.send(new ActionPayload(action, canvas.getId(), "")); }

	private void pose(Rotations rotation, boolean flipped) {
		canvas.pose(canvas.position(), Mth.clamp(rotation.x(), -90, 90), rotation.y(), rotation.z(), flipped);
		poseChanged = true;
	}

	private void turn(float pitch, float yaw, float roll) {
		Rotations r = canvas.rotations();
		pose(new Rotations(r.x() + pitch, r.y() + yaw, r.z() + roll), canvas.flipped());
	}

	// ---------------------------------------------------------------- input

	private double mouseAngle(double x, double y) { return Math.toDegrees(Math.atan2(y - height / 2.0, x - width / 2.0)); }

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			Tool hit = toolAt(event.x(), event.y());
			int ink = inkAt(event.x(), event.y()), tab = hit != null || ink >= 0 ? -1 : NotebookModel.tabAt(canvas.style(), DrawFocus.pick(event.x(), event.y()));
			if (hit != null) use(hit);
			else if (ink >= 0) color = INKS[ink];
			else if (tab >= 0) open(tab);
			else {
				drawing = true;
				points.clear();
				beforeStroke = ink();
				penTo(event.x(), event.y());
			}
		} else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			turning = true;
			turnStart = mouseAngle(event.x(), event.y());
			rollStart = canvas.rotations().z();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drawing) penTo(event.x(), event.y());
		else if (turning) {
			Rotations r = canvas.rotations();
			pose(new Rotations(r.x(), r.y(), (float) (rollStart + mouseAngle(event.x(), event.y()) - turnStart)), canvas.flipped());
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && drawing) penUp();
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) turning = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (minecraft.hasShiftDown()) turn((float) scrollY * -5 + (float) scrollX * -5, 0, 0);
		else if (minecraft.hasControlDown()) turn(0, (float) scrollY * 5, 0);
		else DrawFocus.zoom((float) scrollY * -0.1f);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		switch (event.key()) {
			case InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5, InputConstants.KEY_6,
				InputConstants.KEY_7, InputConstants.KEY_8 -> number(event.key() - InputConstants.KEY_1, event.hasShiftDown());
			case InputConstants.KEY_E -> {
				if (!canvas.held()) use(Tool.ERASER);
				else if (holdE == 0) holdE = 1;
			}
			case InputConstants.KEY_Z -> use(Tool.UNDO);
			case InputConstants.KEY_DELETE, InputConstants.KEY_BACKSPACE -> use(Tool.CLOTH);
			case InputConstants.KEY_F -> use(Tool.FLIP);
			case InputConstants.KEY_R -> use(Tool.RECAST);
			case InputConstants.KEY_B -> use(Tool.GRIMOIRE);
			case InputConstants.KEY_PAGEUP, InputConstants.KEY_LEFT -> { if (!drawing) action(ActionPayload.Action.PREVIOUS_PAGE); }
			case InputConstants.KEY_PAGEDOWN, InputConstants.KEY_RIGHT -> { if (!drawing) action(ActionPayload.Action.NEXT_PAGE); }
			case InputConstants.KEY_W -> turn(-5, 0, 0);
			case InputConstants.KEY_S -> turn(5, 0, 0);
			case InputConstants.KEY_A -> turn(0, -5, 0);
			case InputConstants.KEY_D -> turn(0, 5, 0);
			default -> {
				if (WitchCraftClient.DRAW.matches(event) || event.key() == InputConstants.KEY_ESCAPE) onClose();
			}
		}
		return true;
	}

	private boolean notebook() { return canvas.style().pages > 1; }

	/** In a notebook the numbers are its pages, and the pens need Shift. Everywhere else they are the pens. */
	private void number(int i, boolean shift) {
		if (notebook() && !shift) open(i);
		else if (i < Pen.values().length) use(Tool.values()[i]);
	}

	/** A stroke belongs to the page where it started, so pages don't turn in the middle of one. */
	private void open(int target) {
		if (!drawing && target != page && target < canvas.style().pages) ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.PAGE, canvas.getId(), "" + target));
	}

	/** A tap of E is the eraser. Holding it leaves the sheet in the air. */
	@Override
	public boolean keyReleased(KeyEvent event) {
		if (event.key() == InputConstants.KEY_E) {
			if (holdE > 0) use(Tool.ERASER);
			holdE = 0;
		}
		return super.keyReleased(event);
	}

	// ---------------------------------------------------------------- HUD

	private int barX() { return (width - Tool.values().length * SLOT) / 2; }
	private int barY() { return height - SLOT - 6; }

	private Tool toolAt(double x, double y) {
		int i = (int) Math.floor((x - barX()) / SLOT);
		return y >= barY() && y < barY() + SLOT && i >= 0 && i < Tool.values().length ? Tool.values()[i] : null;
	}

	private int inkAt(double x, double y) {
		int i = (int) Math.floor((x - barX()) / 12);
		return y >= barY() - 14 && y < barY() - 2 && i >= 0 && i < INKS.length ? i : -1;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		int x = barX(), y = barY();
		Vec2 at = mouseY < y - 16 ? DrawFocus.pick(mouseX, mouseY) : null;
		boolean paper = onPaper(at) && tool != Tool.ERASER;
		DrawFocus.pen = paper ? at : null;
		DrawFocus.penLift += ((drawing ? 0 : 1) - DrawFocus.penLift) * 0.4f;
		cursor(!paper);
		if (holdE > 0) FloatKey.ring(g, width / 2, height / 2, (holdE + a) / FloatKey.TICKS);
		g.fill(x - 3, y - 3, x + Tool.values().length * SLOT + 3, y + SLOT + 3, 0xC02A1F2D);
		g.outline(x - 3, y - 3, Tool.values().length * SLOT + 6, SLOT + 6, 0xFF8A6A3C);
		// Hides the hearts and the food behind the inks.
		g.fill(x - 3, y - 17, x + Tool.values().length * SLOT + 3, y - 3, 0xFF2A1F2D);
		Tool hover = toolAt(mouseX, mouseY);
		for (Tool t : Tool.values()) {
			int tx = x + t.ordinal() * SLOT;
			if (t == tool) g.fill(tx + 1, y + 1, tx + SLOT - 1, y + SLOT - 1, 0xFFD9B26A);
			else if (t == hover) g.fill(tx + 1, y + 1, tx + SLOT - 1, y + SLOT - 1, 0x60FFFFFF);
			g.blit(RenderPipelines.GUI_TEXTURED, TOOLS, tx + 2, y + 2, t.ordinal() * 16, 0, 16, 16, 256, 16);
			if (!owns(t)) g.fill(tx + 1, y + 1, tx + SLOT - 1, y + SLOT - 1, 0xB02A1F2D);
		}
		for (int i = 0; i < INKS.length; i++) {
			int ix = x + i * 12;
			g.fill(ix, y - 14, ix + 11, y - 4, INKS[i] == color ? 0xFFFFE9B0 : 0xFF2A1F2D);
			g.fill(ix + 1, y - 13, ix + 10, y - 5, 0xFF000000 | INKS[i]);
		}
		if (hover != null) g.setTooltipForNextFrame(label(hover), mouseX, mouseY);
		if (notebook()) {
			var text = Component.translatable("screen.witchcraft.page", page + 1, canvas.style().pages);
			g.text(font, text, x + Tool.values().length * SLOT - font.width(text), y - 13, 0xFFFFFFFF);
		}
		if (reading != null) extractReading(g);
		if (canvas.held()) g.text(font, Component.translatable("screen.witchcraft.hold_float"), 8, height - 26, 0xB0FFFFFF);
		g.text(font, Component.translatable(canvas.flipped() ? "screen.witchcraft.out_towards" : "screen.witchcraft.out_away"), 8, height - 14, 0xB0FFFFFF);
	}

	/** Pens carry the number of their key; the other tools have it in their name. */
	private Component label(Tool t) {
		var name = Component.translatable("tool.witchcraft." + t.name().toLowerCase(java.util.Locale.ROOT));
		return t.ordinal() < Pen.values().length ? name.append((notebook() ? " [Shift+" : " [") + (t.ordinal() + 1) + "]") : name;
	}

	private void extractReading(GuiGraphicsExtractor g) {
		var status = Component.translatable(reading.status());
		int w = Math.max(110, font.width(status) + 12);
		for (var l : reading.labels()) w = Math.max(w, font.width(name(l)) + 46);
		int rows = reading.labels().size(), top = 8;
		g.fill(8, top, 8 + w, top + 18 + rows * 12, 0xC02A1F2D);
		g.outline(8, top, w, 18 + rows * 12, 0xFF8A6A3C);
		g.text(font, status, 14, top + 5, reading.status().endsWith(".active") ? 0xFFFFE070 : 0xFFE8DCC8);
		for (int i = 0; i < rows; i++) {
			var label = reading.labels().get(i);
			int ry = top + 17 + i * 12;
			g.text(font, name(label), 14, ry, 0xFFE8DCC8);
			int bar = 8 + w - 34;
			g.fill(bar, ry + 2, bar + 28, ry + 6, 0xFF4A3A4C);
			g.fill(bar, ry + 2, bar + Math.round(28 * label.confidence()), ry + 6, label.confidence() > 0.7f ? 0xFF8FCB6B : 0xFFE0A24A);
		}
		for (int i = 0; i < reading.warnings().size(); i++)
			g.text(font, Component.translatable("warning.witchcraft." + reading.warnings().get(i)), 10, top + 22 + (rows + i) * 12, 0xFFF0B070);
	}

	private static Component name(ReadingPayload.Label label) { return Component.translatable("glyph.witchcraft." + label.glyph()); }
}
