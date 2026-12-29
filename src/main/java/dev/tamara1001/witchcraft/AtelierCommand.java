package dev.tamara1001.witchcraft;

import com.google.common.collect.Lists;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasInk;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.challenge.Challenges;
import dev.tamara1001.witchcraft.outfit.Outfit;
import dev.tamara1001.witchcraft.seal.SpellBook;
import dev.tamara1001.witchcraft.spell.Spells;
import dev.tamara1001.witchcraft.world.AtelierData;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import dev.tamara1001.witchcraft.world.ValleyBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

import java.util.Arrays;

/** {@code /atelier}: shortcuts to show and test the mod. */
final class AtelierCommand {
	static final int INK = 0x2B2233;

	private AtelierCommand() {}

	static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
			Commands.literal("atelier").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("cast").then(Commands.argument("spell", StringArgumentType.word())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(SpellBook.all().stream().map(SpellBook.Recipe::id), b))
					.executes(c -> cast(c, CanvasStyle.LARGE))
					.then(Commands.argument("canvas", StringArgumentType.word())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(CanvasStyle.values()).map(s -> s.id), b))
						.executes(c -> cast(c, style(StringArgumentType.getString(c, "canvas")))))))
				.then(Commands.literal("reset").executes(AtelierCommand::reset))
				.then(Commands.literal("build").executes(AtelierCommand::build))
				.then(Commands.literal("kit").executes(c -> {
					kit(c.getSource().getPlayerOrException());
					return 1;
				}))
				.then(Commands.literal("record").executes(c -> {
					AtelierData.of(c.getSource().getLevel()).startRecording();
					return 1;
				}))));
	}

	private static CanvasStyle style(String id) {
		return Arrays.stream(CanvasStyle.values()).filter(s -> s.id.equals(id)).findFirst().orElse(CanvasStyle.LARGE);
	}

	/** On a flat world the valley sits just over bedrock; anywhere else it replaces the surface. */
	private static int valleyFloor(ServerLevel level) {
		int lowest = level.getMinY() + 8;
		level.getChunk(0, 0);
		int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, 0, 0) - 1;
		return surface < lowest + 14 ? lowest : surface;
	}

	/** Builds the valley around the middle of the world and takes whoever asked to the tower. */
	private static int build(CommandContext<CommandSourceStack> context) {
		var source = context.getSource();
		source.sendSuccess(() -> Component.translatable("command.witchcraft.building"), true);
		BlockPos origin = dev.tamara1001.witchcraft.challenge.Challenges.origin(source.getLevel(), new BlockPos(0, valleyFloor(source.getLevel()), 0));
		var player = source.getPlayer();
		if (player != null) player.teleportTo(0.5, origin.getY() + 60, 0.5);
		// Whoever can't fly watches as a spectator: otherwise the fall would kill them before there is a tower to stand on.
		GameType mode = player == null || player.getAbilities().mayfly ? null : player.gameMode.getGameModeForPlayer();
		if (mode != null) player.setGameMode(GameType.SPECTATOR);
		if (player != null) player.getAbilities().flying = player.getAbilities().mayfly;
		if (player != null) player.onUpdateAbilities();
		// Nobody wants a creeper in the library, nor a horse on fire in the meadow.
		source.getServer().setDifficulty(Difficulty.PEACEFUL, true);
		source.getLevel().getGameRules().set(GameRules.SPAWN_MOBS, false, source.getServer());
		ValleyBuilder.start(source.getLevel(), origin, level -> {
			level.setRespawnData(LevelData.RespawnData.of(level.dimension(), origin.offset(0, 2, 22), 180, 0));
			if (mode != null) player.setGameMode(mode);
			if (player != null) Outfit.dress(player);
			if (player != null) ValleyBuilder.welcome(player, origin);
			source.sendSuccess(() -> Component.translatable("command.witchcraft.built"), true);
		});
		return 1;
	}

	/** Everything needed to start: a pen in one hand, a sheet in the other and the rest in the inventory. */
	private static void kit(ServerPlayer player) {
		if (player.getOffhandItem().isEmpty()) player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModContent.CANVAS_ITEMS.get(CanvasStyle.SHEET), 16));
		ModContent.PENS.values().stream().sorted(java.util.Comparator.comparing(p -> p.pen != Pen.MEDIUM)).forEach(item -> player.addItem(new ItemStack(item)));
		ModContent.CANVAS_ITEMS.values().stream().filter(i -> i.style != CanvasStyle.SHEET).forEach(item -> player.addItem(new ItemStack(item, 16)));
		player.addItem(new ItemStack(ModContent.EASEL_ITEM, 4));
		player.addItem(new ItemStack(ModContent.BRUSHBUDDY_EGG));
		Outfit.dress(player);
	}

	/** Ends the spells and puts the world back as it was when the recording started. */
	private static int reset(CommandContext<CommandSourceStack> context) {
		var level = context.getSource().getLevel();
		Spells.clear(level);
		for (Entity e : Lists.newArrayList(level.getAllEntities())) {
			if (e instanceof DebrisEntity || e instanceof ItemEntity) e.discard();
			else if (e instanceof CanvasEntity canvas) canvas.reset();
		}
		int count = AtelierData.of(level).restore(level);
		Challenges.reset(level);
		context.getSource().sendSuccess(() -> Component.translatable("command.witchcraft.reset", count), true);
		return Math.max(1, count);
	}

	/** Draws a recipe on a floating canvas in front of whoever runs it. The seal is read like any other drawing. */
	private static int cast(CommandContext<CommandSourceStack> context, CanvasStyle style) throws CommandSyntaxException {
		var source = context.getSource();
		var recipe = SpellBook.get(StringArgumentType.getString(context, "spell"));
		if (recipe == null) {
			source.sendFailure(Component.translatable("command.witchcraft.unknown_spell"));
			return 0;
		}
		var rotation = source.getRotation();
		var look = net.minecraft.world.phys.Vec3.directionFromRotation(rotation);
		var at = source.getPosition().add(0, source.getEntity() == null ? 0 : source.getEntity().getEyeHeight(), 0).add(look.scale(1.6));
		CanvasEntity canvas = CanvasEntity.create(source.getLevel(), style, at, rotation.x, rotation.y, 0, false);
		canvas.setPages(CanvasInk.BLANK.withCurrent(SpellBook.draw(recipe, style, Pen.MEDIUM, INK)));
		source.getLevel().addFreshEntity(canvas);
		canvas.readSeal(source.getPlayer());
		return 1;
	}
}
