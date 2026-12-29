package dev.tamara1001.witchcraft.client.mixin;

import dev.tamara1001.witchcraft.client.draw.DrawScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The hotbar and the crosshair make room for the drawing tools. */
@Mixin(Hud.class)
abstract class HudMixin {
	@Inject(method = "isHidden", at = @At("HEAD"), cancellable = true)
	private void witchcraft$hideWhileDrawing(CallbackInfoReturnable<Boolean> info) {
		if (Minecraft.getInstance().gui.screen() instanceof DrawScreen) info.setReturnValue(true);
	}
}
