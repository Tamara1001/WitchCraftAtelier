package dev.tamara1001.witchcraft.mob;

import net.minecraft.util.Mth;

/** How much of each mood shows on Brushbuddy's body. Moods change in one tick; the body takes a moment to follow. */
public final class BuddyPose {
	private static final int STAND = 0, CURIOUS = 1, HAPPY = 2, FRIGHT = 3, AIR = 4, SHAKE = 5, TURN = 6;
	/** Ticks of each stretch in which an idle Brushbuddy stays on two feet or lies on four. */
	private static final int BOUT = 140;

	private final float[] now = new float[7], before = new float[7];

	void tick(Brushbuddy buddy) {
		System.arraycopy(now, 0, before, 0, now.length);
		var mood = buddy.mood();
		boolean still = buddy.walkAnimation.speed() < 0.12f;
		boolean stands = switch (mood) {
			case CELEBRATE -> true;
			case CURIOUS -> still;
			case IDLE, FOLLOW -> still && !rests(buddy.tickCount / BOUT, buddy.getId());
			default -> false;
		};
		ease(STAND, stands, stands ? 0.1f : 0.14f);
		ease(CURIOUS, mood == Brushbuddy.Mood.CURIOUS, 0.12f);
		ease(HAPPY, mood == Brushbuddy.Mood.CELEBRATE, 0.16f);
		ease(FRIGHT, mood == Brushbuddy.Mood.FLEE, 0.3f);
		ease(AIR, mood == Brushbuddy.Mood.AIRBORNE, 0.25f);
		ease(SHAKE, mood == Brushbuddy.Mood.SHAKE, 0.25f);
		// The tail arrives late to every turn.
		float turned = Mth.wrapDegrees(buddy.yBodyRot - buddy.yBodyRotO);
		now[TURN] = Mth.clamp(now[TURN] * 0.85f - turned * 0.9f, -70, 70);
	}

	private void ease(int i, boolean on, float speed) { now[i] = Mth.approach(now[i], on ? 1 : 0, speed); }

	/** Whether it spends this stretch of time on four feet. The same for everyone who is watching. */
	static boolean rests(int bout, int seed) {
		int h = bout * 73856093 ^ seed * 19349663;
		h = (h ^ h >>> 13) * 0x5bd1e995;
		return ((h ^ h >>> 15) & 0xFFFF) < 0xFFFF * 0.3f;
	}

	private float get(int i, float partialTicks) { return Mth.lerp(partialTicks, before[i], now[i]); }

	public float stand(float partialTicks) { return get(STAND, partialTicks); }
	public float curious(float partialTicks) { return get(CURIOUS, partialTicks); }
	public float happy(float partialTicks) { return get(HAPPY, partialTicks); }
	public float fright(float partialTicks) { return get(FRIGHT, partialTicks); }
	public float air(float partialTicks) { return get(AIR, partialTicks); }
	public float shake(float partialTicks) { return get(SHAKE, partialTicks); }
	/** Degrees that the end of the tail is behind the body. */
	public float turn(float partialTicks) { return get(TURN, partialTicks); }
}
