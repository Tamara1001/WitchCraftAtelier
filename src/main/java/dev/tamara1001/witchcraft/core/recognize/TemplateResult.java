package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.glyph.GlyphEntry;

public class TemplateResult {

	public GlyphEntry best;
	public float confidence;
	public boolean recognized;
	public TemplateStatus status = TemplateStatus.UNKNOWN;

	public float rotationDeg;
	public float candidateExplained, templateCovered, structureScore;
}
