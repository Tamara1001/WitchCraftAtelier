package dev.tamara1001.witchcraft.core.read;

import dev.tamara1001.witchcraft.core.compile.GlyphAstBuilder;
import dev.tamara1001.witchcraft.core.compile.SpellCompiler;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.parse.GroupingMode;
import dev.tamara1001.witchcraft.core.parse.ParsedSeal;
import dev.tamara1001.witchcraft.core.parse.RingInfo;
import dev.tamara1001.witchcraft.core.parse.SealParser;
import dev.tamara1001.witchcraft.core.parse.StrokeGrouper;
import dev.tamara1001.witchcraft.core.parse.SymbolCandidate;
import dev.tamara1001.witchcraft.core.recognize.DecompositionScorer;
import dev.tamara1001.witchcraft.core.recognize.GlyphPrediction;
import dev.tamara1001.witchcraft.core.recognize.IGlyphClassifier;
import dev.tamara1001.witchcraft.core.recognize.SecondOpinion;

public final class SealReader {

	public static final float ArbitrateStrayRadiusNorm = StrokeGrouper.SigilRadiusMax;

	public static SealReading read(DrawingSession cleaned, IGlyphClassifier classifier, GlyphDictionary dictionary, float time) {
		return read(cleaned, classifier, dictionary, time, RecognitionOptions.DEFAULTS);
	}

	public static SealReading read(DrawingSession cleaned, IGlyphClassifier classifier, GlyphDictionary dictionary, float time,
		RecognitionOptions settings) {
		ParsedSeal affinity = SealParser.parse(cleaned, GroupingMode.AFFINITY);
		boolean partition = settings.partition() != PartitionMode.OFF && affinity.ring.found && affinity.ring.complete;
		if (partition && settings.partition() == PartitionMode.REPLACE)
			return readPartition(cleaned, affinity.ring, classifier, dictionary, time, settings);

		SealReading best = readSimple(cleaned, affinity, classifier, dictionary, time, settings);
		if (partition && settings.partition() == PartitionMode.ARBITRATE) {
			if (!SealParser.hasStrayInk(affinity, ArbitrateStrayRadiusNorm)) return best;
			ParsedSeal split = SealParser.repartitionSigil(affinity,
				strokes -> DecompositionScorer.wholeness(strokes, affinity.ring, dictionary));
			return split == null ? best : arbitrate(best, readPlain(split, classifier, dictionary, time, settings));
		}
		if (best.spell.valid || !partition) return best;

		SealReading searched = readPartition(cleaned, affinity.ring, classifier, dictionary, time, settings);
		return searched.isBetterThan(best) ? searched : best;
	}

	private static SealReading arbitrate(SealReading simple, SealReading partitioned) {
		if (!partitioned.spell.valid) return simple;
		if (!simple.spell.valid) return partitioned;
		return java.util.Objects.equals(sigilId(partitioned), sigilId(simple)) ? partitioned : simple;
	}

	private static String sigilId(SealReading reading) {
		return reading.ast.primarySigil != null ? reading.ast.primarySigil.id() : null;
	}

	private static SealReading readPartition(DrawingSession cleaned, RingInfo ring, IGlyphClassifier classifier, GlyphDictionary dictionary,
		float time, RecognitionOptions settings) {
		ParsedSeal seal = SealParser.parsePartition(cleaned, ring,
			strokes -> DecompositionScorer.wholeness(strokes, ring, dictionary));
		return readPlain(seal, classifier, dictionary, time, settings);
	}

	private static SealReading readSimple(DrawingSession cleaned, ParsedSeal affinity, IGlyphClassifier classifier,
		GlyphDictionary dictionary, float time, RecognitionOptions settings) {
		SealReading best = readWithMergeHypothesis(affinity, classifier, dictionary, time, settings);
		if (best.spell.valid || !best.ast.ring.found) return best;

		ParsedSeal peeled = SealParser.peelLooseFromSigil(affinity);
		if (peeled != null) {
			SealReading peel = readPlain(peeled, classifier, dictionary, time, settings);
			if (peel.isBetterThan(best)) best = peel;
			if (best.spell.valid) return best;
		}

		SealReading radial = readWithMergeHypothesis(SealParser.parse(cleaned, GroupingMode.RADIAL), classifier, dictionary, time, settings);
		return radial.isBetterThan(best) ? radial : best;
	}

	private static SealReading readWithMergeHypothesis(ParsedSeal seal, IGlyphClassifier classifier, GlyphDictionary dictionary, float time,
		RecognitionOptions settings) {
		ParsedSeal merged = SealParser.mergeMiddleIntoSigil(seal);

		var candidates = new java.util.ArrayList<SymbolCandidate>(seal.allCandidates());
		var sessions = new java.util.ArrayList<DrawingSession>();
		for (var c : candidates) sessions.add(c.strokes);
		if (merged != null) sessions.add(merged.sigilCandidate.strokes);

		GlyphPrediction[] all = classifier.classify(sessions);
		var byCandidate = new java.util.IdentityHashMap<SymbolCandidate, GlyphPrediction>();
		for (int i = 0; i < candidates.size(); i++) byCandidate.put(candidates.get(i), all[i]);

		SealReading split = build(seal, byCandidate, dictionary, time, settings);
		if (merged == null) return split;

		byCandidate.put(merged.sigilCandidate, all[all.length - 1]);
		SealReading fused = build(merged, byCandidate, dictionary, time, settings);
		return fused.isBetterThan(split) ? fused : split;
	}

	private static SealReading readPlain(ParsedSeal seal, IGlyphClassifier classifier, GlyphDictionary dictionary, float time,
		RecognitionOptions settings) {
		var candidates = new java.util.ArrayList<SymbolCandidate>(seal.allCandidates());
		var sessions = new java.util.ArrayList<DrawingSession>();
		for (var c : candidates) sessions.add(c.strokes);
		GlyphPrediction[] all = classifier.classify(sessions);
		var byCandidate = new java.util.IdentityHashMap<SymbolCandidate, GlyphPrediction>();
		for (int i = 0; i < candidates.size(); i++) byCandidate.put(candidates.get(i), all[i]);
		return build(seal, byCandidate, dictionary, time, settings);
	}

	private static SealReading build(ParsedSeal seal, java.util.Map<SymbolCandidate, GlyphPrediction> byCandidate, GlyphDictionary dictionary, float time,
		RecognitionOptions settings) {
		var predictions = new java.util.ArrayList<GlyphPrediction>();
		for (var c : seal.allCandidates()) predictions.add(byCandidate.get(c));

		var reading = new SealReading();
		reading.predictions = predictions.toArray(GlyphPrediction[]::new);
		reading.ast = GlyphAstBuilder.build(seal, reading.predictions, dictionary, settings.secondOpinion());
		reading.spell = SpellCompiler.compile(reading.ast, time);
		return reading;
	}
}
