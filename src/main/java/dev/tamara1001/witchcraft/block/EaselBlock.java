package dev.tamara1001.witchcraft.block;

import com.mojang.serialization.MapCodec;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasInk;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.canvas.CanvasStyle;
import dev.tamara1001.witchcraft.canvas.PenItem;
import dev.tamara1001.witchcraft.net.OpenDrawPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A stand for a canvas. It faces whoever draws, and the spell leaves through its back. */
public class EaselBlock extends HorizontalDirectionalBlock {
	private static final MapCodec<EaselBlock> CODEC = simpleCodec(EaselBlock::new);
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 16, 15);

	public EaselBlock(Properties properties) { super(properties); }

	@Override protected MapCodec<EaselBlock> codec() { return CODEC; }
	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
	@Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }

	/** Spells look for blocks with an empty context, and they must not hit the easel they come from. */
	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return context == CollisionContext.empty() ? Shapes.empty() : SHAPE;
	}

	@Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!(stack.getItem() instanceof CanvasItem) || !level.getEntitiesOfClass(CanvasEntity.class, new AABB(pos).expandTowards(0, 1, 0)).isEmpty())
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level instanceof ServerLevel server) hang(server, pos, state, stack, player);
		return InteractionResult.SUCCESS;
	}

	/** Anything else on the easel draws on what it holds, or hangs the sheet of the other hand. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		var canvases = level.getEntitiesOfClass(CanvasEntity.class, new AABB(pos).expandTowards(0, 1, 0));
		if (canvases.isEmpty()) {
			ItemStack sheet = CanvasItem.inHands(player);
			if (sheet.isEmpty()) return InteractionResult.PASS;
			if (level instanceof ServerLevel server) hang(server, pos, state, sheet, player);
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer artist && PenItem.ready(artist)) ServerPlayNetworking.send(artist, new OpenDrawPayload(canvases.getFirst().getId()));
		return InteractionResult.SUCCESS;
	}

	private static void hang(ServerLevel level, BlockPos pos, BlockState state, ItemStack sheet, Player player) {
		hang(level, pos, state, ((CanvasItem) sheet.getItem()).style).readItem(sheet);
		sheet.consume(1, player);
	}

	/** Puts a canvas on the easel, slightly leaning back. */
	public static CanvasEntity hang(ServerLevel level, BlockPos pos, BlockState state, CanvasStyle style) {
		Direction facing = state.getValue(FACING);
		Vec3 at = Vec3.atBottomCenterOf(pos).add(facing.getStepX() * 0.12, 0.82 + style.height / 2, facing.getStepZ() * 0.12);
		var canvas = CanvasEntity.create(level, style, at, 8, facing.getOpposite().toYRot(), 0, false);
		canvas.setPages(CanvasInk.BLANK);
		level.addFreshEntity(canvas);
		return canvas;
	}
}
