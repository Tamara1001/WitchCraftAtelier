package dev.tamara1001.witchcraft.core.read;

import dev.tamara1001.witchcraft.core.recognize.SecondOpinionMode;

/** How much help the neural model gets from the geometric readers. */
public record RecognitionOptions(SecondOpinionMode secondOpinion, PartitionMode partition) {
	public static final RecognitionOptions DEFAULTS =
		new RecognitionOptions(SecondOpinionMode.REFERENCE, PartitionMode.ARBITRATE);
}
