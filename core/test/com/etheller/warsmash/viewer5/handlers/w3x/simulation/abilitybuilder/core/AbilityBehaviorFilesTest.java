package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Every word of the ability behavior files is one the engine reads: a key it does not know would be dropped silently. */
class AbilityBehaviorFilesTest {
	private final Gson gson = AbilityBuilderGsonBuilder.create();
	private final TreeSet<String> problems = new TreeSet<>();

	@Test
	void everyKeyAndConstantIsKnown() throws Exception {
		final List<Path> files;
		try (Stream<Path> stream = Files.list(Path.of("assets/abilityBehaviors"))) {
			files = stream.filter(file -> file.toString().endsWith(".json")).sorted().collect(Collectors.toList());
		}
		for (final Path file : files) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				check(this.gson.fromJson(reader, JsonElement.class), AbilityBuilderFile.class,
						file.getFileName().toString());
			}
		}
		assertEquals(Collections.emptyList(), new ArrayList<>(this.problems));
	}

	private void check(final JsonElement json, final Type type, final String where) throws Exception {
		final Class<?> raw = (Class<?>) (type instanceof ParameterizedType ? ((ParameterizedType) type).getRawType()
				: type);
		if (Collection.class.isAssignableFrom(raw)) {
			for (final JsonElement element : json.getAsJsonArray()) {
				check(element, ((ParameterizedType) type).getActualTypeArguments()[0], where);
			}
		}
		else if (Map.class.isAssignableFrom(raw)) {
			for (final Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
				check(entry.getValue(), ((ParameterizedType) type).getActualTypeArguments()[1], where);
			}
		}
		else if (raw.isEnum()) {
			if (this.gson.fromJson(json, type) == null) {
				this.problems.add(where + ": " + raw.getSimpleName() + " has no " + json);
			}
		}
		else if (json.isJsonObject()) {
			checkObject(json.getAsJsonObject(), type, raw, where);
		}
	}

	private void checkObject(final JsonObject json, final Type type, final Class<?> raw, final String where)
			throws Exception {
		Class<?> made = raw;
		String place = where;
		if (json.has("type") && ((raw == ABAction.class) || ABCallback.class.isAssignableFrom(raw))) {
			// Reading takes the type out of the object.
			made = this.gson.fromJson(json.deepCopy(), type).getClass();
		}
		else if (json.has("ids") && json.get("ids").isJsonArray()) {
			place = where + " " + json.get("ids").getAsJsonArray().get(0).getAsJsonObject().get("id").getAsString();
		}
		for (final Map.Entry<String, JsonElement> entry : json.entrySet()) {
			final Field field = field(made, entry.getKey());
			if (field != null) {
				check(entry.getValue(), field.getGenericType(), place);
			}
			else if ((made == raw) || !entry.getKey().equals("type")) {
				this.problems.add(place + ": " + made.getSimpleName() + " has no \"" + entry.getKey() + "\"");
			}
		}
	}

	private static Field field(final Class<?> type, final String name) {
		for (Class<?> declaring = type; declaring != null; declaring = declaring.getSuperclass()) {
			for (final Field field : declaring.getDeclaredFields()) {
				if (field.getName().equals(name) && !Modifier.isStatic(field.getModifiers())
						&& !Modifier.isTransient(field.getModifiers())) {
					return field;
				}
			}
		}
		return null;
	}
}
