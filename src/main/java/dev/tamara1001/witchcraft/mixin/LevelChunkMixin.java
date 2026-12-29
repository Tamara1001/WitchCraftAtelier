package dev.tamara1001.witchcraft.mixin;

import dev.tamara1001.witchcraft.world.AtelierData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Remembers what every changed block was, so the map can be restored no matter what broke it. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	@Shadow @Final private Level level;

	@Inject(method = "setBlockState", at = @At("RETURN"))
	private void witchcraft$remember(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> info) {
		if (info.getReturnValue() != null && level instanceof ServerLevel server && server.getServer().isSameThread())
			AtelierData.of(server).onChange(pos, info.getReturnValue());
	}
}
