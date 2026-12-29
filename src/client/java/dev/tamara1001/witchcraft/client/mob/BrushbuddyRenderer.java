package dev.tamara1001.witchcraft.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.mob.Brushbuddy;
import dev.tamara1001.witchcraft.mob.Brushbuddy.Mood;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Brushbuddy: five soft segments that move like a caterpillar, four stubby feet and a tail dipped in ink. */
public class BrushbuddyRenderer extends MobRenderer<Brushbuddy, BrushbuddyRenderer.State, BrushbuddyRenderer.Model> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(WitchCraft.id("brushbuddy"), "main");
	private static final Identifier TEXTURE = WitchCraft.id("textures/entity/brushbuddy.png");
	private static final int SEGMENTS = 5;

	public BrushbuddyRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.3f); }

	public static class State extends LivingEntityRenderState {
		Mood mood = Mood.IDLE;
	}

	@Override public State createRenderState() { return new State(); }
	@Override public Identifier getTextureLocation(State state) { return TEXTURE; }

	@Override
	public void extractRenderState(Brushbuddy buddy, State state, float partialTicks) {
		super.extractRenderState(buddy, state, partialTicks);
		state.mood = buddy.mood();
	}

	@Override
	protected void scale(State state, PoseStack poses) {
		float breath = Mth.sin(state.ageInTicks * 0.12f) * 0.015f, squash = state.mood == Mood.CELEBRATE ? Math.abs(Mth.sin(state.ageInTicks * 0.52f)) * 0.12f : 0;
		poses.scale(1 - squash * 0.5f, 1 + breath + squash, 1 - squash * 0.5f);
	}

	public static LayerDefinition layer() {
		var mesh = new MeshDefinition();
		var root = mesh.getRoot();
		var head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5f, -3.5f, -5, 7, 7, 6), PartPose.offset(0, 18.5f, -6));
		// Two tufts for ears.
		head.addOrReplaceChild("ears", CubeListBuilder.create().texOffs(26, 0).addBox(-3.5f, -5.5f, -2, 2, 2, 1).texOffs(26, 3).addBox(1.5f, -5.5f, -2, 2, 2, 1), PartPose.ZERO);
		for (int i = 0; i < SEGMENTS - 1; i++) {
			var segment = root.addOrReplaceChild("segment" + i, CubeListBuilder.create().texOffs(0, 13).addBox(-3, -3, -2, 6, 6, 5), PartPose.offset(0, 19, -4 + i * 4));
			if (i == 0 || i == 2) segment.addOrReplaceChild("feet", CubeListBuilder.create().texOffs(22, 13).addBox(-2.75f, 0, -1, 2, 2, 2).texOffs(22, 13).addBox(0.75f, 0, -1, 2, 2, 2), PartPose.offset(0, 3, 0));
		}
		var tail = root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 24).addBox(-2.5f, -2.5f, 0, 5, 5, 4), PartPose.offset(0, 18.5f, 11));
		tail.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(18, 24).addBox(-1.5f, -1.5f, 0, 3, 3, 3).texOffs(18, 30).addBox(-0.5f, -0.5f, 3, 1, 1, 2), PartPose.offset(0, 0, 4));
		return LayerDefinition.create(mesh, 48, 40);
	}

	public static class Model extends EntityModel<State> {
		private final ModelPart head, tail;
		private final ModelPart[] body = new ModelPart[SEGMENTS - 1];

		Model(ModelPart root) {
			super(root);
			head = root.getChild("head");
			tail = root.getChild("tail");
			for (int i = 0; i < body.length; i++) body[i] = root.getChild("segment" + i);
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			float t = s.ageInTicks, walk = Math.min(1, s.walkAnimationSpeed * 1.6f), step = s.walkAnimationPos * 0.9f;
			head.xRot = s.xRot * Mth.DEG_TO_RAD;
			head.yRot = s.yRot * Mth.DEG_TO_RAD * 0.8f;
			for (int i = 0; i < body.length; i++) wave(body[i], i + 1, step, walk);
			wave(tail, SEGMENTS, step, walk);
			tail.xRot += 0.35f + Mth.sin(t * 0.09f) * 0.12f;
			tail.yRot += Mth.sin(t * 0.13f) * 0.25f;
			switch (s.mood) {
				case AIRBORNE -> {
					// Paddles and curls, looking for the ground.
					for (int i = 0; i < body.length; i++) {
						body[i].x += Mth.sin(t * 0.9f + i) * 1.1f;
						body[i].zRot = Mth.sin(t * 0.9f + i) * 0.35f;
					}
					head.xRot = Mth.sin(t * 0.7f) * 0.4f - 0.3f;
					tail.yRot = Mth.sin(t * 1.1f) * 0.9f;
				}
				case SHAKE -> {
					float roll = Mth.sin(t * 2.2f) * 0.5f;
					head.zRot = roll;
					tail.zRot = -roll;
					for (int i = 0; i < body.length; i++) body[i].zRot = Mth.sin(t * 2.2f - i * 0.6f) * 0.5f;
				}
				case CELEBRATE -> {
					head.xRot = -0.45f;
					head.y -= 1.2f;
					tail.yRot = Mth.sin(t * 1.3f) * 0.9f;
					tail.xRot = 0.8f;
				}
				case FLEE -> {
					head.xRot = 0.25f;
					tail.xRot = -0.25f;
				}
				case CURIOUS -> {
					// Stands on its back half to see the paper.
					head.y -= 3;
					head.zRot = Mth.sin(t * 0.08f) * 0.3f;
					body[0].y -= 2.2f;
					body[0].xRot -= 0.35f;
					body[1].y -= 0.9f;
					body[1].xRot -= 0.25f;
				}
				default -> {}
			}
		}

		private static void wave(ModelPart part, int i, float step, float walk) {
			part.y -= Math.max(0, Mth.sin(step - i * 0.9f)) * 1.8f * walk;
			part.x += Mth.sin(step * 0.5f - i * 0.8f) * 0.5f * walk;
		}
	}
}
