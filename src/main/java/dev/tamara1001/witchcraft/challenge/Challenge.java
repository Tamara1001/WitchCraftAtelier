package dev.tamara1001.witchcraft.challenge;

import dev.tamara1001.witchcraft.spell.Element;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.spell.Spells;
import dev.tamara1001.witchcraft.world.Site;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Something in the valley that only magic moves. It waits, it notices the spells that reach it, and once it is solved
 * its mechanism runs for a while and goes back to the start, so it can be done again.
 */
public abstract class Challenge {
	/** How long a mechanism stays on: enough to enjoy it, and not too long to try again. */
	private static final int RUN = 700;

	protected final Site site;
	final String id;
	/** The element it needs, or null if any will do. */
	final Element element;
	private final ChallengeData data;

	protected Challenge(Site site, String id, Element element) {
		this.site = site;
		this.id = id;
		this.element = element;
		data = ChallengeData.of(site.level);
	}

	/** Puts everything in its place, waiting for a spell. Also used while the valley is being built. */
	public abstract void arm();

	/** A spell of the right element is in the air. */
	protected abstract void feel(Spell spell, int age);

	/** Every tick of the mechanism, counting from the moment it was solved. */
	protected abstract void run(int age);

	/** Every tick while it waits. */
	protected void idle() {}

	/** Whether it can go back to the start without trapping anybody. */
	protected boolean clear() { return true; }

	protected int duration() { return RUN; }

	final void tick() {
		var state = data.get(id);
		if (state.since() < 0) {
			idle();
			return;
		}
		long age = site.level.getGameTime() - state.since();
		if (age < duration() || !clear()) run((int) Math.min(age, Integer.MAX_VALUE));
		else {
			data.set(id, new ChallengeData.State(state.solved(), -1, 0));
			arm();
			label("sign.witchcraft." + id);
		}
	}

	protected final boolean running() { return data.get(id).since() >= 0; }
	protected final boolean solved() { return data.get(id).solved(); }
	protected final int progress() { return data.get(id).progress(); }
	protected final void progress(int value) {
		var s = data.get(id);
		data.set(id, new ChallengeData.State(s.solved(), s.since(), value));
	}

	/** Starts the mechanism. {@code merit} is false when it opens by itself. */
	protected final void solve(boolean merit) {
		if (running()) return;
		var s = data.get(id);
		data.set(id, new ChallengeData.State(s.solved() || merit, site.level.getGameTime(), s.progress()));
		if (!merit) return;
		label(duration() == Integer.MAX_VALUE ? "sign.witchcraft.open" : "sign.witchcraft.solved");
		for (var player : site.level.players())
			if (player.position().distanceTo(site.point(0, 0, 0)) < 140) player.sendOverlayMessage(Component.translatable("challenge.witchcraft." + id));
		Challenges.onSolved(site, this);
	}

	private void label(String key) {
		for (var text : site.level.getEntitiesOfClass(Display.TextDisplay.class, new AABB(site.origin).inflate(100), t -> t.entityTags().contains("board." + id)))
			text.setText(Component.translatable(key));
	}

	// ---------------------------------------------------------------- helpers

	protected final AABB box(double x0, double y0, double z0, double x1, double y1, double z1) { return new AABB(site.point(x0, y0, z0), site.point(x1, y1, z1)); }

	protected final boolean reaches(Spell spell, int age, AABB box) {
		if (spell.origin().distanceToSqr(box.getCenter()) > 60 * 60) return false;
		return SpellReach.touches(site.level, spell, age, box, spell.form() == Spell.Form.VORTEX ? Spells.ground(site.level, spell.vortexAt(age)) : Vec3.ZERO);
	}

	protected final boolean anybodyIn(AABB box) { return !site.level.getEntitiesOfClass(Player.class, box).isEmpty(); }

	protected final void sound(double x, double y, double z, SoundEvent sound, float volume, float pitch) {
		Vec3 at = site.point(x, y, z);
		site.level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
	}

	protected final void chime(double x, double y, double z, int step) {
		int[] scale = {0, 4, 7, 12, 16, 19, 24};
		sound(x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, 3, (float) Math.pow(2, (scale[Math.min(step, 6)] - 8) / 12.0));
		sound(x, y, z, SoundEvents.NOTE_BLOCK_BELL.value(), 2, (float) Math.pow(2, (scale[Math.min(step, 6)] - 12) / 12.0));
	}

	/** Particles that are seen from the other side of the zone too. */
	protected final void dust(ParticleOptions particle, double x, double y, double z, int count, double spread, double speed) {
		Vec3 at = site.point(x, y, z);
		site.level.sendParticles(particle, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}
}
