package dev.tamara1001.witchcraft.core.recognize;

public class GlyphPrediction {
	public final float[] probabilities;
	public final int bestIndex;

	public GlyphPrediction(float[] probabilities) {
		this.probabilities = probabilities;
		bestIndex = ClassificationMath.argMax(probabilities);
	}

	public float confidence() { return probabilities.length > 0 ? probabilities[bestIndex] : 0f; }

	public float rotationDeg = Float.NaN;

	public boolean hasRotation() { return !Float.isNaN(rotationDeg); }
}
