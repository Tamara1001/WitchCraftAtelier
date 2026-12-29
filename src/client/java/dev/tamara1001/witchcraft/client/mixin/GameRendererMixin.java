package dev.tamara1001.witchcraft.client.mixin;

import dev.tamara1001.witchcraft.client.draw.DrawFocus;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The hand would float in front of the paper while the camera is away from the player. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void witchcraft$hideHand(CallbackInfo info) {
		if (DrawFocus.active()) info.cancel();
	}
}
