package dev.tamara1001.witchcraft.client.mixin;

import dev.tamara1001.witchcraft.client.draw.DrawFocus;
import dev.tamara1001.witchcraft.client.fx.CameraShake;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the camera to the canvas while drawing, and shakes it when a spell hits hard. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow private Vec3 position;
	@Shadow private float xRot;
	@Shadow private float yRot;

	@Shadow protected abstract void setPosition(Vec3 position);
	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void witchcraft$focus(float partialTicks, CallbackInfo info) {
		var view = DrawFocus.update(position, yRot, xRot);
		if (view != null) {
			setRotation(view.yaw(), view.pitch());
			setPosition(view.at());
		}
		float shake = CameraShake.amount(partialTicks);
		if (shake > 0) setRotation(yRot + CameraShake.wave(0) * shake, xRot + CameraShake.wave(1) * shake);
	}
}
