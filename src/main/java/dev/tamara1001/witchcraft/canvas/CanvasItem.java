package dev.tamara1001.witchcraft.canvas;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.net.OpenDrawPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Use on a block to lay the canvas on that face, use in the air to leave it floating and start drawing. */
public class CanvasItem extends Item {
	public final CanvasStyle style;

	public CanvasItem(CanvasStyle style, Properties properties) {
		super(properties);
		this.style = style;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) floatInFront(server, player.getItemInHand(hand));
		return InteractionResult.SUCCESS;
	}

	/** Leaves the canvas floating in front of the player's eyes, facing them, and opens it to draw. */
	public static CanvasEntity floatInFront(ServerPlayer player, ItemStack stack) {
		if (!(stack.getItem() instanceof CanvasItem item)) return null;
		Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(0.6 + item.style.side() * 0.9));
		CanvasEntity canvas = place(player.level(), item.style, stack, player, at, player.getXRot(), player.getYRot(), false);
		ServerPlayNetworking.send(player, new OpenDrawPayload(canvas.getId()));
		return canvas;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) return InteractionResult.SUCCESS;
		Direction face = context.getClickedFace();
		Vec3 at = context.getClickLocation().add(face.getUnitVec3().scale(0.02));
		// The magic of a sheet resting on something leaves on the open side.
		float pitch = face == Direction.UP ? 90 : face == Direction.DOWN ? -90 : 0;
		float yaw = face.getAxis().isVertical() ? context.getPlayer().getYRot() : face.getOpposite().toYRot();
		place(level, style, context.getItemInHand(), context.getPlayer(), at, pitch, yaw, true);
		return InteractionResult.SUCCESS;
	}

	private static CanvasEntity place(ServerLevel level, CanvasStyle style, ItemStack stack, Player player, Vec3 at, float pitch, float yaw, boolean flipped) {
		CanvasEntity canvas = CanvasEntity.create(level, style, at, pitch, yaw, 0, flipped);
		canvas.setPages(stack.getOrDefault(ModContent.CANVAS_INK, CanvasInk.BLANK));
		canvas.setGuide(stack.getOrDefault(ModContent.GUIDE, ""));
		level.addFreshEntity(canvas);
		stack.consume(1, player);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.1f);
		return canvas;
	}
}
