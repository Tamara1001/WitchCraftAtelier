package dev.tamara1001.witchcraft.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasItem;
import dev.tamara1001.witchcraft.client.draw.CanvasTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sheets are held like maps, with the real drawing on them. */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	@ModifyExpressionValue(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;has(Lnet/minecraft/core/component/DataComponentType;)Z"))
	private boolean witchcraft$holdLikeMap(boolean isMap, @Local(argsOnly = true) ItemStack stack) {
		return isMap || stack.getItem() instanceof CanvasItem;
	}

	@Inject(method = "renderMap", at = @At("HEAD"), cancellable = true)
	private void witchcraft$drawSheet(PoseStack poses, SubmitNodeCollector out, int light, ItemStack stack, CallbackInfo info) {
		if (!(stack.getItem() instanceof CanvasItem item)) return;
		info.cancel();
		var player = Minecraft.getInstance().player;
		// While it is raised in front of the eyes it is not in the hand.
		if (player != null && !player.level().getEntitiesOfClass(CanvasEntity.class, player.getBoundingBox().inflate(4), c -> c.heldBy(player)).isEmpty()) return;
		var sheet = CanvasTextures.ofItem(stack, player != null && player.getMainHandItem().getItem() == item).sheet;
		poses.mulPose(Axis.YP.rotationDegrees(180));
		poses.mulPose(Axis.ZP.rotationDegrees(180));
		float size = 0.19f * (0.8f + 0.35f * item.style.side()), w = size * item.style.unitWidth(), h = size * item.style.unitHeight();
		out.submitCustomGeometry(poses, RenderTypes.text(sheet), (pose, buffer) -> {
			buffer.addVertex(pose, -w, h, 0).setColor(-1).setUv(0, 1).setLight(light);
			buffer.addVertex(pose, w, h, 0).setColor(-1).setUv(1, 1).setLight(light);
			buffer.addVertex(pose, w, -h, 0).setColor(-1).setUv(1, 0).setLight(light);
			buffer.addVertex(pose, -w, -h, 0).setColor(-1).setUv(0, 0).setLight(light);
		});
	}
}
