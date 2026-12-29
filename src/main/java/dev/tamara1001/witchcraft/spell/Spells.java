package dev.tamara1001.witchcraft.spell;

import dev.tamara1001.witchcraft.mob.Brushbuddy;
import dev.tamara1001.witchcraft.net.ClearPayload;
import dev.tamara1001.witchcraft.net.SpellPayload;
import dev.tamara1001.witchcraft.water.Water;
import dev.tamara1001.witchcraft.world.AtelierData;
import dev.tamara1001.witchcraft.world.SpellFires;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Starts spells, keeps the ones in progress and tells every nearby client. */
public final class Spells {
	private static final Map<ServerLevel, List<SpellRun>> RUNNING = new HashMap<>();

	private Spells() {}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			AtelierData.of(level).tick(level);
			SpellFires.tick(level);
			Water.tick(level);
			var runs = RUNNING.get(level);
			if (runs != null) runs.removeIf(run -> !run.tick());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			RUNNING.clear();
			Water.forget();
			SpellFires.forget();
		});
	}

	public static void cast(ServerLevel level, Spell spell) {
		RUNNING.computeIfAbsent(level, l -> new ArrayList<>()).add(new SpellRun(level, spell));
		Brushbuddy.onSpell(level, spell);
		dev.tamara1001.witchcraft.challenge.Challenges.onSpell(level, spell);
		for (var player : PlayerLookup.around(level, spell.origin(), 160)) ServerPlayNetworking.send(player, new SpellPayload(spell));
	}

	/** Ends every spell of a level at once, with the water and the fire they left. */
	public static void clear(ServerLevel level) {
		RUNNING.remove(level);
		Water.clear(level);
		SpellFires.clear(level);
		for (var player : level.players()) ServerPlayNetworking.send(player, ClearPayload.INSTANCE);
	}

	/** The ground under a point. Both sides use it to place what runs along the terrain. */
	public static Vec3 ground(Level level, Vec3 at) { return SpellRun.ground(level, at); }
}
