package dev.tamara1001.witchcraft.client.mob;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Brushbuddy's body is a string of short segments that hangs from the hips, where the back feet are. Every frame the
 * string is laid again: forwards for the neck, that always ends upright, and backwards for the tail, that lies on the
 * ground. Positions come from adding up the segments, so the body bends for real and never comes apart.
 *
 * <p>Lengths are in model pixels, heights are measured from the ground and angles are in degrees unless noted.
 */
public class BrushbuddyModel extends EntityModel<BrushbuddyRenderer.State> {
	static final int NECK = 5, TAIL = 13;
	private static final float NECK_STEP = 2.4f, SHORT_NECK_STEP = 1.9f, TAIL_STEP = 2.6f, HIP_HEIGHT = 6.4f, HIP_Z = 3, TAIL_HEIGHT = 4.1f, GROUND = 24;
	/** Pitch of each neck segment, from the hips to the head: on four feet and standing on two. */
	private static final float[] ON_FOUR = {-14, -16, 24, 66, 88}, ON_TWO = {46, 76, 90, 90, 90};
	/** Uneven segments, so that the skin looks lumpy. */
	private static final float[] LUMPS = {0.1f, -0.1f, 0.22f, 0, 0.16f, -0.1f, 0.08f, 0.24f, -0.06f, 0.14f, -0.04f, 0.04f, -0.7f};

	private final ModelPart head, hat, hatMiddle, hatTip;
	private final ModelPart[] neck = new ModelPart[NECK], tail = new ModelPart[TAIL], eyes = new ModelPart[2], hands = new ModelPart[2], feet = new ModelPart[2];

	BrushbuddyModel(ModelPart root) {
		super(root);
		head = root.getChild("head");
		hat = head.getChild("hat");
		hatMiddle = hat.getChild("middle");
		hatTip = hatMiddle.getChild("tip");
		for (int i = 0; i < NECK; i++) neck[i] = root.getChild("neck" + i);
		for (int i = 0; i < TAIL; i++) tail[i] = root.getChild("tail" + i);
		for (int i = 0; i < 2; i++) {
			eyes[i] = head.getChild("eye" + i);
			hands[i] = root.getChild("hand" + i);
			feet[i] = root.getChild("foot" + i);
		}
	}

	// ---------------------------------------------------------------- cubes

	public static LayerDefinition layer() {
		var mesh = new MeshDefinition();
		var root = mesh.getRoot();
		// Wider towards the head, so that no edge of the neck catches the light from above.
		for (int i = 0; i < NECK; i++) segment(root, "neck" + i, i, -NECK_STEP - 0.8f, i * 0.05f - 0.25f);
		for (int i = 0; i < TAIL; i++) segment(root, "tail" + i, i + 1, -0.7f, LUMPS[i]);

		// Three crossed boxes make each piece look round.
		var head = root.addOrReplaceChild("head", CubeListBuilder.create()
			.texOffs(0, 12).addBox(-4, -7, -2.5f, 8, 8, 5).texOffs(26, 12).addBox(-2.5f, -7, -4, 5, 8, 8).texOffs(52, 12).addBox(-3.5f, -7, -3.5f, 7, 8, 7)
			.texOffs(80, 12).addBox(-3, -8, -2, 6, 1, 4).texOffs(100, 12).addBox(-2, -8, -3, 4, 1, 6), PartPose.ZERO);
		for (int i = 0; i < 2; i++) {
			int side = i * 2 - 1;
			head.addOrReplaceChild("eye" + i, CubeListBuilder.create().texOffs(100, 20).addBox(-3, -2, -1, 6, 4, 2).texOffs(32, 38).addBox(-2, -3, -1, 4, 6, 2), PartPose.offset(side * 2.15f, -3.9f, -3.9f).withScale(0.47f));
			limb(root, "hand" + i);
			limb(root, "foot" + i);
		}
		// The hat: a cone in steps, in three pieces so that it can sway.
		var hat = head.addOrReplaceChild("hat", CubeListBuilder.create()
			.texOffs(0, 28).addBox(-4, -1.5f, -4, 8, 1.5f, 8).texOffs(32, 28).addBox(-3.5f, -3, -3.5f, 7, 1.5f, 7).texOffs(60, 28).addBox(-3, -4.5f, -3, 6, 1.5f, 6)
			.texOffs(88, 20).addBox(-0.6f, -2.9f, -4.1f, 1.2f, 1.2f, 0.7f), PartPose.offset(0, -7.2f, 0));
		var middle = hat.addOrReplaceChild("middle", CubeListBuilder.create()
			.texOffs(84, 28).addBox(-2.5f, -1.4f, -2.5f, 5, 1.5f, 5).texOffs(104, 28).addBox(-2, -2.9f, -2, 4, 1.5f, 4), PartPose.offset(0, -4.5f, 0));
		middle.addOrReplaceChild("tip", CubeListBuilder.create()
			.texOffs(0, 38).addBox(-1.5f, -1.4f, -1.5f, 3, 1.5f, 3).texOffs(12, 38).addBox(-1, -2.9f, -1, 2, 1.5f, 2).texOffs(20, 38).addBox(-0.5f, -4.2f, -0.5f, 1, 1.3f, 1), PartPose.offset(0, -2.9f, 0));
		return LayerDefinition.create(mesh, 128, 64);
	}

