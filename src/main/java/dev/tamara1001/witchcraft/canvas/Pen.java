package dev.tamara1001.witchcraft.canvas;

import dev.tamara1001.witchcraft.core.math.Mathf;

/** The nibs. Width only changes how the ink looks, never how the seal is read. */
public enum Pen {
	FINE("fine", 0.004f, false, false),
	MEDIUM("medium", 0.008f, false, false),
	BROAD("broad", 0.02f, false, true),
	CHISEL("chisel", 0.04f, true, false),
	POSTER("poster", 0.08f, true, true);

	private static final Pen[] ALL = values();

	public final String id;
	/** Line width in blocks. */
	public final float width;
	/** A flat nib is held at 45 degrees, so the line gets thinner along that diagonal. */
	public final boolean flat;
	/** Thins out at both ends of the stroke. */
	public final boolean tapered;

	Pen(String id, float width, boolean flat, boolean tapered) {
		this.id = id;
		this.width = width;
		this.flat = flat;
		this.tapered = tapered;
	}

	public static Pen byOrdinal(int i) { return ALL[Mathf.clamp(i, 0, ALL.length - 1)]; }

	/** Width factor at a point of the stroke, from 0 (start) to 1 (end). */
	public float pressure(float along) {
		return tapered ? 0.35f + 0.65f * Mathf.clamp01(Math.min(along, 1f - along) * 5f) : 1f;
	}
}
