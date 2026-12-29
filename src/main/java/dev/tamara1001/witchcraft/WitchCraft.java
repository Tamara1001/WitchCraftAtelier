package dev.tamara1001.witchcraft;

import dev.tamara1001.witchcraft.net.Networking;
import dev.tamara1001.witchcraft.seal.SealService;
import dev.tamara1001.witchcraft.spell.Spells;
import dev.tamara1001.witchcraft.world.ValleyBuilder;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WitchCraft implements ModInitializer {
	public static final String MOD_ID = "witchcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }

	@Override
	public void onInitialize() {
		ModContent.register();
		Networking.register();
		Spells.register();
		ValleyBuilder.register();
		dev.tamara1001.witchcraft.challenge.Challenges.register();
		AtelierCommand.register();
		SealService.warmUp();
	}
}
