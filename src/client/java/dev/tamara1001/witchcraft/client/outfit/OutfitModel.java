package dev.tamara1001.witchcraft.client.outfit;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/**
 * The clothes of an apprentice. The main parts have the names of the ones of the player, whose pose is copied before
 * {@link #setupAnim}; here only the cloth moves. That is why it must not reset the pose.
 */
abstract class OutfitModel extends Model<HumanoidRenderState> {
	OutfitModel(ModelPart root) { super(root, RenderTypes::entityCutout); }

	/** Degrees that the air pushes the cloth back, the same numbers that move a cape. */
	static float push(HumanoidRenderState s) { return s instanceof AvatarRenderState a ? Mth.clamp(a.capeLean * 0.5f + a.capeFlap, -4, 85) : Math.min(1, s.walkAnimationSpeed) * 25; }
	static float sideways(HumanoidRenderState s) { return s instanceof AvatarRenderState a ? a.capeLean2 : 0; }
	static float walk(HumanoidRenderState s) { return Math.min(1, s.walkAnimationSpeed); }

	private static PartPose tilted(float x, float y, float z, float xDegrees, float yDegrees, float zDegrees) {
		return PartPose.offsetAndRotation(x, y, z, xDegrees * Mth.DEG_TO_RAD, yDegrees * Mth.DEG_TO_RAD, zDegrees * Mth.DEG_TO_RAD);
	}

	private static MeshDefinition body(PartDefinition[] parts) {
		var mesh = new MeshDefinition();
		String[] names = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
		for (int i = 0; i < names.length; i++) parts[i] = mesh.getRoot().addOrReplaceChild(names[i], CubeListBuilder.create(), PartPose.ZERO);
		return mesh;
	}

	/** A pointed hat with a wide brim that droops and a tip that gives up and falls back. */
	static final class Hat extends OutfitModel {
		private static final float[] BEND = {-10, -20, -30, -34}, LEAN = {3, 6, 10, 8};
		private final ModelPart[] crown = new ModelPart[4], brim = new ModelPart[4];
		private final ModelPart charm;

		Hat(ModelPart root) {
			super(root);
			ModelPart part = root.getChild("head").getChild("apprentice_hat");
			for (int i = 0; i < brim.length; i++) brim[i] = part.getChild("brim" + i);
			for (int i = 0; i < crown.length; i++) part = crown[i] = part.getChild("crown" + i);
			charm = part.getChild("charm");
		}

		static LayerDefinition layer() {
			var parts = new PartDefinition[6];
			var mesh = body(parts);
			var hat = parts[0].addOrReplaceChild("apprentice_hat", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-6, -0.5f, -6, 12, 1, 12)
				.texOffs(0, 13).addBox(-5, -4.5f, -5, 10, 4, 10)
				.texOffs(48, 0).addBox(-5, -2.2f, -5, 10, 2, 10, new CubeDeformation(0.3f, 0, 0.3f))
				// A golden nib pinned to the band.
				.texOffs(88, 0).addBox(2, -4.2f, -5.9f, 2, 3, 1).texOffs(88, 4).addBox(2.5f, -1.2f, -5.9f, 1, 1, 1), tilted(0, -6, 0, -5, 0, 2));
			// Four flaps leave the corners cut, which makes the brim look round.
			hat.addOrReplaceChild("brim0", CubeListBuilder.create().texOffs(0, 27).addBox(-5, -0.5f, -3.4f, 10, 1, 4), PartPose.offset(0, 0, -6));
			hat.addOrReplaceChild("brim1", CubeListBuilder.create().texOffs(0, 32).addBox(-5, -0.5f, -0.6f, 10, 1, 4), PartPose.offset(0, 0, 6));
			hat.addOrReplaceChild("brim2", CubeListBuilder.create().texOffs(28, 27).addBox(-3.4f, -0.5f, -5, 4, 1, 10), PartPose.offset(-6, 0, 0));
			hat.addOrReplaceChild("brim3", CubeListBuilder.create().texOffs(56, 27).addBox(-0.6f, -0.5f, -5, 4, 1, 10), PartPose.offset(6, 0, 0));
			var part = hat.addOrReplaceChild("crown0", CubeListBuilder.create().texOffs(40, 13).addBox(-4, -3.5f, -4, 8, 4, 8), PartPose.offset(0, -4.5f, 0));
			part = part.addOrReplaceChild("crown1", CubeListBuilder.create().texOffs(72, 13).addBox(-3, -3.5f, -3, 6, 4, 6), PartPose.offset(0, -3.3f, 0));
			part = part.addOrReplaceChild("crown2", CubeListBuilder.create().texOffs(96, 13).addBox(-2, -3.5f, -2, 4, 4, 4), PartPose.offset(0, -3.2f, 0));
			part = part.addOrReplaceChild("crown3", CubeListBuilder.create().texOffs(112, 13).addBox(-1, -3.2f, -1, 2, 4, 2), PartPose.offset(0, -3.2f, 0));
			part.addOrReplaceChild("charm", CubeListBuilder.create().texOffs(96, 0).addBox(-0.5f, 0, -0.5f, 1, 2, 1).texOffs(100, 0).addBox(-1, 2, -0.5f, 2, 2, 1), PartPose.offset(0, -2.8f, 0));
			return LayerDefinition.create(mesh, 128, 64);
		}

