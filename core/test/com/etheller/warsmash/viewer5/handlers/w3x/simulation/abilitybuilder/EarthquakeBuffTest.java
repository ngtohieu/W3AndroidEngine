package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The slow of Earthquake is a harmful buff held like an aura's, so that Spell Steal cannot take it. */
class EarthquakeBuffTest {
	@Test
	void theSlowIsHarmfulAndIsNotTaken() throws IOException {
		final JsonElement file = JsonParser.parseString(Files.readString(
				Path.of("assets/abilityBehaviors/TerrainDeform.json"), StandardCharsets.UTF_8));
		for (final JsonElement ability : file.getAsJsonObject().getAsJsonArray("abilityList")) {
			final JsonObject entry = ability.getAsJsonObject();
			if (entry.getAsJsonArray("ids").get(0).getAsJsonObject().get("id").getAsString().equals("AOeq")) {
				final JsonObject slow = find(entry, "createTimedBuff");
				assertFalse(slow.getAsJsonObject("positive").get("value").getAsBoolean());
				assertTrue(slow.getAsJsonObject("aura").get("value").getAsBoolean());
				return;
			}
		}
		assertEquals("AOeq", "not found");
	}

	private static JsonObject find(final JsonElement element, final String type) {
		if (element.isJsonObject()) {
			final JsonObject object = element.getAsJsonObject();
			if (object.has("type") && object.get("type").isJsonPrimitive()
					&& object.get("type").getAsString().equals(type)) {
				return object;
			}
			for (final String key : object.keySet()) {
				final JsonObject found = find(object.get(key), type);
				if (found != null) {
					return found;
				}
			}
		}
		else if (element.isJsonArray()) {
			final JsonArray array = element.getAsJsonArray();
			for (final JsonElement each : array) {
				final JsonObject found = find(each, type);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
