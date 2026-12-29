package dev.tamara1001.witchcraft;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LangTest {
	/** A broken language file does not stop the game: every name just turns into its key. */
	@Test
	void bothLanguagesHaveTheSameNames() throws Exception { assertEquals(keys("en_us"), keys("es_es")); }

	private static Set<String> keys(String language) throws Exception {
		try (var in = LangTest.class.getResourceAsStream("/assets/witchcraft/lang/" + language + ".json")) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet();
		}
	}
}
