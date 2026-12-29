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

/**
 * A sheet in the hand. Using it raises it in front of the eyes to draw, and it goes back to the hand afterwards with
 * its ink. Sneaking, it casts what is already drawn, or lies down on the block the player is looking at.
 */
public class CanvasItem extends Item {
	public final CanvasStyle style;

	public CanvasItem(CanvasStyle style, Properties properties) {
		super(properties);
		this.style = style;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) use(server);
		return InteractionResult.SUCCESS;
	}

	/** The sheet in either hand, or the empty stack. */
	public static ItemStack inHands(Player player) {
		for (InteractionHand hand : InteractionHand.values())
			if (player.getItemInHand(hand).getItem() instanceof CanvasItem) return player.getItemInHand(hand);
		return ItemStack.EMPTY;
	}

	static void use(ServerPlayer player) {
		ItemStack sheet = inHands(player);
		if (player.getCooldowns().isOnCooldown(sheet)) return;
		if (player.isSecondaryUseActive() && !sheet.getOrDefault(ModContent.CANVAS_INK, CanvasInk.BLANK).current().isEmpty()) {
			CanvasEntity canvas = raise(player);
			canvas.readSeal(player);
			canvas.putAwayIn(30);
			player.getCooldowns().addCooldown(sheet, 20);
		} else draw(player);
	}

	/** Raises the sheet and opens the drawing view on it. */
	public static void draw(ServerPlayer player) {
		if (inHands(player).isEmpty() || !PenItem.ready(player)) return;
		ServerPlayNetworking.send(player, new OpenDrawPayload(raise(player).getId()));
	}

	/** The sheet of the player's hand, in front of their eyes. It still belongs to the hand. Null without a sheet. */
	public static CanvasEntity raise(ServerPlayer player) {
		ItemStack sheet = inHands(player);
		if (!(sheet.getItem() instanceof CanvasItem item)) return null;
		for (var old : player.level().getEntitiesOfClass(CanvasEntity.class, player.getBoundingBox().inflate(8), c -> c.heldBy(player))) old.discard();
		Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(0.6 + item.style.side() * 0.9));
		CanvasEntity canvas = CanvasEntity.create(player.level(), item.style, at, player.getXRot(), player.getYRot(), 0, false);
		canvas.readItem(sheet);
		canvas.hold(player, sheet);
		player.level().addFreshEntity(canvas);
		rustle(player.level(), at);
		return canvas;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!context.isSecondaryUseActive() || !(context.getPlayer() instanceof Player player)) return InteractionResult.PASS;
		if (context.getLevel() instanceof ServerLevel level) lay(level, player, context.getItemInHand(), context.getClickedFace(), context.getClickLocation());
		return InteractionResult.SUCCESS;
	}

	/** Leaves the sheet on a face of a block. Its magic leaves on the open side. */
	static void lay(ServerLevel level, Player player, ItemStack sheet, Direction face, Vec3 click) {
		Vec3 at = click.add(face.getUnitVec3().scale(0.02));
		float pitch = face == Direction.UP ? 90 : face == Direction.DOWN ? -90 : 0;
		float yaw = face.getAxis().isVertical() ? player.getYRot() : face.getOpposite().toYRot();
		CanvasEntity canvas = CanvasEntity.create(level, ((CanvasItem) sheet.getItem()).style, at, pitch, yaw, 0, true);
		canvas.readItem(sheet);
		level.addFreshEntity(canvas);
		sheet.consume(1, player);
		rustle(level, at);
	}

	private static void rustle(ServerLevel level, Vec3 at) {
		level.playSound(null, at.x, at.y, at.z, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.1f);
	}
}
