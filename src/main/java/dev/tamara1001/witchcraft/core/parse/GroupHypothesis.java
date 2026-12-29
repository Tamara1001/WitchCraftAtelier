package dev.tamara1001.witchcraft.core.parse;

/** A set of strokes (one bit each) that could be a single glyph. */
public record GroupHypothesis(int mask, float wholeness, float value) {}
