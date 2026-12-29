package dev.tamara1001.witchcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.water.WaterJet;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/**
 * Water with a body of its own while a spell lasts: jets as tubes that follow their arc, and spheres. The bulges and
 * the texture belong to the water and not to the tube, so they travel with it.
 */
final class WaterShapes {
	private static final Identifier TEXTURE = WitchCraft.id("textures/effect/water_jet.png");
	private static final int AROUND = 10, RINGS = 8;
	private static final int BODY = 0xD8FFFFFF, CORE = 0xFFFFFFFF;
	private static final Random RANDOM = new Random();
	private static final List<Shape> SHAPES = new ArrayList<>();

	private static final class Shape {
		final Spell spell;
		final List<WaterJet> jets = new ArrayList<>();
		int age, light;

		Shape(Spell spell) { this.spell = spell; }
	}

	private WaterShapes() {}

	static void clear() { SHAPES.clear(); }

	static void start(Spell s) {
		if (WaterJet.flows(s) || s.element() == Element.WATER && (s.form() == Spell.Form.HOLD || s.form() == Spell.Form.ORB)) SHAPES.add(new Shape(s));
	}

	static void tick(ClientLevel level) { SHAPES.removeIf(s -> !tick(level, s)); }

	private static boolean tick(ClientLevel level, Shape shape) {
		Spell s = shape.spell;
		shape.age++;
		shape.light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(s.origin()));
		if (!WaterJet.flows(s)) return shape.age < s.duration() && !level.getBlockState(BlockPos.containing(center(s, shape.age))).blocksMotion();
		shape.jets.clear();
		boolean alive = shape.age <= WaterJet.pouring(s);
		for (int i = 0; i < WaterJet.strands(s); i++) {
			WaterJet jet = WaterJet.trace(level, s, i, shape.age);
			shape.jets.add(jet);
			if (jet.points().size() < 2) continue;
			alive |= jet.points().size() > 2;
			spray(s, jet, 1.0 / Math.sqrt(WaterJet.strands(s)));
		}
		return alive;
	}

	/** Drops that come loose on the way, and the splash at the end. */
	private static void spray(Spell s, WaterJet jet, double k) {
		var points = jet.points();
		int last = points.size() - 1;
		Vec3 way = points.get(last).subtract(points.get(last - 1));
		if (jet.hit() != null) SpellEffects.splash(points.get(last), way.normalize(), jet.hit().getDirection().getUnitVec3(), (1.1 + 0.6 * s.power()) * k);
		for (int i = 0; i < 6; i++) {
			// The longer it has been flying, the more it breaks up.
			int at = (int) (Math.sqrt(RANDOM.nextDouble()) * last);
			Vec3 v = points.get(at + 1 > last ? last : at + 1).subtract(points.get(at + 1 > last ? last - 1 : at));
			double wide = WaterJet.width(s, jet.from() + at);
			SpellEffects.drop(points.get(at).add(RANDOM.nextGaussian() * wide * 0.7, RANDOM.nextGaussian() * wide * 0.7, RANDOM.nextGaussian() * wide * 0.7),
				v.scale(0.85).add(RANDOM.nextGaussian() * 0.03, RANDOM.nextGaussian() * 0.03, RANDOM.nextGaussian() * 0.03), 0.7);
		}
	}

	private static Vec3 center(Spell s, float age) { return s.form() == Spell.Form.ORB ? s.orbAt(age) : s.orbCenter(); }

	static void submit(LevelRenderContext context) {
		if (SHAPES.isEmpty()) return;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.entityTranslucent(TEXTURE), (pose, buffer) -> {
			for (Shape shape : SHAPES) {
				float age = shape.age + partial;
				if (WaterJet.flows(shape.spell)) {
					for (WaterJet jet : shape.jets) {
						tube(pose, buffer, shape, jet, camera, age, 0.5, CORE);
						tube(pose, buffer, shape, jet, camera, age, 1, BODY);
					}
				} else {
					ball(pose, buffer, shape, camera, age, 0.62, CORE);
					ball(pose, buffer, shape, camera, age, 1, BODY);
				}
			}
		});
	}

	private static void tube(PoseStack.Pose pose, VertexConsumer buffer, Shape shape, WaterJet jet, Vec3 camera, float age, double k, int color) {
		var points = jet.points();
		int count = points.size();
		if (count < 2) return;
		Vec3[] ring = null, normals = null;
		float before = 0;
		Vec3 side = null;
		for (int i = 0; i < count; i++) {
			Vec3 way = points.get(Math.min(count - 1, i + 1)).subtract(points.get(Math.max(0, i - 1))).normalize();
			// Carry the frame along the curve so the tube doesn't twist.
			side = side == null ? way.cross(Math.abs(way.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize() : side.subtract(way.scale(side.dot(way))).normalize();
			Vec3 up = side.cross(way);
			double flight = jet.from() + i, born = age - flight;
			double wide = WaterJet.width(shape.spell, flight) * k * (1 + 0.16 * Math.sin(born * 1.9) + 0.1 * Math.sin(born * 0.83 + 1));
			// Open at the seal, closed where it is still flying or has been cut.
			if (i == count - 1 && jet.hit() == null || i == 0 && jet.from() > 0) wide *= 0.15;
			if (i == count - 1 && jet.hit() != null) wide *= 1.5;
			Vec3[] now = new Vec3[AROUND + 1], out = new Vec3[AROUND + 1];
			for (int j = 0; j <= AROUND; j++) {
				double a = Math.PI * 2 * (j % AROUND) / AROUND, r = wide * (1 + 0.14 * Math.sin(a * 3 + born * 0.7));
				out[j] = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
				now[j] = points.get(i).add(out[j].scale(r)).subtract(camera);
			}
			float v = (float) (born * 0.22);
			if (ring != null) skin(pose, buffer, ring, now, normals, out, before, v, color, shape.light);
			ring = now;
			normals = out;
			before = v;
		}
	}

	private static void ball(PoseStack.Pose pose, VertexConsumer buffer, Shape shape, Vec3 camera, float age, double k, int color) {
		Spell s = shape.spell;
		Vec3 middle = center(s, age).subtract(camera);
		double size = s.orbRadius() * Math.min(1, age / Spell.ORB_CHARGE) * k;
		Vec3[] ring = null, normals = null;
		for (int i = 0; i <= RINGS; i++) {
			double b = Math.PI * i / RINGS;
			Vec3[] now = new Vec3[AROUND + 1], out = new Vec3[AROUND + 1];
			for (int j = 0; j <= AROUND; j++) {
				double a = Math.PI * 2 * (j % AROUND) / AROUND;
				out[j] = new Vec3(Math.sin(b) * Math.cos(a), Math.cos(b), Math.sin(b) * Math.sin(a));
				double wave = 1 + 0.09 * Math.sin(out[j].x * 4 + age * 0.31) * Math.sin(out[j].y * 3.4 + age * 0.23 + 1) + 0.06 * Math.sin(out[j].z * 5 - age * 0.4);
				now[j] = middle.add(out[j].scale(size * wave));
			}
			if (ring != null) skin(pose, buffer, now, ring, out, normals, i * 0.25f + age * 0.03f, (i - 1) * 0.25f + age * 0.03f, color, shape.light);
			ring = now;
			normals = out;
		}
	}

	private static void skin(PoseStack.Pose pose, VertexConsumer buffer, Vec3[] a, Vec3[] b, Vec3[] na, Vec3[] nb, float va, float vb, int color, int light) {
		for (int j = 0; j < AROUND; j++) {
			float u = j / (float) AROUND, w = (j + 1) / (float) AROUND;
			put(pose, buffer, b[j], nb[j], u, vb, color, light);
			put(pose, buffer, b[j + 1], nb[j + 1], w, vb, color, light);
			put(pose, buffer, a[j + 1], na[j + 1], w, va, color, light);
			put(pose, buffer, a[j], na[j], u, va, color, light);
		}
	}

	private static void put(PoseStack.Pose pose, VertexConsumer buffer, Vec3 p, Vec3 n, float u, float v, int color, int light) {
		buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x * 0.4f, 1, (float) n.z * 0.4f);
	}
}
