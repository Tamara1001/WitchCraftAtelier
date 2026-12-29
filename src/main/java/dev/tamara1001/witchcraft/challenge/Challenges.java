package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import dev.tamara1001.witchcraft.world.Terrain;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import it.unimi.dsi.fastutil.ints.IntList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The challenges of the valley. They listen to the spells of the server, so they work the same whoever casts them and
 * however they are drawn, and light an emblem in front of the tower each time one is solved.
 */
public final class Challenges {
	/** The pillars of the plaza, one for each element. */
	public enum Emblem {
		FIRE(-4, 11, DyeColor.ORANGE, Blocks.SHROOMLIGHT), WATER(-5, 18, DyeColor.BLUE, Blocks.SEA_LANTERN), EARTH(4, 11, DyeColor.BROWN, Blocks.OCHRE_FROGLIGHT),
		WIND(5, 18, DyeColor.LIME, Blocks.VERDANT_FROGLIGHT), LIGHT(0, 15, DyeColor.WHITE, Blocks.PEARLESCENT_FROGLIGHT);

		public static final int HEIGHT = 4;
		public final int x, z;
		public final DyeColor color;
		private final Block lamp;

		Emblem(int x, int z, DyeColor color, Block lamp) {
			this.x = x;
			this.z = z;
			this.color = color;
			this.lamp = lamp;
		}

		public void show(Site site, boolean lit) { site.put(x, HEIGHT, z, lit ? lamp : Blocks.DYED_TERRACOTTA.pick(color)); }
	}

	private static final class Live {
		final Spell spell;
		int age;
		Live(Spell spell) { this.spell = spell; }
	}

	private static final class Valley {
		final Site site;
		final List<Challenge> all;
		final List<Live> spells = new ArrayList<>();
		int party;

		Valley(ServerLevel level, BlockPos origin) {
			site = new Site(level, origin);
			all = challenges(site);
		}
	}

	private static final String FINALE = "finale";
	private static final Map<ServerLevel, Valley> VALLEYS = new HashMap<>();

	private Challenges() {}

	private static List<Challenge> challenges(Site site) {
		return List.of(new TowerDoor(site), new Braziers(site), new Cistern(site), new SealedTemple(site), new Windmill(site), new CrystalCave(site));
	}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(Challenges::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> VALLEYS.clear());
	}

	/** Everything that waits for a spell, and the wheels. The last step of building the valley. */
	public static void build(Site site) {
		sweep(site);
		for (Challenge c : challenges(site)) c.arm();
		for (Emblem e : Emblem.values()) e.show(site, false);
		Cistern.build(site);
		Windmill.build(site);
	}

	/** Things that fell while blocks were changing. */
	private static void sweep(Site site) {
		for (var thing : site.level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(site.origin).inflate(Terrain.RADIUS))) thing.discard();
	}

	/** Where the valley of this level already is, so building it again does not pile it on top of itself. */
	public static BlockPos origin(ServerLevel level, BlockPos otherwise) {
		BlockPos before = ChallengeData.of(level).origin();
		return before == null ? otherwise : before;
	}

	/** While the valley is being built nothing reacts. */
	public static void stop(ServerLevel level) {
		VALLEYS.remove(level);
		ChallengeData.of(level).start(null);
	}

	public static void start(ServerLevel level, BlockPos origin) {
		VALLEYS.remove(level);
		ChallengeData.of(level).start(origin);
	}

	/** Back to the first day, after the blocks have been restored. */
	public static void reset(ServerLevel level) {
		Valley valley = valley(level);
		if (valley == null) return;
		start(level, valley.site.origin);
		Site site = valley.site;
		sweep(site);
		for (Challenge c : challenges(site)) {
			c.arm();
			for (var text : level.getEntitiesOfClass(net.minecraft.world.entity.Display.TextDisplay.class, new net.minecraft.world.phys.AABB(site.origin).inflate(100), t -> t.entityTags().contains("board." + c.id)))
				text.setText(Component.translatable("sign.witchcraft." + c.id));
		}
		for (Emblem e : Emblem.values()) e.show(site, false);
	}

	private static Valley valley(ServerLevel level) {
		Valley valley = VALLEYS.get(level);
		if (valley == null) {
			BlockPos origin = ChallengeData.of(level).origin();
			if (origin != null) VALLEYS.put(level, valley = new Valley(level, origin));
		}
		return valley;
	}

	/** Called for every spell that is cast. */
	public static void onSpell(ServerLevel level, Spell spell) {
		Valley valley = valley(level);
		if (valley != null) valley.spells.add(new Live(spell));
	}

	private static void tick(ServerLevel level) {
		Valley valley = valley(level);
		if (valley == null) return;
		for (Iterator<Live> i = valley.spells.iterator(); i.hasNext(); ) {
			Live live = i.next();
			for (Challenge c : valley.all) if (!c.running() && (c.element == null || c.element == live.spell.element())) c.feel(live.spell, live.age);
			if (++live.age >= live.spell.duration()) i.remove();
		}
		for (Challenge c : valley.all)
			// Nothing moves where nobody is near enough to have it loaded.
			if (level.hasChunkAt(valley.site.at(0, 0, 0))) c.tick();
		if (valley.party > 0) party(valley);
	}

	static void onSolved(Site site, Challenge challenge) {
		site.level.playSound(null, site.origin, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 6, 1);
		if (challenge.element == null) return;
		Emblem emblem = Emblem.valueOf(challenge.element.name());
		emblem.show(site, true);
		var at = site.point(emblem.x + 0.5, Emblem.HEIGHT + 0.5, emblem.z + 0.5);
		site.level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 40, 0.3, 0.3, 0.3, 0.1);
		Valley valley = valley(site.level);
		var data = ChallengeData.of(site.level);
		if (valley == null || data.get(FINALE).solved() || !valley.all.stream().allMatch(c -> c.element == null || c.solved())) return;
		data.set(FINALE, new ChallengeData.State(true, -1, 0));
		valley.party = 260;
		WitchCraft.LOGGER.info("Every challenge of the valley is solved");
	}

	/** Fireworks over the tower when the five emblems are lit. */
	private static void party(Valley valley) {
		int left = --valley.party;
		if (left == 200) for (var player : valley.site.level.players()) player.sendOverlayMessage(Component.translatable("challenge.witchcraft.finale"));
		if (left > 200 || left % 9 != 0) return;
		var random = valley.site.level.getRandom();
		var color = Emblem.values()[random.nextInt(5)].color.getFireworkColor();
		var rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(FireworkExplosion.Shape.values()[random.nextInt(3)], IntList.of(color, 0xFFFFFF), IntList.of(color), true, true))));
		double a = random.nextDouble() * Math.PI * 2, r = 12 + random.nextDouble() * 6;
		var at = valley.site.point(Math.cos(a) * r, Terrain.ground(0, Zone.TOWER.z) + 22, Zone.TOWER.z + Math.sin(a) * r);
		valley.site.level.addFreshEntity(new FireworkRocketEntity(valley.site.level, at.x, at.y, at.z, rocket));
	}
}
