package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.List;

public final class MatchShape {
	public final List<Vec2[]> strokes;
	public final float[] distanceMap;
	public final int[] inkPixels;
	private Vec2[] cloud;

	MatchShape(List<Vec2[]> strokes, float[] distanceMap, int[] inkPixels) {
		this.strokes = strokes;
		this.distanceMap = distanceMap;
		this.inkPixels = inkPixels;
	}

	public Vec2[] pointCloud() { 
		if (cloud == null) cloud = ShapeMatcher.sampleCloud(strokes);
		return cloud;
	 }
}
