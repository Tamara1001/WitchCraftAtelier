package dev.tamara1001.witchcraft.core.glyph;

/** What a sign adds to the spell. Deltas are weighted by the influence of the drawn sign. */
public class GlyphSemantic {
	public float force, focus, spread, range, lifetimeBias;
	/** Manifestation family (column, pull, levitation...). Null for sigils. */
	public String manifestation;
	/** position | inward | orientation: how the direction of the sign is read. */
	public String directionMode;
}
