package dev.tamara1001.witchcraft.core.draw;

import dev.tamara1001.witchcraft.core.math.Vec2;
import java.util.ArrayList;
import java.util.List;

/** One pen stroke, in canvas space (0..1, Y up). */
public class Stroke {
	public List<Vec2> points;
	/** Ink width as a fraction of the canvas side. Only affects looks and ink spent, never recognition. */
	public float width;
	public int color;
	public int strokeId;

	public Stroke() { this(new ArrayList<>()); }

	public Stroke(List<Vec2> points) { this.points = points; }

	public int count() { return points.size(); }

	public void addPoint(Vec2 point) { points.add(point); }
}
