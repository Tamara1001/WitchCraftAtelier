package dev.tamara1001.witchcraft.canvas;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** A pen. Drawing takes one in a hand; the canvas goes in the other, on an easel or floating. */
public class PenItem extends Item {
	public final Pen pen;

	public PenItem(Pen pen, Properties properties) {
		super(properties);
		this.pen = pen;
	}

	/** Using the pen is the same as using the sheet in the other hand. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (CanvasItem.inHands(player).isEmpty()) return InteractionResult.PASS;
		if (player instanceof ServerPlayer server) CanvasItem.use(server);
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!context.isSecondaryUseActive() || !(context.getPlayer() instanceof Player player)) return InteractionResult.PASS;
		ItemStack sheet = CanvasItem.inHands(player);
		if (sheet.isEmpty()) return InteractionResult.PASS;
		if (context.getLevel() instanceof ServerLevel level) CanvasItem.lay(level, player, sheet, context.getClickedFace(), context.getClickLocation());
		return InteractionResult.SUCCESS;
	}

	/** The pen the player is holding, or null. */
	public static Pen held(Player player) {
		for (InteractionHand hand : InteractionHand.values())
			if (player.getItemInHand(hand).getItem() instanceof PenItem item) return item.pen;
		return null;
	}

	public static boolean owns(Player player, Pen pen) { return held(player) == pen || find(player, pen) >= 0; }

	/** Brings a pen from the inventory to the hand without the sheet, in exchange for what it had. False without pens. */
	public static boolean ready(ServerPlayer player) {
		if (held(player) != null) return true;
		int slot = find(player, null);
		if (slot < 0) {
			player.sendOverlayMessage(Component.translatable("message.witchcraft.need_pen"));
			return false;
		}
		boolean sheetInMain = player.getMainHandItem().getItem() instanceof CanvasItem;
		exchange(player, sheetInMain ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, slot);
		return true;
	}

	/** Swaps the pen in the hand for another one from the inventory. */
	public static void swap(ServerPlayer player, Pen pen) {
		int slot = find(player, pen);
		if (slot < 0 || held(player) == pen) return;
		for (InteractionHand hand : InteractionHand.values())
			if (player.getItemInHand(hand).getItem() instanceof PenItem) {
				exchange(player, hand, slot);
				return;
			}
	}

	private static void exchange(ServerPlayer player, InteractionHand hand, int slot) {
		ItemStack old = player.getItemInHand(hand);
		player.setItemInHand(hand, player.getInventory().getItem(slot));
		player.getInventory().setItem(slot, old);
	}

	/** Slot of a pen among the 36 of the inventory, or -1. Any pen will do if {@code pen} is null. */
	private static int find(Player player, Pen pen) {
		for (int i = 0; i < 36; i++)
			if (player.getInventory().getItem(i).getItem() instanceof PenItem item && (pen == null || item.pen == pen)) return i;
		return -1;
	}
}
