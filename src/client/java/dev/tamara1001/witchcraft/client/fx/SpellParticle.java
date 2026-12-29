package dev.tamara1001.witchcraft.client.fx;

import net.fabricmc.loader.api.FabricLoader;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.spell.Element;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/**
 * Every pixel of magic. One class configured by whoever emits it: the shape gives the sprites, the ramp gives the
 * colours over its life, and an optional path moves it along a curve instead of letting physics do it.
 */
public class SpellParticle extends SingleQuadParticle {
	/** Groups of sprites, in the order of {@code particles/spell.json}. */
	public enum Shape {
		PUFF(0, 4), DROP(4, 1), SPLASH(5, 3), SHARD(8, 3), CRESCENT(11, 3), MOTE(14, 1), SPARK(15, 3), GLOW(18, 1);

		final int first, count;

		Shape(int first, int count) {
			this.first = first;
			this.count = count;
		}
	}

	/** Where the particle is after some ticks. */
	public interface Path { Vec3 at(float age); }

	private static final Layer SOLID = new Layer(false, TextureAtlas.LOCATION_PARTICLES, RenderPipelines.OPAQUE_PARTICLE);
	private static final RenderPipeline GLOW = RenderPipelines.register(
		RenderPipeline.builder(RenderPipelines.PARTICLE_SNIPPET).withLocation(WitchCraft.id("pipeline/glow_particle"))
			.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING)).build());
	private static final Layer ADDITIVE = new Layer(true, TextureAtlas.LOCATION_PARTICLES, GLOW);

	/** Shader packs replace the particle program; Iris has to be told that ours is a particle too. */
	public static void tellIris() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return;
		try {
			var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			var program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
			api.getMethod("assignPipeline", RenderPipeline.class, program)
				.invoke(api.getMethod("getInstance").invoke(null), GLOW, program.getField("PARTICLES_TRANSLUCENT").get(null));
		} catch (ReflectiveOperationException e) {
			WitchCraft.LOGGER.warn("This version of Iris doesn't take our particles: {}", e.toString());
		}
	}

	static FabricSpriteSet sprites;

	private final Shape shape;
	private final int variant;
	private int[] ramp = Element.FIRE.ramp;
	private Path path;
	private boolean lit, splashes;
	private float size = 0.2f, grow, spin;

	private SpellParticle(ClientLevel level, Shape shape, Vec3 at, Vec3 velocity) {
		super(level, at.x, at.y, at.z, sprites.getSprites().get(shape.first));
		this.shape = shape;
		variant = random.nextInt(shape.count);
		xd = velocity.x;
		yd = velocity.y;
		zd = velocity.z;
		hasPhysics = false;
		friction = 0.94f;
		setSize(0.1f, 0.1f);
		setPos(at.x, at.y, at.z);
		xo = x;
		yo = y;
		zo = z;
		look();
	}

	/** Creates it and adds it to the world. The rest of the calls configure it before its first frame. */
	static SpellParticle spawn(Shape shape, Vec3 at, Vec3 velocity) {
		var game = Minecraft.getInstance();
		var particle = new SpellParticle(game.level, shape, at, velocity);
		particle.lifetime = 16;
		game.particleEngine.add(particle);
		return particle;
	}

	SpellParticle ramp(int... colors) { ramp = colors; look(); return this; }
	SpellParticle life(double ticks) { lifetime = Math.max(2, (int) ticks); return this; }
	/** Half size in blocks, and what it has gained by the end of its life. */
	SpellParticle size(double start, double gain) { size = (float) start; grow = (float) gain; return this; }
	SpellParticle fall(double blocks) { gravity = (float) (blocks / 0.04); return this; }
	SpellParticle drag(double keep) { friction = (float) keep; return this; }
	SpellParticle spin(double radians) { spin = (float) radians; roll = oRoll = random.nextFloat() * 6.283f; return this; }
	SpellParticle lit() { lit = true; return this; }
	SpellParticle solid() { hasPhysics = true; return this; }
	SpellParticle splashes() { splashes = hasPhysics = true; return this; }

	SpellParticle path(Path path) {
		this.path = path;
		Vec3 p = path.at(0);
		setPos(p.x, p.y, p.z);
		xo = p.x;
		yo = p.y;
		zo = p.z;
		return this;
	}

	@Override
	public void tick() {
		oRoll = roll;
		roll += spin;
		if (path != null) {
			xo = x;
			yo = y;
			zo = z;
			if (age++ >= lifetime) {
				remove();
				return;
			}
			Vec3 p = path.at(age);
			setPos(p.x, p.y, p.z);
		} else super.tick();
		if (onGround) {
			if (splashes) {
				remove();
				if (random.nextInt(3) == 0) spawn(Shape.SPLASH, new Vec3(x, y + 0.08, z), Vec3.ZERO).ramp(ramp).life(7).size(0.14, 0.08).lit();
				return;
			}
			xd *= 0.6;
			zd *= 0.6;
			spin = 0;
		}
		look();
	}

	private float progress(float a) { return Math.min(0.999f, (age + a) / lifetime); }

	private void look() {
		float t = progress(0);
		int color = ramp[(int) (t * ramp.length)];
		setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f);
		// Puffs and splashes play their frames; the rest keep the one they got.
		boolean animated = shape == Shape.PUFF || shape == Shape.SPLASH || shape == Shape.SPARK;
		setSprite(sprites.getSprites().get(shape.first + (animated ? (int) (t * shape.count) : variant)));
		if (shape == Shape.GLOW) setAlpha(0.42f * (1 - t));
	}

	@Override
	public float getQuadSize(float a) {
		float t = progress(a);
		// Sizes jump in steps of a pixel, like a sprite would.
		float s = size + grow * t;
		if (t > 0.75f && shape != Shape.GLOW) s *= 1 - (t - 0.75f) * 2.4f;
		return Math.max(1, Math.round(s * 32)) / 32f;
	}

	@Override protected Layer getLayer() { return shape == Shape.GLOW ? ADDITIVE : SOLID; }
	@Override protected int getLightCoords(float a) { return lit || shape == Shape.GLOW ? LightCoordsUtil.FULL_BRIGHT : super.getLightCoords(a); }
}
