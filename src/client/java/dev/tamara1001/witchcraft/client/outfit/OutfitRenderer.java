package dev.tamara1001.witchcraft.client.outfit;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.outfit.Outfit;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Draws the hat and the robe on whoever wears them, with the pose of the wearer, whatever changes it. */
public record OutfitRenderer(OutfitModel model, Identifier texture) implements ArmorRenderer {
	private static final ModelLayerLocation HAT = new ModelLayerLocation(WitchCraft.id("apprentice_hat"), "main");
	private static final ModelLayerLocation ROBE = new ModelLayerLocation(WitchCraft.id("apprentice_robe"), "main");

	public static void register() {
		ModelLayerRegistry.registerModelLayer(HAT, OutfitModel.Hat::layer);
		ModelLayerRegistry.registerModelLayer(ROBE, OutfitModel.Robe::layer);
		ArmorRenderer.register(c -> new OutfitRenderer(new OutfitModel.Hat(c.bakeLayer(HAT)), WitchCraft.id("textures/entity/apprentice_hat.png")), Outfit.HAT);
		ArmorRenderer.register(c -> new OutfitRenderer(new OutfitModel.Robe(c.bakeLayer(ROBE)), WitchCraft.id("textures/entity/apprentice_robe.png")), Outfit.ROBE);
		// The robe already has a cape: the one of the account would go through it.
		LivingEntityFeatureRenderEvents.ALLOW_CAPE_RENDER.register(state -> !state.chestEquipment.is(Outfit.ROBE));
	}

	@Override
	public void render(PoseStack poses, SubmitNodeCollector out, ItemStack stack, HumanoidRenderState state, EquipmentSlot slot, int light, HumanoidModel<HumanoidRenderState> wearer) {
		ArmorRenderer.submitTransformCopyingModel(wearer, state, model, state, true, out, poses, model.renderType(texture), light, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
	}
}
