package dev.tamara1001.witchcraft;

import dev.tamara1001.witchcraft.block.EaselBlock;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasInk;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.canvas.PenItem;
import dev.tamara1001.witchcraft.mob.Brushbuddy;
import dev.tamara1001.witchcraft.outfit.Outfit;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/** Everything the mod registers. */
public final class ModContent {
	public static final DataComponentType<CanvasInk> CANVAS_INK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, WitchCraft.id("ink"),
		DataComponentType.<CanvasInk>builder().persistent(CanvasInk.CODEC).networkSynchronized(CanvasInk.STREAM_CODEC).cacheEncoding().build());
	/** Spell of the grimoire that a new canvas shows as a guide. */
	public static final DataComponentType<String> GUIDE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, WitchCraft.id("guide"),
		DataComponentType.<String>builder().persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build());

	public static final EntityType<CanvasEntity> CANVAS = entity("canvas",
		EntityType.Builder.<CanvasEntity>of(CanvasEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1).fireImmune());

	public static final EntityType<DebrisEntity> DEBRIS = entity("debris",
		EntityType.Builder.<DebrisEntity>of(DebrisEntity::new, MobCategory.MISC).sized(0.7f, 0.7f).clientTrackingRange(8).updateInterval(10).fireImmune().noSummon());

	public static final EntityType<Brushbuddy> BRUSHBUDDY = entity("brushbuddy",
		EntityType.Builder.<Brushbuddy>of(Brushbuddy::new, MobCategory.CREATURE).sized(0.6f, 0.9f).eyeHeight(0.75f).clientTrackingRange(8));

	/** Only spells and survival players can't break it: it has to be there after any experiment. */
	public static final EaselBlock EASEL = easel();
	public static final Item EASEL_ITEM = item("easel", p -> new BlockItem(EASEL, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item BRUSHBUDDY_EGG = item("brushbuddy_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(BRUSHBUDDY));

	/** Only gives the spell sprites a place in the particle atlas; the effects create the particles themselves. */
	public static final SimpleParticleType SPELL_PARTICLE = Registry.register(BuiltInRegistries.PARTICLE_TYPE, WitchCraft.id("spell"), FabricParticleTypes.simple());

	public static final Map<CanvasStyle, CanvasItem> CANVAS_ITEMS = new EnumMap<>(CanvasStyle.class);

	static {
		for (CanvasStyle style : CanvasStyle.values())
			CANVAS_ITEMS.put(style, item(style.id, p -> new CanvasItem(style, p), new Item.Properties().stacksTo(16)));
		// The small sheet of the first versions: whoever kept one finds a regular sheet instead.
		BuiltInRegistries.ITEM.addAlias(WitchCraft.id("small_sheet"), WitchCraft.id(CanvasStyle.SHEET.id));
	}

	public static final Map<Pen, PenItem> PENS = new EnumMap<>(Pen.class);

	static {
		for (Pen pen : Pen.values()) PENS.put(pen, item(pen.id + "_pen", p -> new PenItem(pen, p), new Item.Properties().stacksTo(1)));
	}

	private ModContent() {}

	static void register() {
		Outfit.register();
		FabricDefaultAttributeRegistry.register(BRUSHBUDDY, Brushbuddy.attributes());
		FabricEntityDataRegistry.register(WitchCraft.id("ink"), CanvasEntity.INK_SERIALIZER);
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, WitchCraft.id("atelier"), FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.witchcraft.atelier"))
			.icon(() -> new ItemStack(CANVAS_ITEMS.get(CanvasStyle.SHEET)))
			.displayItems((parameters, out) -> {
				PENS.values().forEach(out::accept);
				CANVAS_ITEMS.values().forEach(out::accept);
				out.accept(EASEL_ITEM);
				out.accept(BRUSHBUDDY_EGG);
				Outfit.showIn(out);
			})
			.build());
	}

	private static EaselBlock easel() {
		var key = ResourceKey.create(Registries.BLOCK, WitchCraft.id("easel"));
		return Registry.register(BuiltInRegistries.BLOCK, key, new EaselBlock(BlockBehaviour.Properties.of().setId(key).strength(-1, 3600000).sound(SoundType.WOOD).noOcclusion()));
	}

	private static <T extends Item> T item(String name, Function<Item.Properties, T> factory, Item.Properties properties) {
		var key = ResourceKey.create(Registries.ITEM, WitchCraft.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	private static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
		var key = ResourceKey.create(Registries.ENTITY_TYPE, WitchCraft.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}
}
