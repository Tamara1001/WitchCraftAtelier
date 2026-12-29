package dev.tamara1001.witchcraft.challenge;

import com.mojang.math.Transformation;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Something big that turns smoothly: the wheel of the cistern and the sails of the mill. It has inertia. */
final class Wheel {
	private record Part(BlockState state, Vector3f from, Vector3f size, float turn) {}

	private static final float DRAG = 0.985f;

	private final Site site;
	private final String tag;
	private final Vec3 pivot;
	/** Turns around the x axis if true, around z if not. */
	private final boolean alongX;
	/** Speed it always keeps, in radians per tick. */
	private final float breeze;
	private final List<Part> parts = new ArrayList<>();
	private final List<Display.BlockDisplay> pieces = new ArrayList<>();
	private float speed, target, angle;

	Wheel(Site site, String tag, Vec3 pivot, boolean alongX, float breeze) {
		this.site = site;
		this.tag = tag;
		this.pivot = pivot;
		this.alongX = alongX;
		this.breeze = speed = breeze;
		if (alongX) waterwheel();
		else sails();
	}

	/** Parts are drawn in the plane x-y, as if it turned around z. */
	private void waterwheel() {
		BlockState wood = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), dark = Blocks.DARK_OAK_PLANKS.defaultBlockState(), axle = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
		// The axle ends inside the posts and is thin enough to turn there without showing its corners.
		parts.add(new Part(axle, new Vector3f(-0.3f, -0.3f, -2), new Vector3f(0.6f, 0.6f, 4), 0));
		parts.add(new Part(axle, new Vector3f(-0.45f, -0.45f, -1.1f), new Vector3f(0.9f, 0.9f, 2.2f), 0));
		for (int i = 0; i < 8; i++) {
			float a = (float) Math.PI / 4 * i;
			// Planks meet at the corners of the rim. One in two is thinner, so no two faces share a plane and flicker.
			float inset = i % 2 == 0 ? 0.02f : 0.05f;
			for (float z : new float[] {-0.95f, 0.7f}) {
				parts.add(new Part(wood, new Vector3f(-0.13f, 0.4f, z), new Vector3f(0.26f, 2.3f, 0.25f), a));
				parts.add(new Part(dark, new Vector3f(-1.09f, 2.3f, z + inset), new Vector3f(2.18f, 0.33f, 0.25f - 2 * inset), a));
			}
			// The paddles fit between the two rims.
			parts.add(new Part(dark, new Vector3f(-0.1f, 2.05f, -0.7f), new Vector3f(0.2f, 1.0f, 1.4f), a));
		}
	}

	private void sails() {
		BlockState spar = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
		parts.add(new Part(Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), new Vector3f(-0.6f, -0.6f, -0.7f), new Vector3f(1.2f, 1.2f, 2.4f), 0));
		parts.add(new Part(Blocks.CUT_COPPER.waxed().unaffected().defaultBlockState(), new Vector3f(-0.35f, -0.35f, -1.1f), new Vector3f(0.7f, 0.7f, 0.5f), 0));
		for (int i = 0; i < 4; i++) {
			float a = (float) Math.PI / 2 * i;
			for (int k = 0; k < 4; k++) parts.add(new Part(spar, new Vector3f(-0.18f, 0.4f + 1.9f * k, -0.2f), new Vector3f(0.36f, 1.9f, 0.36f), a));
			for (int k = 0; k < 6; k++) {
				BlockState cloth = Blocks.WOOL.pick(k == 5 || k == 0 ? i % 2 == 0 ? DyeColor.RED : DyeColor.YELLOW : DyeColor.WHITE).defaultBlockState();
				for (int w = 0; w < 2; w++) parts.add(new Part(cloth, new Vector3f(0.18f + w, 1.7f + k, -0.02f), new Vector3f(1, 1, 0.08f), a));
			}
			for (int k = 0; k < 4; k++) parts.add(new Part(spar, new Vector3f(-0.1f, 1.62f + 2 * k, -0.1f), new Vector3f(2.35f, 0.12f, 0.12f), a));
		}
	}

	/** Leaves the wheel in the world. The builder calls it once. */
	void build() {
		for (int i = 0; i < parts.size(); i++) pieces.add(site.prop(pivot, parts.get(i).state, new Vector3f(), new Vector3f(1), tag));
		for (int i = 0; i < parts.size(); i++) pieces.get(i).addTag(tag + "." + i);
		place(0);
	}

	void push(float target) { this.target = target; }

	/** Moves the spin towards what it is being pushed to. */
	void tick() {
		float wanted = Math.max(breeze, target);
		speed = wanted > speed ? speed + (wanted - speed) * 0.05f : Math.max(wanted, speed * DRAG);
		if (speed < 0.002f) return;
		angle = (angle + speed) % ((float) Math.PI * 2);
		int every = speed > 0.05f ? 2 : 4;
		if (site.level.getGameTime() % every == 0) place(every);
	}

	float speed() { return speed; }

	private void place(int ticks) {
		if (!find()) return;
		for (int i = 0; i < parts.size(); i++) {
			Part p = parts.get(i);
			Quaternionf turn = new Quaternionf();
			if (alongX) turn.rotateY((float) Math.PI / 2);
			turn.rotateZ(-angle - p.turn);
			Transformation at = Site.turned(turn, p.from, p.size);
			var piece = pieces.get(i);
			piece.setTransformationInterpolationDuration(ticks);
			piece.setTransformationInterpolationDelay(0);
			piece.setTransformation(at);
		}
	}

	/** After loading the world the pieces have to be found again. */
	private boolean find() {
		if (pieces.size() == parts.size() && pieces.stream().noneMatch(Display::isRemoved)) return true;
		pieces.clear();
		if (site.level.getGameTime() % 20 != 0) return false;
		var found = site.level.getEntitiesOfClass(Display.BlockDisplay.class, AABB.ofSize(pivot, 2, 2, 2), d -> d.entityTags().contains(tag));
		if (found.size() != parts.size()) return false;
		found.sort(java.util.Comparator.comparingInt(d -> d.entityTags().stream().filter(t -> t.startsWith(tag + ".")).mapToInt(t -> Integer.parseInt(t.substring(tag.length() + 1))).findFirst().orElse(0)));
		pieces.addAll(found);
		return true;
	}
}