		@Override
		public void setupAnim(HumanoidRenderState s) {
			float t = s.ageInTicks, push = push(s), walk = walk(s), step = s.walkAnimationPos * 0.6662f, x = 0, z = 0;
			for (int i = 0; i < crown.length; i++) {
				crown[i].xRot = (BEND[i] - push * 0.1f * i - Math.abs(Mth.sin(step - i * 0.4f)) * 5 * walk * i + Mth.sin(t * 0.07f - i * 0.7f) * 1.5f * i) * Mth.DEG_TO_RAD;
				crown[i].zRot = (LEAN[i] + sideways(s) * 0.12f * i + Mth.sin(step - i * 0.5f) * 3 * walk * i) * Mth.DEG_TO_RAD;
				x += crown[i].xRot;
				z += crown[i].zRot;
			}
			// The charm hangs straight down whatever the tip does.
			charm.xRot = -x - s.xRot * Mth.DEG_TO_RAD + Mth.sin(t * 0.11f) * 0.08f - push * 0.008f;
			charm.zRot = -z + Mth.sin(step) * 0.25f * walk;
			float flap = Mth.sin(step * 2) * 5 * walk + Mth.sin(t * 0.08f);
			brim[0].xRot = (12 + flap * 0.6f - push * 0.12f) * Mth.DEG_TO_RAD;
			brim[1].xRot = (-20 - flap) * Mth.DEG_TO_RAD;
			brim[2].zRot = (-16 - flap) * Mth.DEG_TO_RAD;
			brim[3].zRot = (16 + flap) * Mth.DEG_TO_RAD;
		}
	}

	/** Short mantle, wide sleeves, a coat open at the front and a cape made of four strips that follow each other. */
	static final class Robe extends OutfitModel {
		private final ModelPart body, rightLeg, leftLeg;
		private final ModelPart[] cape = new ModelPart[4], front = new ModelPart[2], side = new ModelPart[2];

		Robe(ModelPart root) {
			super(root);
			body = root.getChild("body");
			rightLeg = root.getChild("right_leg");
			leftLeg = root.getChild("left_leg");
			ModelPart part = body;
			for (int i = 0; i < cape.length; i++) part = cape[i] = part.getChild("strip" + i);
			for (int i = 0; i < 2; i++) {
				front[i] = body.getChild("front" + i);
				side[i] = body.getChild("side" + i);
			}
		}

		static LayerDefinition layer() {
			var parts = new PartDefinition[6];
			var mesh = body(parts);
			var body = parts[1];
			body.addOrReplaceChild("coat", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4, 0, -2, 8, 12, 4, new CubeDeformation(0.42f))
				// Belt.
				.texOffs(0, 16).addBox(-4, 9.5f, -2, 8, 2, 4, new CubeDeformation(0.62f, 0, 0.62f))
				// Mantle over the chest and its raised collar, open at the front.
				.texOffs(24, 0).addBox(-4.5f, -0.6f, -3, 9, 5, 6, new CubeDeformation(0.05f))
				.texOffs(54, 0).addBox(-4.5f, -2.2f, 1.6f, 9, 3, 1)
				.texOffs(74, 0).addBox(-4.9f, -2, -1.4f, 1, 3, 4).texOffs(84, 0).addBox(3.9f, -2, -1.4f, 1, 3, 4)
				// Clasp: a golden drop of ink.
				.texOffs(94, 0).addBox(-1, 0.6f, -3.8f, 2, 2, 1).texOffs(100, 0).addBox(-0.5f, 2.6f, -3.7f, 1, 2, 1), PartPose.ZERO);
			for (int i = 0; i < 2; i++) {
				boolean left = i == 1;
				var arm = CubeListBuilder.create().mirror(left);
				float x = left ? -1 : -3;
				arm.texOffs(0, 24).addBox(x, -2, -2, 4, 8, 4, new CubeDeformation(0.35f))
					// The sleeve opens towards the hand.
					.texOffs(16, 24).addBox(x, 4.4f, -2, 4, 4, 4, new CubeDeformation(0.8f, 0, 0.8f))
					.texOffs(32, 24).addBox(x, 7.6f, -2, 4, 1, 4, new CubeDeformation(0.95f, 0, 0.95f))
					.texOffs(48, 24).addBox(x, -2.5f, -2, 4, 5, 4, new CubeDeformation(0.6f, 0, 0.85f));
				parts[2 + i].addOrReplaceChild("sleeve" + i, arm, PartPose.ZERO);
				float edge = left ? 0.35f : -4.35f;
				body.addOrReplaceChild("front" + i, CubeListBuilder.create().mirror(left).texOffs(64, 24).addBox(edge, 0, -0.5f, 4, 9, 1), PartPose.offset(0, 11, -2.3f));
				body.addOrReplaceChild("side" + i, CubeListBuilder.create().mirror(left).texOffs(74, 24).addBox(-0.5f, 0, -2.5f, 1, 9, 5), PartPose.offset(left ? 4.4f : -4.4f, 11, 0));
			}
			// Each strip hangs from the one above and is a bit wider.
			var strip = body.addOrReplaceChild("strip0", CubeListBuilder.create().texOffs(0, 40).addBox(-5, 0, 0, 10, 5, 1), PartPose.offset(0, 0.4f, 2.7f));
			strip = strip.addOrReplaceChild("strip1", CubeListBuilder.create().texOffs(22, 40).addBox(-5.5f, -0.1f, 0, 11, 5.1f, 1), PartPose.offset(0, 4.9f, 0.02f));
			strip = strip.addOrReplaceChild("strip2", CubeListBuilder.create().texOffs(46, 40).addBox(-6, -0.1f, 0, 12, 5.1f, 1), PartPose.offset(0, 4.9f, 0.02f));
			strip.addOrReplaceChild("strip3", CubeListBuilder.create().texOffs(72, 40).addBox(-6.5f, -0.1f, 0, 13, 6.1f, 1), PartPose.offset(0, 4.9f, 0.02f));
			return LayerDefinition.create(mesh, 128, 64);
		}

		@Override
		public void setupAnim(HumanoidRenderState s) {
			float t = s.ageInTicks, walk = walk(s), step = s.walkAnimationPos * 0.6662f, push = push(s);
			float right = rightLeg.xRot - body.xRot, left = leftLeg.xRot - body.xRot;
			// The panels open with the leg that comes forward, and the cape gives way to the one that goes back.
			front[0].xRot = Math.min(-0.04f, right * 0.85f) - 0.02f;
			front[1].xRot = Math.min(-0.04f, left * 0.85f) - 0.02f;
			float sway = Mth.sin(t * 0.06f) * 0.015f;
			front[0].zRot = 0.05f + sway;
			front[1].zRot = -0.05f + sway;
			side[0].xRot = right * 0.45f;
			side[1].xRot = left * 0.45f;
			side[0].zRot = 0.1f + walk * 0.08f;
			side[1].zRot = -side[0].zRot;
			float behind = Math.max(0, Math.max(right, left)) * Mth.RAD_TO_DEG * 0.7f;
			float total = Math.max(6 + push, behind + 6);
			// Most of the bend is near the shoulders, and a wave runs down the cloth.
			float[] share = {0.55f, 0.27f, 0.12f, 0.06f};
			for (int i = 0; i < cape.length; i++) {
				float wave = Mth.sin(step * 2 - i * 1.1f) * 7 * walk + Mth.sin(t * 0.08f - i * 0.9f) * 1.6f;
				cape[i].xRot = (total * share[i] + (i == 0 ? Math.max(0, wave) * 0.4f : wave)) * Mth.DEG_TO_RAD;
				cape[i].zRot = (sideways(s) * 0.12f + Mth.sin(step - i * 0.6f) * 1.5f * walk) * Mth.DEG_TO_RAD;
			}
		}
	}
}
