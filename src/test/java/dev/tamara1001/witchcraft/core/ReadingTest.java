package dev.tamara1001.witchcraft.core;

import dev.tamara1001.witchcraft.core.compile.ElementType;
import dev.tamara1001.witchcraft.core.compile.PlanPrimitive;
import dev.tamara1001.witchcraft.core.draw.DrawingSession;
import dev.tamara1001.witchcraft.core.draw.Stroke;
import dev.tamara1001.witchcraft.core.glyph.GlyphDictionary;
import dev.tamara1001.witchcraft.core.glyph.GlyphKind;
import dev.tamara1001.witchcraft.core.math.Vec2;
import dev.tamara1001.witchcraft.core.read.SealReading;
import dev.tamara1001.witchcraft.core.recognize.GlyphClassifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** From strokes to spell, the whole way through the real model. */
class ReadingTest {
	private static final float RING = 0.4f;

	@ParameterizedTest
	@ValueSource(strings = { "earth_solo", "fire_columnas_bien", "fire_columnas_mal" })
	void readsSealsRecordedInTheOriginalGame(String name) throws Exception {
		var fixture = Seals.fixture(name);
		SealReading reading = Seals.read(Seals.strokesOf(fixture));
		assertTrue(reading.spell.valid, reading.spell.status);
		assertEquals(fixture.getAsJsonObject("expect").get("sigil").getAsString(), reading.ast.primarySigil.id());
	}

	/** Numbers the Unity build wrote down when this seal was recorded. */
	@Test
	void compilesTheSameSpellAsTheOriginalGame() throws Exception {
		var spell = Seals.read(Seals.strokesOf(Seals.fixture("earth_solo"))).spell;
		assertEquals(ElementType.EARTH, spell.element);
		assertEquals(2.01f, spell.effectScale, 0.01f);
		assertEquals(7.1f, spell.duration, 0.1f);
		assertEquals(0.61f, spell.force, 0.01f);
		assertEquals(0.74f, spell.focus, 0.01f);
		assertEquals(0.33f, spell.spread, 0.01f);
		assertEquals(0.40f, spell.range, 0.01f);
		assertEquals(0.92f, spell.quality, 0.01f);
		assertEquals(0.89f, spell.stability, 0.01f);
	}

	@Test
	void recognizesEveryGlyphItWasTrainedOn() {
		var dictionary = GlyphDictionary.bundled();
		var missed = new ArrayList<String>();
		DrawingSession[] templates = dictionary.templateSessions();
		for (int i = 0; i < templates.length; i++) {
			var prediction = GlyphClassifier.bundled().classify(List.of(templates[i]))[0];
			if (prediction.bestIndex != i) missed.add(dictionary.get(i).id + " as " + dictionary.get(prediction.bestIndex).id);
		}
		assertEquals(26, templates.length);
		assertEquals(List.of(), missed);
	}

	@Test
	void openRingOnlyPreparesTheSpell() {
		var open = new DrawingSession();
		open.addStroke(Seals.circle(Seals.CENTER, RING, 310f));
		Seals.glyph(open, "fire", Seals.CENTER, 0.24f, 0f);
		var prepared = Seals.read(open).spell;
		assertTrue(prepared.valid, prepared.status);
		assertTrue(prepared.prepared);
		assertFalse(prepared.active);

		var closed = new DrawingSession();
		closed.addStroke(Seals.circle(Seals.CENTER, RING, 360f));
		Seals.glyph(closed, "fire", Seals.CENTER, 0.24f, 0f);
		assertTrue(Seals.read(closed).spell.active);
	}

	/** Four columns turned towards the sigil push along the normal of the canvas: a jet. */
	@Test
	void inwardColumnsMakeAJet() {
		var session = new DrawingSession();
		session.addStroke(Seals.circle(Seals.CENTER, RING, 360f));
		Seals.glyph(session, "fire", Seals.CENTER, 0.22f, 0f);
		for (int k = 0; k < 4; k++) {
			double a = Math.toRadians(90 * k);
			Vec2 at = Seals.CENTER.plus(new Vec2((float) Math.cos(a), (float) Math.sin(a)).times(RING * 0.74f));
			Seals.glyph(session, "column", at, 0.13f, 90f * k + 90f);
		}
		var reading = Seals.read(session);
		assertTrue(reading.spell.valid, reading.spell.status);
		assertEquals(4, reading.ast.signs.size());
		assertTrue(reading.spell.plan.has(PlanPrimitive.JET), () -> reading.spell.plan.primitives + " " + reading.spell.plan.aim);
		assertTrue(reading.spell.plan.aim.z() > 0.5f, () -> "aim " + reading.spell.plan.aim);
	}

	@Test
	void anEmptyPageOrAScribbleIsNotASpell() {
		assertFalse(Seals.read(new DrawingSession()).spell.valid);
		var line = new DrawingSession();
		line.addStroke(new Stroke(new ArrayList<>(List.of(new Vec2(0.1f, 0.1f), new Vec2(0.5f, 0.2f), new Vec2(0.9f, 0.8f)))));
		assertFalse(Seals.read(line).spell.valid);
	}

	@Test
	void dictionaryHasSigilsAndSigns() {
		var dictionary = GlyphDictionary.bundled();
		assertEquals(GlyphKind.SIGIL, dictionary.get("fire").kind);
		assertEquals("inward", dictionary.get("column").semantic.directionMode);
		assertEquals(GlyphKind.UNKNOWN, dictionary.get("no_such_glyph").kind);
	}
}
