package dev.tamara1001.witchcraft.challenge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** How the challenges of a world are going. It is saved with it. */
final class ChallengeData extends SavedData {
	/**
	 * @param solved   somebody has done it since the last reset
	 * @param since    game time when its mechanism started, or -1 while it waits
	 * @param progress what is already done, in the terms of each challenge
	 */
	record State(boolean solved, long since, int progress) {
		static final State NEW = new State(false, -1, 0);
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("solved").forGetter(State::solved), Codec.LONG.fieldOf("since").forGetter(State::since),
			Codec.INT.fieldOf("progress").forGetter(State::progress)).apply(i, State::new));
	}

	private static final Codec<ChallengeData> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.optionalFieldOf("origin").forGetter(d -> Optional.ofNullable(d.origin)),
		Codec.unboundedMap(Codec.STRING, State.CODEC).fieldOf("states").forGetter(d -> d.states)).apply(i, ChallengeData::new));
	static final SavedDataType<ChallengeData> TYPE = new SavedDataType<>(WitchCraft.id("challenges"), ChallengeData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Middle of the valley, or null in a world without one. */
	private BlockPos origin;
	private final Map<String, State> states = new HashMap<>();

	ChallengeData() {}

	private ChallengeData(Optional<BlockPos> origin, Map<String, State> states) {
		this.origin = origin.orElse(null);
		this.states.putAll(states);
	}

	static ChallengeData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	BlockPos origin() { return origin; }
	State get(String id) { return states.getOrDefault(id, State.NEW); }

	void set(String id, State state) {
		if (!state.equals(states.put(id, state))) setDirty();
	}

	/** Forgets all the progress. */
	void start(BlockPos origin) {
		this.origin = origin;
		states.clear();
		setDirty();
	}
}
