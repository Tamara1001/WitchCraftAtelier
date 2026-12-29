package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import java.util.List;

public interface IGlyphClassifier {
	GlyphPrediction[] classify(List<DrawingSession> candidates);
}
