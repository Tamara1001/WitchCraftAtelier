package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.math.Mathf;

public final class ClassificationMath {

	public static final float[] TtaRotationsDeg = { 0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f };

	public static void softmax(float[] logits, int offset, int count, float[] output) {
		float max = Float.NEGATIVE_INFINITY;
		for (int i = 0; i < count; i++) max = Mathf.max(max, logits[offset + i]);

		float sum = 0f;
		for (int i = 0; i < count; i++) {
			float e = Mathf.exp(logits[offset + i] - max);
			output[i] = e;
			sum += e;
		}
		float inv = sum > 0f ? 1f / sum : 0f;
		for (int i = 0; i < count; i++) output[i] *= inv;
	}

	public static GlyphPrediction[] aggregateTta(float[] logits, int candidateCount, int rotationCount, int classCount) {
		var result = new GlyphPrediction[candidateCount];
		var row = new float[classCount];
		for (int c = 0; c < candidateCount; c++) {
			var mean = new float[classCount];
			for (int r = 0; r < rotationCount; r++) {
				softmax(logits, (c * rotationCount + r) * classCount, classCount, row);
				for (int k = 0; k < classCount; k++) mean[k] += row[k] / rotationCount;
			}
			result[c] = new GlyphPrediction(mean);
		}
		return result;
	}

	public static int argMax(float[] values) {
		int best = 0;
		for (int i = 1; i < values.length; i++)
			if (values[i] > values[best]) best = i;
		return best;
	}
}
