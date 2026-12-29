package dev.tamara1001.witchcraft.core.compile;

import dev.tamara1001.witchcraft.core.parse.RingInfo;
import java.util.List;

public class GlyphAST {
	public RingInfo ring;
	public GlyphRecognition primarySigil;
	public final List<GlyphRecognition> extraSigils = new java.util.ArrayList<>();
	public final List<GlyphRecognition> signs = new java.util.ArrayList<>();
	public final List<GlyphRecognition> unknowns = new java.util.ArrayList<>();
	public final List<String> warnings = new java.util.ArrayList<>();
	public GlobalMetrics metrics;

	public void warn(String key) {
		if (!warnings.contains(key)) warnings.add(key);
	}
}
