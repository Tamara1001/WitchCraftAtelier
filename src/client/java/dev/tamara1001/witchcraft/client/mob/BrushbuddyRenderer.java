package dev.tamara1001.witchcraft.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.mob.Brushbuddy;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** Draws Brushbuddy: {@link BrushbuddyModel} does the posing, from the blended moods the creature keeps on the client. */
public class BrushbuddyRenderer extends MobRenderer<Brushbuddy, BrushbuddyRenderer.State, BrushbuddyModel> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(WitchCraft.id("brushbuddy"), "main");
	private static final Identifier TEXTURE = WitchCraft.id("textures/entity/brushbuddy.png");
	private static final float SCALE = 0.62f;

	public BrushbuddyRenderer(EntityRendererProvider.Context context) { super(context, new BrushbuddyModel(context.bakeLayer(LAYER)), 0.32f); }

	public static LayerDefinition layer() { return BrushbuddyModel.layer(); }

	/** Every mood goes from 0 to 1, so that one turns into another without jumps. */
	public static class State extends LivingEntityRenderState {
		public float stand, curious, happy, fright, air, shake, turn;
		public int seed;
	}

	@Override public State createRenderState() { return new State(); }
	@Override public Identifier getTextureLocation(State state) { return TEXTURE; }

	@Override
	public void extractRenderState(Brushbuddy buddy, State state, float partialTicks) {
		super.extractRenderState(buddy, state, partialTicks);
		var pose = buddy.pose;
		state.stand = pose.stand(partialTicks);
		state.curious = pose.curious(partialTicks);
		state.happy = pose.happy(partialTicks);
		state.fright = pose.fright(partialTicks);
		state.air = pose.air(partialTicks);
		state.shake = pose.shake(partialTicks);
		state.turn = pose.turn(partialTicks);
		state.seed = buddy.getId();
	}

	@Override protected void scale(State state, PoseStack poses) { poses.scale(SCALE, SCALE, SCALE); }

	/** The tail and the hat stick out of the hit box. */
	@Override protected AABB getBoundingBoxForCulling(Brushbuddy buddy) { return super.getBoundingBoxForCulling(buddy).inflate(1.4, 0.7, 1.4); }
}
