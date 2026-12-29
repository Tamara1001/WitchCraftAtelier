package dev.tamara1001.witchcraft.client.draw;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.net.ActionPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** With a sheet in hand, holding the inventory key leaves it floating. A tap still opens the inventory, on release. */
public final class FloatKey {
	static final int TICKS = 20;
	private static final int DOTS = 16;

	/** Ticks the key has been down, or -1 once it did its job and until it is released. */
	private static int held;

	private FloatKey() {}

	public static void register() {
		ClientTickEvents.START_CLIENT_TICK.register(FloatKey::tick);
		HudElementRegistry.addLast(WitchCraft.id("float_key"), (g, delta) -> {
			if (held > 4) ring(g, g.guiWidth() / 2, g.guiHeight() / 2, (held + delta.getGameTimeDeltaPartialTick(false)) / TICKS);
		});
	}

	private static void tick(Minecraft game) {
		if (game.player == null || game.gui.screen() != null || held == 0 && CanvasItem.inHands(game.player).isEmpty()) {
			held = 0;
			return;
		}
		var key = game.options.keyInventory;
		while (key.consumeClick()) if (held == 0) held = 1;
		if (held == 0) return;
		if (key.isDown()) {
			if (held > 0 && ++held >= TICKS) {
				held = -1;
				ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.FLOAT, 0, ""));
			}
			return;
		}
		if (held > 0) {
			if (game.gameMode.isServerControlledInventory()) game.player.sendOpenInventory();
			else game.gui.setScreen(new InventoryScreen(game.player));
		}
		held = 0;
	}

	/** A circle of dots that fills up clockwise. */
	static void ring(GuiGraphicsExtractor g, int x, int y, float progress) {
		for (int i = 0; i < DOTS; i++) {
			double a = Math.PI * 2 * i / DOTS - Math.PI / 2;
			int px = x + (int) Math.round(Math.cos(a) * 18), py = y + (int) Math.round(Math.sin(a) * 18);
			boolean lit = (i + 1f) / DOTS <= progress;
			g.fill(px - 3, py - 3, px + 3, py + 3, 0xE02A1F2D);
			g.fill(px - 2, py - 2, px + 2, py + 2, lit ? 0xFFFFD870 : 0xFF6B5A6E);
		}
	}
}