	private static void segment(PartDefinition root, String name, int i, float from, float grow) {
		int second = i % 2 * 64;
		var lump = new CubeDeformation(grow, grow, 0);
		root.addOrReplaceChild(name, CubeListBuilder.create()
			.texOffs(second, 0).addBox(-4, -2.5f, from, 8, 5, 4, lump)
			.texOffs(second + 24, 0).addBox(-2.5f, -4, from, 5, 8, 4, lump)
			.texOffs(second + 42, 0).addBox(-3.5f, -3.5f, from, 7, 7, 4, lump), PartPose.ZERO);
	}

	/** Hangs from its shoulder and ends in three dark claws. */
	private static void limb(PartDefinition root, String name) {
		var cubes = CubeListBuilder.create().texOffs(120, 12).addBox(-1, 0, -1, 2, 5, 2, new CubeDeformation(0.15f, 0, 0.15f));
		for (int i = -1; i < 2; i++) cubes.texOffs(80, 20).addBox(i * 0.85f - 0.35f, 4.25f, -2 + Math.abs(i) * 0.3f, 0.7f, 0.8f, 1.6f);
		root.addOrReplaceChild(name, cubes, PartPose.ZERO);
	}

	// ---------------------------------------------------------------- pose

	@Override
	public void setupAnim(BrushbuddyRenderer.State s) {
		super.setupAnim(s);
		float t = s.ageInTicks, walk = Math.min(1, s.walkAnimationSpeed * 2.2f) * (1 - s.air), crawl = s.walkAnimationPos * 0.85f;
		float two = Mth.clamp(s.stand, 0, 1);
		two = two * two * (3 - 2 * two);
		float shiver = s.fright * Mth.sin(t * 2.6f), shakeOff = s.shake * Mth.sin(t * 1.5f);
		float humps = walk * Mth.lerp(s.fright, 4.4f, 5.2f);
		float hip = HIP_HEIGHT + hump(crawl, 0, humps) * 0.45f + s.shake * Math.abs(Mth.sin(t * 1.5f)) * 0.5f;

		// Neck: from the hips to the head, that looks to the front.
		float lookYaw = s.yRot * 0.9f * (1 - s.air) + shakeOff * 34, lookPitch = Mth.clamp(s.xRot, -28, 25) * (1 - s.air * 0.6f);
		float x = shiver * 0.25f, height = hip, z = HIP_Z;
		float step = Mth.lerp(two, SHORT_NECK_STEP, NECK_STEP), handX = 0, handHeight = 0, handZ = 0, footZ = 0;
		for (int i = 0; i < NECK; i++) {
			float along = (i + 1f) / NECK;
			float pitch = Mth.lerp(two, ON_FOUR[i], ON_TWO[i]);
			pitch += Mth.sin(crawl * 0.9f - i * 0.9f) * 9 * walk * (1 - along * 0.6f) + Mth.sin(t * 0.1f) * 1.5f * two;
			// Scared it ducks, flying it goes straight like a rolling pin, curious it leans over the paper.
			pitch -= s.fright * 16 * along + s.curious * two * 8 * along;
			pitch = Mth.lerp(s.air, pitch, 14 * along + Mth.sin(t * 0.7f + i) * 14);
			float yaw = lookYaw * along * along + shiver * 3 + Mth.sin(t * 0.8f - i * 0.8f) * 12 * s.air;
			if (i == 2) footZ = z;
			if (i == 3) {
				handX = x;
				handHeight = height;
				handZ = z;
			}
			place(neck[i], x, height, z, -pitch, yaw);
			float flat = step * cos(pitch);
			x -= flat * sin(yaw);
			z -= flat * cos(yaw);
			height += step * sin(pitch);
		}
		place(head, x, height, z, lookPitch * 0.8f + s.fright * 10 - s.happy * 14 + s.curious * 7 - s.air * (20 + Mth.sin(t * 0.7f) * 14), lookYaw);
		head.zRot = (Mth.sin(t * 0.12f) * 20 * s.curious + shakeOff * 12 + Mth.sin(t * 1.05f) * 9 * s.happy) * Mth.DEG_TO_RAD;

		// Tail: rests on the ground and a hump runs through it towards the head at every step.
		x = shiver * 0.25f;
		z = HIP_Z;
		height = hip;
		float curl = (1 - walk) * (1 - s.air) * (1 - s.fright) * (62 + Mth.sin(t * 0.045f) * 14);
		for (int i = 0; i < TAIL; i++) {
			float along = (i + 1f) / TAIL, from = (i + 1) * TAIL_STEP;
			float settle = Math.min(1, from / 7);
			float next = Mth.lerp(settle * settle * (3 - 2 * settle), hip, TAIL_HEIGHT) + hump(crawl, from, humps) * (1 - along * 0.35f);
			next += s.happy * along * along * 7 + Mth.sin(t * 0.07f) * 0.8f * along * along * (1 - walk) + 0.8f * along * along * (1 - walk);
			next = Mth.lerp(s.air, next, HIP_HEIGHT + Mth.sin(t * 0.7f - i * 0.6f) * 2.2f * along);
			float pitch = (float) Math.asin(Mth.clamp((next - height) / TAIL_STEP, -0.9f, 0.9f)) * Mth.RAD_TO_DEG;
			float yaw = curl * along + s.turn * along + Mth.sin(crawl * 0.7f + i * 0.55f) * 9 * walk + shiver * 4 * along
				+ Mth.sin(t * 1.15f - i * 0.35f) * 34 * along * s.happy + Mth.sin(t * 1.5f - i * 0.6f) * 26 * along * s.shake + Mth.sin(t * 0.8f - i * 0.5f) * 16 * along * s.air;
			place(tail[i], x, height, z, pitch, yaw);
			float flat = TAIL_STEP * cos(pitch);
			x += flat * sin(yaw);
			z += flat * cos(yaw);
			height += TAIL_STEP * sin(pitch);
		}

		// The front feet turn into little hands when it stands.
		for (int i = 0; i < 2; i++) {
			int side = i * 2 - 1;
			float swing = Mth.sin(crawl * 1.7f + i * Mth.PI) * 38 * walk, paddle = Mth.sin(t * 1.3f + i * Mth.PI) * 55 * s.air;
			float lift = Math.max(0, Mth.cos(crawl * 1.7f + i * Mth.PI)) * 0.9f * walk;
			float airborne = s.air * 1.5f;
			place(feet[i], side * 2.4f, 5 + lift + airborne, HIP_Z - 0.6f, swing + paddle, 0);
			float fidget = Mth.sin(t * 0.16f + i * 1.3f) * 7;
			float reach = Mth.lerp(s.happy, -62 + fidget - s.curious * 14, -128 + Mth.sin(t * 1.05f + i) * 22);
			place(hands[i], Mth.lerp(two, side * 2.4f, handX + side * 2.5f), Mth.lerp(two, 5 + lift + airborne, handHeight + 0.6f), Mth.lerp(two, footZ, handZ - 1.6f),
				Mth.lerp(two, paddle - swing, reach), side * two * -8);
			hands[i].zRot = side * 34 * s.happy * two * Mth.DEG_TO_RAD;
		}

		// Eyes: a blink now and then, wide open when something calls its attention.
		float blink = (t + s.seed * 7) % 83 < 3 || (t + s.seed * 7) % 211 < 3 ? 0.12f : 1, wide = 1 + 0.16f * Math.max(s.curious, s.fright);
		for (var eye : eyes) {
			eye.xScale *= wide;
			eye.yScale *= wide * Mth.lerp(s.happy, blink, Math.min(blink, 0.75f));
		}
		float sway = Mth.sin(t * 0.09f) * 2 + walk * Mth.sin(crawl * 1.7f) * 6 + s.happy * Mth.sin(t * 1.05f + 1) * 14 + shakeOff * 20;
		hat.xRot = -7 * Mth.DEG_TO_RAD;
		hatMiddle.xRot = (-4 - walk * 6 - s.fright * 10) * Mth.DEG_TO_RAD;
		hatTip.xRot = (-6 - walk * 10 - s.fright * 14) * Mth.DEG_TO_RAD;
		hatMiddle.zRot = sway * 0.5f * Mth.DEG_TO_RAD;
		hatTip.zRot = sway * Mth.DEG_TO_RAD;
	}

	/** Height that the crawling wave adds at a distance from the hips. It travels from the end of the tail to the head. */
	private static float hump(float phase, float from, float size) {
		float wave = Math.max(0, Mth.sin(phase + from * 0.24f));
		return size * wave * wave;
	}

	private static void place(ModelPart part, float x, float height, float z, float xRot, float yRot) {
		part.setPos(x, GROUND - height, z);
		part.setRotation(xRot * Mth.DEG_TO_RAD, yRot * Mth.DEG_TO_RAD, 0);
	}

	private static float sin(float degrees) { return Mth.sin(degrees * Mth.DEG_TO_RAD); }
	private static float cos(float degrees) { return Mth.cos(degrees * Mth.DEG_TO_RAD); }
}
