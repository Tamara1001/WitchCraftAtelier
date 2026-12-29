package dev.tamara1001.witchcraft.world;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.water.Water;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A block torn off by a spell: it flies, tumbles, bounces, comes to rest and ends up as rubble or crumbles. How it does
 * it depends on what it is made of. Both sides run the same motion, so the server only has to correct it now and then.
 */
public class DebrisEntity extends Entity {
	private static final int MAX_PER_LEVEL = 220;
	private static final double GRAVITY = 0.045;
	private static final int REST = 45;
	private static final Map<Level, Deque<DebrisEntity>> ALIVE = new WeakHashMap<>();

	private static final EntityDataAccessor<BlockState> STATE = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(DebrisEntity.class, EntityDataSerializers.BOOLEAN);

	private int life = 160, resting;
	/** Client only: how it has turned. */
	public final Quaternionf turn = new Quaternionf(), turnOld = new Quaternionf();

	public DebrisEntity(EntityType<? extends DebrisEntity> type, Level level) { super(type, level); }

	/** Tears the block at {@code pos} off and throws it. */
	public static DebrisEntity tear(ServerLevel level, BlockPos pos, Vec3 velocity, boolean burning) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.hasBlockEntity()) return null;
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		return fling(level, Vec3.atCenterOf(pos), state, velocity, burning);
	}

	public static DebrisEntity fling(ServerLevel level, Vec3 at, BlockState state, Vec3 velocity, boolean burning) {
		var alive = ALIVE.computeIfAbsent(level, l -> new ArrayDeque<>());
		alive.removeIf(Entity::isRemoved);
		while (alive.size() >= MAX_PER_LEVEL) alive.removeFirst().discard();
		var debris = new DebrisEntity(ModContent.DEBRIS, level);
		debris.entityData.set(STATE, state);
		debris.entityData.set(BURNING, burning);
		debris.life = 140 + level.getRandom().nextInt(60);
		debris.snapTo(at.x, at.y - 0.35, at.z);
		debris.setDeltaMovement(velocity);
		level.addFreshEntity(debris);
		alive.add(debris);
		return debris;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(STATE, Blocks.STONE.defaultBlockState());
		data.define(BURNING, false);
	}

	public BlockState state() { return entityData.get(STATE); }
	public boolean burning() { return entityData.get(BURNING); }

	/** 0 for leaves and wool, 1 for stone and heavier. */
	private float weight() { return Mth.clamp((state().getBlock().defaultDestroyTime() - 0.2f) / 1.3f, 0, 1); }

	@Override
	public void tick() {
		super.tick();
		float weight = weight();
		double bounce = 0.46 - 0.2 * weight, grip = 0.62 + 0.16 * weight, air = 0.95 + 0.04 * weight;
		setDeltaMovement(getDeltaMovement().add(0, -GRAVITY * (0.7 + 0.45 * weight), 0));
		Vec3 wanted = getDeltaMovement();
		move(MoverType.SELF, wanted);
		Vec3 v = wanted.scale(air);
		if (horizontalCollision) {
			Vec3 moved = position().subtract(xo, yo, zo);
			boolean x = Math.abs(moved.x - wanted.x) > 1e-4, z = Math.abs(moved.z - wanted.z) > 1e-4;
			v = new Vec3(x ? -v.x * bounce : v.x, v.y, z ? -v.z * bounce : v.z);
		}
		if (verticalCollision) {
			boolean hard = Math.abs(wanted.y) > 0.22;
			v = new Vec3(v.x * grip, hard ? -v.y * bounce : 0, v.z * grip);
			if (hard && !level().isClientSide())
				level().playSound(null, blockPosition(), state().getSoundType().getHitSound(), SoundSource.BLOCKS, (float) Math.min(1.2, 0.2 + Math.abs(wanted.y)), 1.1f - 0.5f * weight + random.nextFloat() * 0.2f);
		}
		setDeltaMovement(v);
		if (level().isClientSide()) {
			tumble(v);
			return;
		}
		strike(v);
		if (Water.depth((ServerLevel) level(), blockPosition()) > 0.3f) entityData.set(BURNING, false);
		resting = onGround() && v.lengthSqr() < 0.004 ? resting + 1 : 0;
		if (resting > REST || --life <= 0 || getY() < level().getMinY() - 16) settle((ServerLevel) level());
	}

	/** It turns around the axis it would roll on, and once it stops it lies down on its nearest face. */
	private void tumble(Vec3 v) {
		turnOld.set(turn);
		double speed = v.horizontalDistance();
		if (onGround() && speed < 0.05) {
			turn.slerp(flat(turn), 0.35f);
			return;
		}
		Vec3 axis = speed > 0.02 ? new Vec3(v.z / speed, 0, -v.x / speed) : new Vec3(1, 0, 0);
		int id = getId();
		// In the air it also turns a little on its own.
		if (!onGround()) axis = axis.add(Mth.sin(id * 1.7f) * 0.5, Mth.cos(id * 2.3f) * 0.5, Mth.sin(id * 0.9f + 1) * 0.5).normalize();
		turn.premul(new Quaternionf().rotationAxis((float) Math.min(0.55, v.length() * 1.1), (float) axis.x, (float) axis.y, (float) axis.z)).normalize();
	}

	/** The closest of the turns that leave a cube lying on a face. */
	private static Quaternionf flat(Quaternionf turn) {
		Vector3f up = turn.transformInverse(new Vector3f(0, 1, 0)), face = new Vector3f();
		int main = up.maxComponent();
		face.setComponent(main, Math.signum(up.get(main)));
		return new Quaternionf().rotationTo(turn.transform(face), new Vector3f(0, 1, 0)).mul(turn);
	}

	/** Hurts and pushes whoever it runs into. */
	private void strike(Vec3 v) {
		if (v.lengthSqr() < 0.12) return;
		for (var hit : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.15), LivingEntity::isAlive)) {
			hit.hurtServer((ServerLevel) level(), damageSources().fallingBlock(this), 1 + 2 * weight());
			hit.push(v.scale(0.4));
			hit.hurtMarked = true;
		}
	}

	/** Some pieces stay as rubble; the rest crumble. */
	private void settle(ServerLevel level) {
		BlockPos pos = blockPosition();
		BlockState state = state();
		if (onGround() && random.nextFloat() < 0.4f && level.getBlockState(pos).canBeReplaced() && level.getFluidState(pos).isEmpty()
				&& state.canSurvive(level, pos) && state.isCollisionShapeFullBlock(level, pos)) {
			level.setBlock(pos, state, Block.UPDATE_ALL);
			if (burning()) SpellFires.ignite(level, pos.above());
		} else level.levelEvent(2001, pos, Block.getId(state));
		discard();
	}

	@Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
	@Override public boolean isPickable() { return false; }
	@Override public boolean displayFireAnimation() { return false; }
	@Override public boolean hurtServer(ServerLevel level, DamageSource source, float damage) { return false; }

	@Override protected void readAdditionalSaveData(ValueInput in) { in.read("state", BlockState.CODEC).ifPresent(s -> entityData.set(STATE, s)); }
	@Override protected void addAdditionalSaveData(ValueOutput out) { out.store("state", BlockState.CODEC, state()); }
}
