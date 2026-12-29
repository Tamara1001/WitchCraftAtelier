package dev.tamara1001.witchcraft.canvas;

import dev.tamara1001.witchcraft.core.math.Mathf;

/** Every canvas the player can draw on. Sizes in blocks; the ring they allow sets how strong a seal gets. */
public enum CanvasStyle {
	SHEET("sheet", 0.55f, 0.55f, 1),
	LARGE("large_sheet", 1f, 1f, 1),
	POSTER("poster", 1f, 1.4f, 1),
	NOTEBOOK("notebook", 0.6f, 0.8f, 8);

	/** Canvas texels per block. Ink and paper share the same grid, so drawings stay pixel art. */
	public static final int PIXELS_PER_BLOCK = 160;
	private static final CanvasStyle[] ALL = values();

	public final String id;
	public final float width, height;
	public final int pages;

	CanvasStyle(String id, float width, float height, int pages) {
		this.id = id;
		this.width = width;
		this.height = height;
		this.pages = pages;
	}

	/** Ink coordinates go from 0 to 1 along the longest side, so shapes are never stretched. */
	public float side() { return Math.max(width, height); }
	public float unitWidth() { return width / side(); }
	public float unitHeight() { return height / side(); }
	public int pixelWidth() { return Math.round(width * PIXELS_PER_BLOCK); }
	public int pixelHeight() { return Math.round(height * PIXELS_PER_BLOCK); }

	public static CanvasStyle byId(String id) {
		for (CanvasStyle s : ALL) if (s.id.equals(id)) return s;
		return SHEET;
	}

	public static CanvasStyle byOrdinal(int i) { return ALL[Mathf.clamp(i, 0, ALL.length - 1)]; }
}
