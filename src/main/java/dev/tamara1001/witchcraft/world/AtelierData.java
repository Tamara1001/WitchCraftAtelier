package dev.tamara1001.witchcraft.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.tamara1001.witchcraft.WitchCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the mod remembers of a world: the blocks spells raise for a while, and the original state of every block that
 * changed since the map was built, so {@code /atelier reset} can undo any mess.
 */
public class AtelierData extends SavedData {
	/** Blocks raised by spells at the same time. The oldest ones sink first. */
	private static final int MAX_TEMPORARY = 1600;
	/** Update neighbours' shapes on the clients, but don't make sand fall or torches drop while restoring. */
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private record Saved(BlockPos pos, BlockState state) {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Saved::pos), BlockState.CODEC.fieldOf("state").forGetter(Saved::state)).apply(i, Saved::new));
	}

	private record Temporary(BlockPos pos, BlockState before, BlockState raised, long until) {
		static final Codec<Temporary> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Temporary::pos), BlockState.CODEC.fieldOf("before").forGetter(Temporary::before),
			BlockState.CODEC.fieldOf("raised").forGetter(Temporary::raised), Codec.LONG.fieldOf("until").forGetter(Temporary::until)).apply(i, Temporary::new));
	}

	private static final Codec<AtelierData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.BOOL.fieldOf("recording").forGetter(d -> d.recording),
		Saved.CODEC.listOf().fieldOf("original").forGetter(d -> d.original.entrySet().stream().map(e -> new Saved(e.getKey(), e.getValue())).toList()),
		Temporary.CODEC.listOf().fieldOf("temporary").forGetter(d -> List.copyOf(d.temporary.values()))
	).apply(i, AtelierData::new));
	public static final SavedDataType<AtelierData> TYPE = new SavedDataType<>(WitchCraft.id("atelier"), AtelierData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private boolean recording, restoring;
	private final Map<BlockPos, BlockState> original = new HashMap<>();
	private final Map<BlockPos, Temporary> temporary = new java.util.LinkedHashMap<>();

	public AtelierData() {}

	private AtelierData(boolean recording, List<Saved> original, List<Temporary> temporary) {
		this.recording = recording;
		original.forEach(s -> this.original.put(s.pos, s.state));
		temporary.forEach(t -> this.temporary.put(t.pos, t));
	}

	public static AtelierData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	/** From now on, remember how things were. Called when the map is finished. */
	public void startRecording() {
		original.clear();
		temporary.clear();
		recording = true;
		setDirty();
	}

	public void stopRecording() { recording = false; }

	/** Called for every block that changes in the level, whatever the cause. */
	public void onChange(BlockPos pos, BlockState before) {
		if (recording && !restoring && original.putIfAbsent(pos.immutable(), before) == null) setDirty();
	}

	/** Puts everything back. Returns how many blocks it touched. */
	public int restore(ServerLevel level) {
		restoring = true;
		for (Temporary t : temporary.values()) if (level.getBlockState(t.pos).getBlock() == t.raised.getBlock()) level.setBlock(t.pos, t.before, QUIET);
		temporary.clear();
		var blocks = new ArrayList<>(original.entrySet());
		// From the bottom up, so what stands on something finds it there.
		blocks.sort(java.util.Comparator.comparingInt(e -> e.getKey().getY()));
		int count = 0;
		for (var e : blocks) if (level.getBlockState(e.getKey()) != e.getValue() && level.setBlock(e.getKey(), e.getValue(), QUIET)) count++;
		original.clear();
		restoring = false;
		setDirty();
		return count;
	}

	/** Puts a block that goes back to what was there after {@code ticks}. */
	public void raise(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
		BlockState before = level.getBlockState(pos);
		Temporary old = temporary.get(pos);
		if (old != null) before = old.before;
		else if (temporary.size() >= MAX_TEMPORARY) sink(level, temporary.values().iterator().next());
		if (!level.setBlock(pos, state, Block.UPDATE_ALL)) return;
		temporary.put(pos.immutable(), new Temporary(pos.immutable(), before, state, level.getGameTime() + ticks));
		setDirty();
	}

	public boolean isTemporary(BlockPos pos) { return temporary.containsKey(pos); }

	public void tick(ServerLevel level) {
		if (temporary.isEmpty()) return;
		long now = level.getGameTime();
		for (Temporary t : List.copyOf(temporary.values())) if (t.until <= now) sink(level, t);
	}

	private void sink(ServerLevel level, Temporary t) {
		temporary.remove(t.pos);
		setDirty();
		// If something else changed it meanwhile, leave it.
		if (level.getBlockState(t.pos).getBlock() != t.raised.getBlock()) return;
		if (!t.raised.is(net.minecraft.world.level.block.Blocks.LIGHT)) level.levelEvent(2001, t.pos, Block.getId(t.raised));
		level.setBlock(t.pos, t.before, Block.UPDATE_ALL);
	}
}
