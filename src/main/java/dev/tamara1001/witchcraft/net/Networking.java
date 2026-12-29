package dev.tamara1001.witchcraft.net;

import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.canvas.PenItem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Packet types and what the server does with the ones players send. */
public final class Networking {
	/** How far from the canvas a player can still draw on it or move it. */
	private static final double REACH = 9;

	private Networking() {}

	public static void register() {
		var toClient = PayloadTypeRegistry.clientboundPlay();
		toClient.register(OpenDrawPayload.TYPE, OpenDrawPayload.CODEC);
		toClient.register(ReadingPayload.TYPE, ReadingPayload.CODEC);
		toClient.register(SpellPayload.TYPE, SpellPayload.CODEC);
		toClient.register(ClearPayload.TYPE, ClearPayload.CODEC);
		toClient.register(ImpactPayload.TYPE, ImpactPayload.CODEC);
		toClient.register(WaterPayload.TYPE, WaterPayload.CODEC);
		var toServer = PayloadTypeRegistry.serverboundPlay();
		toServer.register(InkPayload.TYPE, InkPayload.CODEC);
		toServer.register(PosePayload.TYPE, PosePayload.CODEC);
		toServer.register(ActionPayload.TYPE, ActionPayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(InkPayload.TYPE, (p, context) -> {
			CanvasEntity canvas = reachable(context.player(), p.canvas());
			if (canvas == null || PenItem.held(context.player()) == null || canvas.page() != p.page() || !p.ink().fits()) return;
			canvas.setInk(p.ink());
			if (p.penUp()) canvas.readSeal(context.player());
		});
		ServerPlayNetworking.registerGlobalReceiver(PosePayload.TYPE, (p, context) -> {
			CanvasEntity canvas = reachable(context.player(), p.canvas());
			if (canvas == null || p.at().distanceTo(context.player().getEyePosition()) > REACH) return;
			canvas.pose(p.at(), p.rotation().x(), p.rotation().y(), p.rotation().z(), p.flipped());
		});
		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (p, context) -> act(context.player(), p));
	}

	private static void act(ServerPlayer player, ActionPayload p) {
		if (p.action() == ActionPayload.Action.DRAW) {
			CanvasItem.draw(player);
			return;
		}
		if (p.action() == ActionPayload.Action.PEN) {
			for (Pen pen : Pen.values()) if (pen.id.equals(p.argument())) PenItem.swap(player, pen);
			return;
		}
		if (p.action() == ActionPayload.Action.FLOAT) {
			CanvasEntity canvas = reachable(player, p.canvas());
			if (canvas == null) canvas = CanvasItem.raise(player);
			if (canvas != null) canvas.leaveFloating();
			return;
		}
		CanvasEntity canvas = reachable(player, p.canvas());
		if (canvas == null) return;
		switch (p.action()) {
			case PREVIOUS_PAGE -> canvas.turnPage(-1);
			case NEXT_PAGE -> canvas.turnPage(1);
			case PAGE -> { if (p.argument().matches("\\d")) canvas.openPage(Integer.parseInt(p.argument())); }
			case CLOSE -> canvas.putAwayIn(12);
			case RECAST -> canvas.readSeal(player);
			case GUIDE -> canvas.setGuide(p.argument().length() > 64 ? "" : p.argument());
			default -> {}
		}
	}

	private static CanvasEntity reachable(ServerPlayer player, int id) {
		return player.level().getEntity(id) instanceof CanvasEntity canvas && !canvas.isRemoved()
			&& (!canvas.held() || canvas.heldBy(player)) && canvas.distanceTo(player) <= REACH ? canvas : null;
	}
}
