package dev.tamara1001.witchcraft.seal;

import dev.tamara1001.witchcraft.WitchCraft;
import dev.tamara1001.witchcraft.canvas.CanvasEntity;
import dev.tamara1001.witchcraft.canvas.CanvasFrame;
import dev.tamara1001.witchcraft.canvas.Ink;
import dev.tamara1001.witchcraft.core.compile.GlyphRecognition;
import dev.tamara1001.witchcraft.core.draw.StrokeCleaner;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.read.SealReader;
import dev.tamara1001.witchcraft.core.read.SealReading;
import dev.tamara1001.witchcraft.core.recognize.GlyphClassifier;
import dev.tamara1001.witchcraft.net.ReadingPayload;
import dev.tamara1001.witchcraft.spell.Spell;
import dev.tamara1001.witchcraft.spell.Spells;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Turns ink into spells. Reading a seal takes from tens to hundreds of milliseconds, so it runs in its own thread and
 * the result comes back to the server thread. The server reads what it stored: clients never say what they drew.
 */
public final class SealService {
	private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "WitchCraft seal reader");
		t.setDaemon(true);
		return t;
	});

	private SealService() {}

	/** Loads the model before the first seal, so it doesn't have to wait for it. */
	public static void warmUp() {
		READER.execute(() -> {
			long start = System.nanoTime();
			GlyphDictionary.bundled();
			GlyphClassifier.bundled();
			WitchCraft.LOGGER.info("Glyph model ready in {} ms", (System.nanoTime() - start) / 1_000_000);
		});
	}

	public static SealReading read(Ink ink) {
		var cleaned = StrokeCleaner.cleanSession(ink.toSession(), StrokeCleaner.DefaultTolerance, StrokeCleaner.DefaultSplineResolution);
		return SealReader.read(cleaned, GlyphClassifier.bundled(), GlyphDictionary.bundled(), 0f);
	}

	/** Reads the open page and, if the ring is closed, casts it. {@code author} may be null. */
	public static void read(CanvasEntity canvas, ServerPlayer author) {
		Ink ink = canvas.ink();
		var server = ((ServerLevel) canvas.level()).getServer();
		CompletableFuture.supplyAsync(() -> read(ink), READER).whenCompleteAsync((reading, error) -> {
			if (error != null) WitchCraft.LOGGER.error("Could not read the seal", error);
			// If the player kept drawing meanwhile, a newer reading is on its way.
			else if (!canvas.isRemoved() && canvas.ink() == ink) apply(canvas, reading, author);
		}, server);
	}

	private static void apply(CanvasEntity canvas, SealReading reading, ServerPlayer author) {
		var spell = reading.spell;
		if (author != null) ServerPlayNetworking.send(author, describe(canvas, reading));
		if (spell.active) {
			CanvasFrame frame = canvas.frame();
			var ring = reading.ast.ring;
			Spell cast = Spell.compile(canvas.getId(), canvas.getRandom().nextLong(), spell, frame,
				frame.point(canvas.style(), ring.center), ring.radius * canvas.style().side());
			canvas.setGlow(CanvasEntity.ACTIVE, spell.sigilId, cast.duration());
			Spells.cast((ServerLevel) canvas.level(), cast);
		} else canvas.setGlow(spell.prepared ? CanvasEntity.PREPARED : CanvasEntity.DARK, spell.sigilId == null ? "" : spell.sigilId, 0);
	}

	private static ReadingPayload describe(CanvasEntity canvas, SealReading reading) {
		var glyphs = new ArrayList<GlyphRecognition>();
		if (reading.ast.primarySigil != null) glyphs.add(reading.ast.primarySigil);
		glyphs.addAll(reading.ast.extraSigils);
		glyphs.addAll(reading.ast.signs);
		var labels = new ArrayList<ReadingPayload.Label>();
		for (GlyphRecognition g : glyphs) {
			if (labels.size() == 64) break;
			Vec2[] box = g.candidate.strokes.getBounds();
			Vec2 min = box[0], max = box[1];
			Vec2 at = Vec2.lerp(min, max, 0.5f);
			labels.add(new ReadingPayload.Label(g.id(), g.confidence, at.x(), at.y(), Vec2.distance(min, max) / 2));
		}
		String[] warnings = reading.spell.warnings;
		return new ReadingPayload(canvas.getId(), reading.spell.status, labels,
			warnings == null ? List.of() : List.of(warnings).subList(0, Math.min(16, warnings.length)));
	}
}
