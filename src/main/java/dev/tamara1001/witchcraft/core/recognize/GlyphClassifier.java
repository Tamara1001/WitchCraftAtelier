package dev.tamara1001.witchcraft.core.recognize;

import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.onnx.OnnxModel;
import dev.tamara1001.witchcraft.core.onnx.OnnxRuntime;
import dev.tamara1001.witchcraft.core.onnx.Tensor;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The neural reader. Every candidate is rasterized in eight rotations, classified, and averaged, so a glyph is
 * read the same whichever way it was drawn. A second output of the network gives how far it is turned.
 *
 * <p>Slow enough (tens of milliseconds) that callers should stay off the render thread. Thread safe.
 */
public final class GlyphClassifier implements IGlyphClassifier {
	private static final String MODEL_FOLDER = "/witchcraft/model/";

	private final OnnxRuntime network;
	/** Which way the angle output turns when the drawing does. */
	private int poseSign;
	/** Angle the network gives to each class in its upright template. NaN where there is no template. */
	private float[] canonicalAngles;

	private GlyphClassifier(OnnxRuntime network) { this.network = network; }

	/** Holder so the model is read and calibrated once, on first use. */
	private static final class Bundled { static final GlyphClassifier INSTANCE = load(); }

	public static GlyphClassifier bundled() { return Bundled.INSTANCE; }

	private static GlyphClassifier load() {
		var model = new OnnxModel(resource("glyph-recognizer.onnx"), GlyphClassifier::resource);
		var classifier = new GlyphClassifier(new OnnxRuntime(model));
		classifier.calibratePose(GlyphDictionary.bundled().templateSessions());
		return classifier;
	}

	private static byte[] resource(String name) {
		try (InputStream in = GlyphClassifier.class.getResourceAsStream(MODEL_FOLDER + name)) {
			if (in == null) throw new IOException("Missing resource " + name);
			return in.readAllBytes();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private record Readings(GlyphPrediction[] predictions, float[][] angles) {}

	@Override
	public GlyphPrediction[] classify(List<DrawingSession> candidates) {
		Readings readings = run(candidates);
		for (int c = 0; c < candidates.size(); c++) {
			GlyphPrediction prediction = readings.predictions[c];
			float canonical = canonicalAngles[prediction.bestIndex];
			if (Float.isNaN(canonical)) continue;
			float pose = PoseMath.aggregate(readings.angles[c], ClassificationMath.TtaRotationsDeg, poseSign);
			prediction.rotationDeg = PoseMath.normalize(poseSign * PoseMath.signedDelta(canonical, pose));
		}
		return readings.predictions;
	}

	private void calibratePose(DrawingSession[] templates) {
		var indices = new ArrayList<Integer>();
		var sessions = new ArrayList<DrawingSession>();
		for (int i = 0; i < templates.length; i++) {
			if (templates[i] == null || templates[i].isEmpty()) continue;
			indices.add(i);
			sessions.add(templates[i]);
		}
		float[][] angles = run(sessions).angles;

		float[] rotations = ClassificationMath.TtaRotationsDeg;
		float plus = 0f, minus = 0f;
		for (float[] outputs : angles) {
			plus += PoseMath.concentration(PoseMath.deRotate(outputs, rotations, 1));
			minus += PoseMath.concentration(PoseMath.deRotate(outputs, rotations, -1));
		}
		poseSign = plus >= minus ? 1 : -1;

		canonicalAngles = new float[templates.length];
		Arrays.fill(canonicalAngles, Float.NaN);
		for (int k = 0; k < angles.length; k++)
			canonicalAngles[indices.get(k)] = PoseMath.aggregate(angles[k], rotations, poseSign);
	}

	private Readings run(List<DrawingSession> candidates) {
		float[] rotations = ClassificationMath.TtaRotationsDeg;
		int count = candidates.size(), turns = rotations.length;
		int classes = GlyphDictionary.bundled().classCount();
		var logits = new float[count * turns * classes];
		var angles = new float[count][turns];

		IntStream.range(0, count * turns).parallel().forEach(row -> {
			int c = row / turns, r = row % turns;
			float[] image = TensorRasterizer.rasterize(candidates.get(c), rotations[r]);
			var out = network.run(Tensor.ofFloats(image, 1, 1, TensorRasterizer.Size, TensorRasterizer.Size));
			System.arraycopy(out.get("class_logits").floats(), 0, logits, row * classes, classes);
			float[] angle = out.get("angle").floats();
			angles[c][r] = PoseMath.angleFromSinCos(angle[0], angle[1]);
		});
		return new Readings(ClassificationMath.aggregateTta(logits, count, turns, classes), angles);
	}
}
