package dev.tamara1001.witchcraft.mob;

import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.spell.Spell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * A small brush-worm with a wizard hat that lives next to whoever draws. It has one mood at a time and everything around
 * can change it: a spell nearby, an explosion, the wind lifting it, water, a fresh canvas or a caress.
 */
public class Brushbuddy extends PathfinderMob {
	public enum Mood { IDLE, FOLLOW, CURIOUS, CELEBRATE, FLEE, AIRBORNE, SHAKE }

	private static final Mood[] MOODS = Mood.values();
	private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(Brushbuddy.class, EntityDataSerializers.INT);
	private static final double FOLLOW_START = 7, FOLLOW_STOP = 4, ELBOW_ROOM = 2.2, CATCH_UP = 11, TELEPORT = 24;

	/** Only moves on the client. */
	public final BuddyPose pose = new BuddyPose();
	/** Ticks left of a mood that ends by itself. */
	private int left;
	private int offGround;
	private boolean wasWet;
	private Vec3 danger = Vec3.ZERO;

	public Brushbuddy(EntityType<? extends Brushbuddy> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder attributes() {
		return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.STEP_HEIGHT, 1).add(Attributes.FOLLOW_RANGE, 32);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(MOOD, 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) pose.tick(this);
	}

	public Mood mood() { return MOODS[entityData.get(MOOD)]; }

	private void mood(Mood mood, int ticks) {
		left = ticks;
		if (mood() == mood) return;
		entityData.set(MOOD, mood.ordinal());
		if (mood != Mood.FOLLOW && mood != Mood.FLEE && mood != Mood.CURIOUS) navigation.stop();
	}

	// ---------------------------------------------------------------- what happens around it

	/** A seal closed somewhere near. */
	public static void onSpell(ServerLevel level, Spell spell) {
		for (var buddy : level.getEntitiesOfClass(Brushbuddy.class, spell.canvasBox().inflate(18))) {
			Vec3 to = buddy.position().subtract(spell.origin());
			double along = to.dot(spell.direction());
			boolean inTheWay = along > 0 && along < spell.reach() && to.subtract(spell.direction().scale(along)).length() < 2 + along * spell.spread();
			if (inTheWay) buddy.scare(spell.origin());
			else if (buddy.mood() != Mood.FLEE && buddy.mood() != Mood.AIRBORNE) {
				buddy.mood(Mood.CELEBRATE, 34);
				buddy.playSound(SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 0.7f, 1.7f);
			}
		}
	}

	/** Something hit hard at {@code at}. */
	public static void onImpact(ServerLevel level, Vec3 at, float power) {
		for (var buddy : level.getEntitiesOfClass(Brushbuddy.class, net.minecraft.world.phys.AABB.ofSize(at, 16, 12, 16)))
			if (buddy.position().distanceTo(at) < 3.5 + 1.5 * power) buddy.scare(at);
	}

