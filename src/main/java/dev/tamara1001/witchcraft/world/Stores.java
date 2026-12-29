package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.Pen;
import dev.tamara1001.witchcraft.world.Terrain.Zone;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;

/** The chests and barrels of the valley. People start with little: the rest of the pens, canvases and easels is found here. */
public final class Stores {
	private Stores() {}

	/** Puts every chest in its place with everything inside. It is safe to do again after somebody emptied or broke them. */
	public static void fill(Site site) {
		int tower = Terrain.ground(0, Zone.TOWER.z) + 1, tz = Zone.TOWER.z;
		barrel(site, 6, tower, tz - 1, canvas(CanvasStyle.SHEET, 4), easel(1));
		chest(site, -1, tower + TowerBuilder.FLOOR, tz + 2, Direction.NORTH, canvas(CanvasStyle.NOTEBOOK, 2), pen(Pen.FINE));
		chest(site, 0, tower + TowerBuilder.FLOOR * 2, tz + 2, Direction.SOUTH, canvas(CanvasStyle.LARGE, 4), pen(Pen.BROAD));
		barrel(site, 3, tower + TowerBuilder.FLOOR * TowerBuilder.FLOORS, tz + 4, canvas(CanvasStyle.POSTER, 3), pen(Pen.POSTER));
		chest(site, -21, 1, 13, Direction.SOUTH, canvas(CanvasStyle.LARGE, 4), easel(1));
		ground(site, Zone.MEADOW.x + 4, Zone.MEADOW.z, null, canvas(CanvasStyle.SHEET, 4), pen(Pen.MEDIUM));
		ground(site, Zone.CIRCLE.x + 2, Zone.CIRCLE.z + 2, Direction.WEST, canvas(CanvasStyle.POSTER, 2), pen(Pen.CHISEL));
		ground(site, Zone.STALL.x - 4, Zone.STALL.z + 1, Direction.SOUTH, canvas(CanvasStyle.SHEET, 6), canvas(CanvasStyle.LARGE, 4), easel(2));
		barrel(site, Zone.CASTLE.x - 4, 1, 51, canvas(CanvasStyle.POSTER, 4), easel(2));
		barrel(site, Zone.CASTLE.x + 4, 1, 51, canvas(CanvasStyle.LARGE, 4), pen(Pen.POSTER));
		// By the beds of the two cabins.
		ground(site, Zone.CABIN_NORTH.x - 2, Zone.CABIN_NORTH.z - 2, null, canvas(CanvasStyle.NOTEBOOK, 1), pen(Pen.BROAD));
		ground(site, Zone.CABIN_FOREST.x - 2, Zone.CABIN_FOREST.z - 2, null, canvas(CanvasStyle.SHEET, 4), pen(Pen.FINE));
	}

	private static ItemStack canvas(CanvasStyle style, int count) { return new ItemStack(ModContent.CANVAS_ITEMS.get(style), count); }
	private static ItemStack pen(Pen pen) { return new ItemStack(ModContent.PENS.get(pen)); }
	private static ItemStack easel(int count) { return new ItemStack(ModContent.EASEL_ITEM, count); }

	/** On the ground of its column: a chest that opens to {@code front}, or a barrel without it. */
	private static void ground(Site site, int x, int z, Direction front, ItemStack... things) {
		int y = Terrain.ground(x, z) + 1;
		if (front == null) barrel(site, x, y, z, things);
		else chest(site, x, y, z, front, things);
	}

	private static void barrel(Site site, int x, int y, int z, ItemStack... things) {
		if (!site.get(x, y, z).is(Blocks.BARREL)) site.put(x, y, z, Blocks.BARREL);
		stock(site, x, y, z, things);
	}

	private static void chest(Site site, int x, int y, int z, Direction front, ItemStack... things) {
		if (!site.get(x, y, z).is(Blocks.CHEST)) site.put(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front));
		// Its lid needs room.
		site.put(x, y + 1, z, Blocks.AIR);
		stock(site, x, y, z, things);
	}

	private static void stock(Site site, int x, int y, int z, ItemStack... things) {
		if (!(site.level.getBlockEntity(site.at(x, y, z)) instanceof Container store)) return;
		store.clearContent();
		// In the middle row, with a gap between them.
		for (int i = 0; i < things.length; i++) store.setItem(11 + i * 2, things[i]);
		store.setChanged();
	}
}
