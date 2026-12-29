package dev.tamara1001.witchcraft.core.draw;

import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.ArrayList;
import java.util.List;

/** An ordered set of strokes: a whole canvas, or the ones that make up a glyph candidate. */
public class DrawingSession {
	public List<Stroke> strokes = new ArrayList<>();
	private int lastStrokeId;

	public boolean isEmpty() { return strokes.isEmpty(); }

	public void addStroke(Stroke stroke) {
		if (stroke.strokeId == 0) stroke.strokeId = ++lastStrokeId;
		else lastStrokeId = Math.max(lastStrokeId, stroke.strokeId);
		strokes.add(stroke);
	}

	public void clear() { strokes.clear(); }

	/** {min, max}, or null when there is no ink. */
	public Vec2[] getBounds() { return GeometryUtils.getBounds(strokes); }

	/** Copy with every point multiplied by scale. Strokes keep their ids. */
	public DrawingSession scaled(Vec2 scale) {
		DrawingSession copy = new DrawingSession();
		for (Stroke stroke : strokes) {
			List<Vec2> points = new ArrayList<>(stroke.points.size());
			for (Vec2 p : stroke.points) points.add(p.times(scale));
			Stroke s = new Stroke(points);
			s.width = stroke.width;
			s.color = stroke.color;
			s.strokeId = stroke.strokeId;
			copy.addStroke(s);
		}
		return copy;
	}
}