	public void scare(Vec3 from) {
		danger = from;
		if (mood() != Mood.FLEE) playSound(SoundEvents.RABBIT_ATTACK, 0.8f, 1.6f);
		mood(Mood.FLEE, 45);
		navigation.stop();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		// With nobody to blame it runs ahead.
		scare(source.getSourcePosition() == null ? position().subtract(getLookAngle()) : source.getSourcePosition());
		// It can be thrown around, but not killed: only commands and creative players remove it.
		return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) || source.isCreativePlayer() ? super.hurtServer(level, source, damage) : false;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (level() instanceof ServerLevel level) {
			mood(Mood.CELEBRATE, 34);
			level.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.2, getZ(), 4, 0.25, 0.15, 0.25, 0);
			playSound(SoundEvents.ALLAY_AMBIENT_WITH_ITEM, 0.8f, 1.8f);
		}
		return InteractionResult.SUCCESS;
	}

	// ---------------------------------------------------------------- brain

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		offGround = onGround() || isInWater() ? 0 : offGround + 1;
		if (offGround > 5) mood(Mood.AIRBORNE, 2);
		if (isInWaterOrRain() && isInWater()) wasWet = true;
		else if (wasWet && onGround() && mood() != Mood.FLEE) {
			wasWet = false;
			mood(Mood.SHAKE, 26);
			playSound(SoundEvents.WOLF_SHAKE, 0.6f, 1.6f);
		}
		if (left > 0) left--;

		Player friend = level.getNearestPlayer(this, 40);
		switch (mood()) {
			case AIRBORNE -> { if (left == 0) mood(Mood.IDLE, 0); }
			case SHAKE -> {
				level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.4, getZ(), 3, 0.3, 0.2, 0.3, 0.1);
				if (left == 0) mood(Mood.IDLE, 0);
			}
			case CELEBRATE -> {
				if (left % 12 == 10 && onGround()) {
					setDeltaMovement(getDeltaMovement().add(0, 0.34, 0));
					level.sendParticles(ParticleTypes.NOTE, getX(), getY() + 1.4, getZ(), 1, 0.2, 0.1, 0.2, 1);
				}
				offGround = 0;
				if (left == 0) mood(Mood.IDLE, 0);
			}
			case FLEE -> {
				if (navigation.isDone()) {
					Vec3 away = DefaultRandomPos.getPosAway(this, 9, 4, danger);
					if (away != null) navigation.moveTo(away.x, away.y, away.z, 1.75);
				}
				if (left == 0) mood(Mood.IDLE, 0);
			}
			default -> company(level, friend);
		}
	}

	/** Calm moods: stay near its person, and have a look at whatever they are drawing. */
	private void company(ServerLevel level, Player friend) {
		if (friend == null) {
			mood(Mood.IDLE, 0);
			return;
		}
		double d = distanceTo(friend);
		if (d > TELEPORT && d < 40 && friend.onGround()) {
			snapTo(friend.getX(), friend.getY(), friend.getZ());
			return;
		}
		if (tickCount % 10 == 0) {
			var canvas = level.getEntitiesOfClass(CanvasEntity.class, friend.getBoundingBox().inflate(3)).stream()
				.min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
			if (canvas != null && d < 9) {
				mood(Mood.CURIOUS, 0);
				// Next to the person, not behind the paper: that is where the magic comes out.
				Vec3 beside = friend.position().add(Vec3.directionFromRotation(0, friend.getYRot() + 90).scale(2.6));
				if (position().distanceTo(beside) > 1.4 && !crowded(level, beside)) navigation.moveTo(beside.x, beside.y, beside.z, 1);
				else navigation.stop();
			} else if (d > FOLLOW_START || mood() == Mood.FOLLOW && d > FOLLOW_STOP) {
				mood(Mood.FOLLOW, 0);
				navigation.moveTo(friend, d > CATCH_UP ? 1.7 : 1.1);
			} else {
				mood(Mood.IDLE, 0);
				if (navigation.isDone()) makeRoom(level, friend);
			}
		}
		if (mood() == Mood.CURIOUS) {
			var canvas = level.getEntitiesOfClass(CanvasEntity.class, friend.getBoundingBox().inflate(3)).stream().findFirst().orElse(null);
			if (canvas != null) lookControl.setLookAt(canvas);
		} else lookControl.setLookAt(friend);
	}

	/** Another one already took that place. */
	private boolean crowded(ServerLevel level, Vec3 place) {
		return !level.getEntitiesOfClass(Brushbuddy.class, net.minecraft.world.phys.AABB.ofSize(place, 2.4, 2, 2.4), other -> other != this).isEmpty();
	}

	/** Several of them, or one at somebody's feet, get in the way of the drawing: they step aside. */
	private void makeRoom(ServerLevel level, Player friend) {
		Vec3 from = distanceTo(friend) < ELBOW_ROOM ? friend.position() : level.getEntitiesOfClass(Brushbuddy.class, getBoundingBox().inflate(1), other -> other != this && other.getId() < getId())
			.stream().findFirst().map(Entity::position).orElse(null);
		if (from == null) return;
		Vec3 away = DefaultRandomPos.getPosAway(this, 4, 2, from);
		if (away != null && away.distanceTo(friend.position()) < FOLLOW_START && away.distanceTo(friend.position()) > ELBOW_ROOM) navigation.moveTo(away.x, away.y, away.z, 0.9);
	}

	@Override protected SoundEvent getAmbientSound() { return mood() == Mood.IDLE ? SoundEvents.RABBIT_AMBIENT : null; }
	@Override public int getAmbientSoundInterval() { return 220; }
	@Override protected int calculateFallDamage(double distance, float modifier) { return 0; }
	@Override public boolean removeWhenFarAway(double distance) { return false; }
}
