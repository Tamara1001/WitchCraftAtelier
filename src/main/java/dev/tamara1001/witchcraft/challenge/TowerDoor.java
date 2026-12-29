package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.PenItem;
import net.minecraft.world.InteractionHand;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.world.Site;
import dev.tamara1001.witchcraft.world.Terrain;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole tutorial: a pen and a sheet on two pedestals, a seal to trace, and a door that opens with the first spell.
 */
public final class TowerDoor extends Challenge {
	/** The spell to trace. */
	private static final String FIRST = "gust";
	private static final int TALL = 4, STEP = 7;
	/** The pedestals, on the way to the door. */
	public static final int[][] PEDESTALS = {{-2, 1}, {2, 1}};

	private final int floor = Terrain.ground(0, Zone.TOWER.z);
	private final int wall = Zone.TOWER.z + 8;

	public TowerDoor(Site site) { super(site, "tower", null); }

	private static BlockState panel(int x, int row) {
		if (row == 1 || row == TALL) return Site.beam(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X);
		if (x == 0) return Blocks.CHISELED_COPPER.waxed().unaffected().defaultBlockState();
		return Blocks.DARK_OAK_PLANKS.defaultBlockState();
	}

	/** The door slides up into the wall. */
	private void raised(int by) {
		for (int x = -1; x <= 1; x++) for (int row = 1; row <= TALL; row++) site.put(x, floor + row, wall, row > by ? Blocks.AIR.defaultBlockState() : Blocks.AIR.defaultBlockState());
		for (int x = -1; x <= 1; x++) for (int row = 1; row + by <= TALL; row++) site.put(x, floor + row + by, wall, panel(x, row));
	}

	@Override
	public void arm() {
		raised(0);
		offer();
	}

	private AABB room() { return box(-7.5, floor + 0.5, Zone.TOWER.z - 7.5, 8.5, floor + 6, wall + 0.2); }

	@Override
	protected void feel(Spell spell, int age) { if (room().contains(spell.origin())) solve(true); }

	@Override
	protected void idle() {
		long now = site.level.getGameTime();
		if (now % 10 == 0 && anybodyIn(box(-4, floor - 2, wall + 1.5, 5, floor + 4, wall + 6))) solve(false);
		if (now % 40 == 0) offer();
		// The outline shows through walls, so it is only there for those in the room.
		if (now % 10 == 0) for (var tool : site.level.getEntitiesOfClass(ItemEntity.class, room(), ItemEntity::isNoGravity)) tool.setGlowingTag(anybodyIn(room()));
		if (now % 5 == 0) handOver();
		if (now % 20 == 0 && anybodyIn(room())) dust(ParticleTypes.END_ROD, 0.5, floor + 2.5, wall - 0.2, 1, 0.5, 0.005);
	}

	@Override
	protected void run(int age) {
		if (age % STEP == 0 && age / STEP >= 1 && age / STEP <= TALL) {
			raised(age / STEP);
			sound(0.5, floor + 2, wall, SoundEvents.PISTON_EXTEND, 1.4f, 0.6f);
			sound(0.5, floor + 2, wall, SoundEvents.GRINDSTONE_USE, 0.8f, 0.6f);
			dust(ParticleTypes.CLOUD, 0.5, floor + 1.2, wall + 0.5, 8, 0.7, 0.02);
			chime(0.5, floor + 2, wall, age / STEP);
		}
		// If somebody still needs the tools, they are there.
		if (!solved() && site.level.getGameTime() % 40 == 0) offer();
	}

	/** The way out never closes by itself. */
	@Override protected int duration() { return Integer.MAX_VALUE; }

	private static List<ItemStack> tools() {
		var list = new ArrayList<ItemStack>();
		BuiltInRegistries.ITEM.getOptional(WitchCraft.id("medium_pen")).ifPresent(pen -> list.add(new ItemStack(pen)));
		var sheet = new ItemStack(ModContent.CANVAS_ITEMS.get(CanvasStyle.LARGE));
		sheet.set(ModContent.GUIDE, FIRST);
		list.add(sheet);
		return list;
	}

	/** Whoever took the pen first gets the sheet in the other hand, ready to draw. */
	private void handOver() {
		for (Player player : site.level.getEntitiesOfClass(Player.class, room())) {
			ItemStack before = player.getOffhandItem();
			// A sheet of their own goes to the bag and comes back later; anything else in that hand is respected.
			if (PenItem.held(player) == null || before.has(ModContent.GUIDE) || !before.isEmpty() && !(before.getItem() instanceof CanvasItem)) continue;
			var inventory = player.getInventory();
			for (int i = 0; i < 36; i++) {
				ItemStack stack = inventory.getItem(i);
				if (!stack.has(ModContent.GUIDE)) continue;
				inventory.setItem(i, before);
				player.setItemInHand(InteractionHand.OFF_HAND, stack);
				break;
			}
		}
	}

	/** Leaves on the pedestals whatever the people of the room are missing. */
	private void offer() {
		var people = site.level.getEntitiesOfClass(Player.class, room());
		if (people.isEmpty()) return;
		int i = 0;
		for (ItemStack tool : tools()) {
			Item item = tool.getItem();
			int[] at = PEDESTALS[i++];
			var pos = site.point(at[0] + 0.5, floor + 2.15, Zone.TOWER.z + at[1] + 0.5);
			boolean there = !site.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos, pos).inflate(0.8), e -> e.getItem().is(item)).isEmpty();
			if (there || people.stream().allMatch(p -> p.getInventory().contains(s -> s.is(item) && (!tool.has(ModContent.GUIDE) || s.has(ModContent.GUIDE))))) continue;
			var entity = new ItemEntity(site.level, pos.x, pos.y, pos.z, tool, 0, 0, 0);
			entity.setNoGravity(true);
			entity.setUnlimitedLifetime();
			entity.setNoPickUpDelay();
			entity.setGlowingTag(true);
			site.level.addFreshEntity(entity);
		}
	}
}
