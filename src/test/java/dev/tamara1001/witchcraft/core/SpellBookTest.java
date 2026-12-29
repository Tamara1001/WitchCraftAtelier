package dev.tamara1001.witchcraft.core;

import dev.tamara1001.witchcraft.seal.SpellBook;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Every recipe of the grimoire, drawn as the guide shows it, has to be read back as the same recipe. */
class SpellBookTest {
	static Stream<String> recipes() { return SpellBook.all().stream().map(SpellBook.Recipe::id); }

	@ParameterizedTest
	@MethodSource("recipes")
	void readsItsOwnGuide(String id) {
		var recipe = SpellBook.get(id);
		var reading = Seals.read(SpellBook.strokes(recipe, Seals.CENTER, 0.44f));
		assertNotNull(reading.ast.primarySigil, "no sigil");
		assertEquals(recipe.sigil(), reading.ast.primarySigil.id());
		assertEquals(recipe.signs().stream().map(SpellBook.Sign::id).sorted().toList(), reading.ast.signs.stream().map(g -> g.id()).sorted().toList());
		assertEquals("status.witchcraft.active", reading.spell.status);
	}
}
