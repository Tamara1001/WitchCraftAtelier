package dev.tamara1001.witchcraft.world;

import com.mojang.math.Transformation;
import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.block.EaselBlock;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The valley in a level: turns the coordinates of the map into blocks. Builders and challenges place things with it. */
public class Site {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	public final ServerLevel level;
	public final BlockPos origin;
	/** Notice boards and easels, as pairs of a place and the way they look: whatever grows leaves them in sight. */
	private final java.util.List<int[]> sights = new java.util.ArrayList<>();

	/** {@code origin} is the ground level at the middle of the valley. */
	public Site(ServerLevel level, BlockPos origin) {
		this.level = level;
		this.origin = origin;
	}

	/** Whether something that grows at this place, {@code reach} blocks wide, would hide a board or an easel. */
	public boolean hides(int x, int z, double reach) {
		for (int[] s : sights) for (int d = 0; d <= 5; d++) if (Math.hypot(x - s[0] - s[2] * d, z - s[1] - s[3] * d) < reach) return true;
		return false;
	}

	public BlockPos at(int x, int y, int z) { return origin.offset(x, y, z); }
	public Vec3 point(double x, double y, double z) { return new Vec3(origin.getX() + x, origin.getY() + y, origin.getZ() + z); }
	public BlockState get(int x, int y, int z) { return level.getBlockState(at(x, y, z)); }

	public void put(int x, int y, int z, BlockState state) {
		// Fences, walls and panes need to know who is next to them; everything else is placed as it is.
		boolean joins = state.getBlock() instanceof CrossCollisionBlock || state.getBlock() instanceof WallBlock;
		BlockPos pos = at(x, y, z);
		if (level.getBlockState(pos) == state) return;
		level.setBlock(pos, joins ? Block.updateFromNeighbourShapes(state, level, pos) : state, QUIET);
		if (joins) for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos next = pos.relative(side);
			BlockState other = level.getBlockState(next);
			if (other.getBlock() instanceof CrossCollisionBlock || other.getBlock() instanceof WallBlock) level.setBlock(next, Block.updateFromNeighbourShapes(other, level, next), QUIET);
		}
	}

	public void put(int x, int y, int z, Block block) { put(x, y, z, block.defaultBlockState()); }

	/** Like {@link #put}, but the neighbours react: water flows, plants drop. */
	public void change(int x, int y, int z, BlockState state) { level.setBlock(at(x, y, z), state, Block.UPDATE_ALL); }

	/** Places something at a height over the ground of its column. */
	public void on(int x, int above, int z, BlockState state) { put(x, Terrain.ground(x, z) + above, z, state); }
	public void on(int x, int above, int z, Block block) { on(x, above, z, block.defaultBlockState()); }

	public void box(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
		for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) put(x, y, z, block);
	}

	public interface Paint { BlockState at(int x, int z); }

	/** Paints the ground around a point, with an uneven edge. Null leaves what was there. */
	public void disc(int cx, int cz, double radius, Paint paint) {
		for (int x = (int) -radius; x <= radius; x++) for (int z = (int) -radius; z <= radius; z++)
			if (Math.hypot(x, z) + Terrain.noise((cx + x) * 3, (cz + z) * 3) <= radius) {
				BlockState state = paint.at(x, z);
				if (state != null) on(cx + x, 0, cz + z, state);
			}
	}

	// ---------------------------------------------------------------- blocks that need a state

	public static BlockState leaves(Block block) { return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }
	public static BlockState stairs(Block block, Direction up) { return block.defaultBlockState().setValue(StairBlock.FACING, up); }
	public static BlockState eave(Block block, Direction up) { return stairs(block, up).setValue(StairBlock.HALF, Half.TOP); }
	public static BlockState topSlab(Block block) { return block.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP); }
	public static BlockState beam(Block log, Direction.Axis axis) { return log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis); }
	public static BlockState hanging(Block lantern) { return lantern.defaultBlockState().setValue(LanternBlock.HANGING, true); }

	public void door(int x, int y, int z, Block block, Direction front) {
		BlockState door = block.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite());
		put(x, y, z, door);
		put(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	/** Two blocks tall plants. */
	public void tall(int x, int y, int z, Block plant) {
		put(x, y, z, plant.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		put(x, y + 1, z, plant.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	// ---------------------------------------------------------------- things that are not blocks

	public void easel(int x, int y, int z, Direction towardsViewer, CanvasStyle style, String guide) {
		BlockState state = ModContent.EASEL.defaultBlockState().setValue(EaselBlock.FACING, towardsViewer);
		put(x, y, z, state);
		put(x, y + 1, z, Blocks.AIR);
		sights.add(new int[] {x, z, towardsViewer.getStepX(), towardsViewer.getStepZ()});
		EaselBlock.hang(level, at(x, y, z), state, style).fix(guide, false);
	}

	/** A canvas that hangs in the air over the ground of this place. */
	public void floating(double x, double z, Direction towardsViewer, CanvasStyle style, String guide) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		sights.add(new int[] {bx, bz, towardsViewer.getStepX(), towardsViewer.getStepZ()});
		var canvas = CanvasEntity.create(level, style, point(x, Terrain.ground(bx, bz) + 2.4, z), 0, towardsViewer.getOpposite().toYRot(), 0, false);
		level.addFreshEntity(canvas.fix(guide, true));
	}

	/** A wooden notice board, three blocks wide, with a text that every player reads in their language. */
	public void board(int x, int y, int z, Direction front, String key) {
		Direction side = front.getClockWise();
		sights.add(new int[] {x, z, front.getStepX(), front.getStepZ()});
		for (int i = -1; i <= 1; i++) {
			int bx = x + side.getStepX() * i, bz = z + side.getStepZ() * i;
			if (i != 0) put(bx, y, bz, Blocks.DARK_OAK_FENCE);
			for (int h = 1; h <= 2; h++) put(bx, y + h, bz, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis()));
			put(bx, y + 3, bz, Blocks.DARK_OAK_SLAB);
		}
		text(point(x + 0.5 + front.getStepX() * 0.52, y + (key.equals("valley") ? 1.42 : 1.62), z + 0.5 + front.getStepZ() * 0.52), front, Component.translatable("sign.witchcraft." + key), 1, 2.9f, "board." + key);
	}

	/** {@code at} is the middle of the last line, and {@code width} the blocks a line can take. */
	public Display.TextDisplay text(Vec3 at, Direction front, Component text, float size, float width, String tag) {
		var display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
		display.snapTo(at.x, at.y, at.z, front.toYRot(), 0);
		display.setText(text);
		display.setLineWidth((int) (width * 40 / size));
		display.setBackgroundColor(0);
		display.setFlags(Display.TextDisplay.FLAG_SHADOW);
		display.setBrightnessOverride(Brightness.FULL_BRIGHT);
		display.setTransformation(new Transformation(null, null, new Vector3f(size, size, size), null));
		display.addTag(tag);
		level.addFreshEntity(display);
		return display;
	}

	/** A block of any size that is not in the grid. {@code from} is its lowest corner, counted from {@code pivot}. */
	public Display.BlockDisplay prop(Vec3 pivot, BlockState state, Vector3f from, Vector3f size, String tag) {
		var display = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
		display.snapTo(pivot.x, pivot.y, pivot.z, 0, 0);
		display.setBlockState(state);
		display.setTransformation(new Transformation(from, null, size, null));
		display.addTag(tag);
		level.addFreshEntity(display);
		return display;
	}

	public static Transformation turned(Quaternionf turn, Vector3f from, Vector3f size) { return new Transformation(turn.transform(new Vector3f(from)), turn, size, null); }
}
