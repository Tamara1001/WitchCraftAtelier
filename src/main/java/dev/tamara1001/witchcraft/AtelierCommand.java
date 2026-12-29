package dev.tamara1001.witchcraft;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasInk;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.seal.SpellBook;
import dev.tamara1001.witchcraft.spell.Spells;
import dev.tamara1001.witchcraft.world.AtelierData;
import dev.tamara1001.witchcraft.world.DebrisEntity;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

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
				.then(Commands.literal("record").executes(c -> {
					AtelierData.of(c.getSource().getLevel()).startRecording();
					return 1;
				}))));
	}

	private static CanvasStyle style(String id) {
		return Arrays.stream(CanvasStyle.values()).filter(s -> s.id.equals(id)).findFirst().orElse(CanvasStyle.LARGE);
	}

	/** Ends the spells and puts the world back as it was when the recording started. */
	private static int reset(CommandContext<CommandSourceStack> context) {
		var level = context.getSource().getLevel();
		Spells.clear(level);
		for (Entity e : level.getAllEntities()) if (e instanceof DebrisEntity || e instanceof ItemEntity) e.discard();
		int count = AtelierData.of(level).restore(level);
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
