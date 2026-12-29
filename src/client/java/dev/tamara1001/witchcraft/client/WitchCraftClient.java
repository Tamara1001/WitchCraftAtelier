package dev.tamara1001.witchcraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.PenItem;
import dev.tamara1001.witchcraft.client.draw.CanvasRenderer;
import dev.tamara1001.witchcraft.client.draw.CanvasTextures;
import dev.tamara1001.witchcraft.client.draw.DrawScreen;
import dev.tamara1001.witchcraft.client.draw.FloatKey;
import dev.tamara1001.witchcraft.client.fx.DebrisRenderer;
import dev.tamara1001.witchcraft.client.fx.SpellEffects;
import dev.tamara1001.witchcraft.client.fx.SpellParticle;
import dev.tamara1001.witchcraft.client.fx.WaterSurface;
import dev.tamara1001.witchcraft.client.grimoire.GrimoireScreen;
import dev.tamara1001.witchcraft.client.mob.BrushbuddyRenderer;
import dev.tamara1001.witchcraft.client.outfit.OutfitRenderer;
import dev.tamara1001.witchcraft.net.ActionPayload;
import dev.tamara1001.witchcraft.net.ClearPayload;
import dev.tamara1001.witchcraft.net.ImpactPayload;
import dev.tamara1001.witchcraft.net.OpenDrawPayload;
import dev.tamara1001.witchcraft.net.ReadingPayload;
import dev.tamara1001.witchcraft.net.SpellPayload;
import dev.tamara1001.witchcraft.net.WaterPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.Vec3;

public final class WitchCraftClient implements ClientModInitializer {
	private static final KeyMapping.Category KEYS = KeyMapping.Category.register(WitchCraft.id("atelier"));
	public static final KeyMapping DRAW = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.witchcraft.draw", InputConstants.KEY_TAB, KEYS));
	public static final KeyMapping GRIMOIRE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.witchcraft.grimoire", InputConstants.KEY_B, KEYS));

	@Override
	public void onInitializeClient() {
		SpellParticle.tellIris();
		EntityRendererRegistry.register(ModContent.CANVAS, CanvasRenderer::new);
		EntityRendererRegistry.register(ModContent.DEBRIS, DebrisRenderer::new);
		EntityRendererRegistry.register(ModContent.BRUSHBUDDY, BrushbuddyRenderer::new);
		ModelLayerRegistry.registerModelLayer(BrushbuddyRenderer.LAYER, BrushbuddyRenderer::layer);
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> { if (entity instanceof CanvasEntity) CanvasTextures.release(entity.getId()); });
		OutfitRenderer.register();
		SpellEffects.register();
		FloatKey.register();

		ClientPlayNetworking.registerGlobalReceiver(OpenDrawPayload.TYPE, (p, context) -> open(p.canvas(), 20));
		ClientPlayNetworking.registerGlobalReceiver(ReadingPayload.TYPE, (p, context) -> {
			if (context.client().gui.screen() instanceof DrawScreen screen) screen.show(p);
		});
		ClientPlayNetworking.registerGlobalReceiver(SpellPayload.TYPE, (p, context) -> {
			SpellEffects.start(p.spell());
			if (context.client().gui.screen() instanceof DrawScreen screen) screen.onCast(p.spell().canvas());
		});
		ClientPlayNetworking.registerGlobalReceiver(ClearPayload.TYPE, (p, context) -> SpellEffects.clear());
		ClientPlayNetworking.registerGlobalReceiver(WaterPayload.TYPE, (p, context) -> WaterSurface.receive(p));
		ClientPlayNetworking.registerGlobalReceiver(ImpactPayload.TYPE, (p, context) -> SpellEffects.impact(p));

		ClientTickEvents.END_CLIENT_TICK.register(game -> {
			if (game.player == null) return;
			tickPending(game);
			while (DRAW.consumeClick()) startDrawing(game);
			while (GRIMOIRE.consumeClick()) game.gui.setScreen(new GrimoireScreen(aimedCanvas(game)));
		});
	}

	// ---------------------------------------------------------------- opening a canvas

	private static int pending = -1, patience;

	/** The canvas may still be on its way from the server, so it is looked up for a few ticks. */
	private static void open(int id, int ticks) {
		pending = id;
		patience = ticks;
	}

	private static void tickPending(Minecraft game) {
		if (pending < 0) return;
		if (game.level.getEntity(pending) instanceof CanvasEntity canvas) {
			pending = -1;
			game.gui.setScreen(new DrawScreen(canvas));
		} else if (--patience <= 0) pending = -1;
	}

	private static void startDrawing(Minecraft game) {
		CanvasEntity aimed = aimedCanvas(game);
		if (aimed != null && PenItem.held(game.player) == null) game.player.sendOverlayMessage(Component.translatable("message.witchcraft.need_pen"));
		else if (aimed != null) game.gui.setScreen(new DrawScreen(aimed));
		else if (!CanvasItem.inHands(game.player).isEmpty()) ClientPlayNetworking.send(new ActionPayload(ActionPayload.Action.DRAW, 0, ""));
		else game.player.sendOverlayMessage(Component.translatable("message.witchcraft.need_canvas"));
	}

	private static CanvasEntity aimedCanvas(Minecraft game) {
		Vec3 eye = game.player.getEyePosition(), reach = game.player.getLookAngle().scale(7);
		var hit = ProjectileUtil.getEntityHitResult(game.player, eye, eye.add(reach), game.player.getBoundingBox().expandTowards(reach).inflate(1),
			e -> e instanceof CanvasEntity, 49);
		if (hit != null && hit.getEntity() instanceof CanvasEntity canvas) return canvas;
		// Looking roughly towards one, or at the legs of its easel, is enough.
		CanvasEntity best = null;
		double closest = 0.8;
		for (var canvas : game.level.getEntitiesOfClass(CanvasEntity.class, game.player.getBoundingBox().inflate(4.5))) {
			double aim = canvas.position().subtract(eye).normalize().dot(game.player.getLookAngle());
			if (aim > closest) {
				closest = aim;
				best = canvas;
			}
		}
		return best;
	}
}
