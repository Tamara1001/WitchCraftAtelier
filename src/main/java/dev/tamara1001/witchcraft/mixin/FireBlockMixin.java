package dev.tamara1001.witchcraft.mixin;

import dev.tamara1001.witchcraft.world.SpellFires;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fire lit by a spell spreads and dies by the rules of {@link SpellFires}. */
@Mixin(FireBlock.class)
abstract class FireBlockMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void witchcraft$keepToSpells(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (SpellFires.owns(level, pos)) info.cancel();
	}
}
