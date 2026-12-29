package dev.tamara1001.witchcraft.core.read;

import dev.tamara1001.witchcraft.core.compile.GlyphAST;
import dev.tamara1001.witchcraft.core.compile.SpellIR;
import dev.tamara1001.witchcraft.core.recognize.GlyphPrediction;

public class SealReading {
	public GlyphAST ast;
	public SpellIR spell;
	public GlyphPrediction[] predictions;

	public boolean isBetterThan(SealReading other) {
		if (spell.valid != other.spell.valid) return spell.valid;
		return ((ast.primarySigil != null ? ast.primarySigil.confidence : 0f)) > ((other.ast.primarySigil != null ? other.ast.primarySigil.confidence : 0f));
	}
}
