package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.math.Mathf;
import java.util.List;

public final class PoseMath {
	public static float normalize(float deg) {
		float d = deg % 360f;
		return d < 0f ? d + 360f : d;
	}

	public static float signedDelta(float fromDeg, float toDeg) {
		float d = normalize(toDeg - fromDeg);
		return d > 180f ? d - 360f : d;
	}

	public static float angleFromSinCos(float sin, float cos) { return Mathf.atan2(sin, cos) * Mathf.Rad2Deg; }

	public static float concentration(float[] anglesDeg) {
		if (anglesDeg.length == 0) return 0f;
		float x = 0f, y = 0f;
		for (float a : anglesDeg) {
			x += Mathf.cos(a * Mathf.Deg2Rad);
			y += Mathf.sin(a * Mathf.Deg2Rad);
		}
		return Mathf.sqrt(x * x + y * y) / anglesDeg.length;
	}

	public static float circularMedian(float[] anglesDeg) {
		float best = anglesDeg.length > 0 ? anglesDeg[0] : 0f;
		float bestCost = Float.MAX_VALUE;
		for (float candidate : anglesDeg) {
			float cost = 0f;
			for (float other : anglesDeg) cost += Mathf.abs(signedDelta(candidate, other));
			if (cost < bestCost) {
				bestCost = cost;
				best = candidate;
			}
		}
		return normalize(best);
	}

	public static float[] deRotate(float[] outputsDeg, float[] rotationsDeg, int sign) {
		var result = new float[outputsDeg.length];
		for (int i = 0; i < result.length; i++) result[i] = outputsDeg[i] - sign * rotationsDeg[i];
		return result;
	}

	public static float aggregate(float[] outputsDeg, float[] rotationsDeg, int sign) {
		if (sign == 0) {
			var plus = deRotate(outputsDeg, rotationsDeg, 1);
			var minus = deRotate(outputsDeg, rotationsDeg, -1);
			return circularMedian(concentration(plus) >= concentration(minus) ? plus : minus);
		}
		return circularMedian(deRotate(outputsDeg, rotationsDeg, sign));
	}
}
