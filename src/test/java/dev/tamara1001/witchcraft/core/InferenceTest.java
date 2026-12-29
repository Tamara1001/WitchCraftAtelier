package dev.tamara1001.witchcraft.core;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.onnx.OnnxModel;
import dev.tamara1001.witchcraft.core.onnx.OnnxRuntime;
import dev.tamara1001.witchcraft.core.onnx.Tensor;
import dev.tamara1001.witchcraft.core.recognize.TensorRasterizer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The pure Java inference must give what the official ONNX Runtime gives. */
class InferenceTest {
	private static final Path MODEL = Path.of("src/main/resources/witchcraft/model");

	private static byte[] read(String name) {
		try {
			return Files.readAllBytes(MODEL.resolve(name));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Test
	void matchesOnnxRuntimeOnEveryTemplate() throws Exception {
		var ours = new OnnxRuntime(new OnnxModel(read("glyph-recognizer.onnx"), InferenceTest::read));
		var env = OrtEnvironment.getEnvironment();
		try (OrtSession reference = env.createSession(MODEL.resolve("glyph-recognizer.onnx").toString())) {
			int compared = 0;
			for (DrawingSession template : GlyphDictionary.bundled().templateSessions()) {
				if (template == null) continue;
				float[] image = TensorRasterizer.rasterize(template, 30f);
				var mine = ours.run(Tensor.ofFloats(image, 1, 1, TensorRasterizer.Size, TensorRasterizer.Size));
				long[] shape = { 1, 1, TensorRasterizer.Size, TensorRasterizer.Size };
				try (var input = OnnxTensor.createTensor(env, FloatBuffer.wrap(image), shape);
					var theirs = reference.run(Map.of("image", input))) {
					for (String output : new String[] { "class_logits", "angle", "scale", "center" }) {
						float[] expected = ((float[][]) theirs.get(output).orElseThrow().getValue())[0];
						assertArrayEquals(expected, mine.get(output).floats(), 0.05f, output);
					}
				}
				compared++;
			}
			assertEquals(26, compared);
		}
	}
}
