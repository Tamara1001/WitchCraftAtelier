package dev.tamara1001.witchcraft.outfit;

import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

/** What an apprentice wears: a hat and a robe over anybody's own skin. They are clothes, so they protect from nothing. */
public final class Outfit {
	public static final Item HAT = garment("apprentice_hat", EquipmentSlot.HEAD);
	public static final Item ROBE = garment("apprentice_robe", EquipmentSlot.CHEST);

	private Outfit() {}

	/** Loads the class, and with it the items. */
	public static void register() {}

	public static void showIn(CreativeModeTab.Output tab) {
		tab.accept(HAT);
		tab.accept(ROBE);
	}

	/** Puts on whatever is missing. What does not fit, because something else is worn there, goes to the inventory. */
	public static void dress(Player player) {
		dress(player, EquipmentSlot.HEAD, HAT);
		dress(player, EquipmentSlot.CHEST, ROBE);
	}

	private static void dress(Player player, EquipmentSlot slot, Item garment) {
		if (player.getItemBySlot(slot).is(garment) || player.getInventory().contains(stack -> stack.is(garment))) return;
		if (player.getItemBySlot(slot).isEmpty()) player.setItemSlot(slot, new ItemStack(garment));
		else player.addItem(new ItemStack(garment));
	}

	private static Item garment(String name, EquipmentSlot slot) {
		var key = ResourceKey.create(Registries.ITEM, WitchCraft.id(name));
		// The client draws them with its own models; the asset only tells the game that this is not a block worn as a hat.
		var equippable = Equippable.builder(slot).setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER)
			.setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, WitchCraft.id("apprentice"))).setDamageOnHurt(false).build();
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1).component(DataComponents.EQUIPPABLE, equippable)));
	}
}
