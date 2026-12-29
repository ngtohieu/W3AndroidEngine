package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.StreamBytes;

/**
 * The fields a saved game holds, against the list of them in the test resources. A field added since needs its marker
 * ({@link SavedDefault}, or its class is a {@link SavedAddedFields}), a renamed one {@link SavedFormerly}; one of
 * another type or without its marker fails here until it has been judged and the list taken anew.
 */
class SavedFieldListTest {
	private static final String LIST = "saved-fields.txt";
	private static final Path WRITTEN = Paths.get("build", LIST);

	private static String nameOf(final Class<?> type) {
		return type.getName();
	}

	/** The fields of a class itself by name, without the outer object, which only some compilers keep when unused. */
	private static Map<String, Field> ownFields(final Class<?> type) {
		final Map<String, Field> fields = new TreeMap<>();
		for (final Field field : SavedObjectGraph.fieldsOf(type)) {
			if ((field.getDeclaringClass() == type) && !field.getName().startsWith("this$")) {
				fields.put(field.getName(), field);
			}
		}
		return fields;
	}

	private static Map<String, Class<?>> savedClasses() throws Exception {
		final Set<Class<?>> reachable = new HashSet<>();
		SavedFieldAuditTest.audit(new TreeSet<>(), new TreeSet<>(), new TreeSet<>(), reachable);
		final Map<String, Class<?>> classes = new TreeMap<>();
		for (final Class<?> type : reachable) {
			for (Class<?> current = type; (current != null)
					&& !current.getName().startsWith("java."); current = current.getSuperclass()) {
				classes.put(nameOf(current), current);
			}
		}
		return classes;
	}

	/** A line of each class, and after it one of each of its fields: a tab, the name, a space, the type. */
	private static String listOf(final Map<String, Class<?>> classes) {
		final StringBuilder list = new StringBuilder();
		for (final Map.Entry<String, Class<?>> type : classes.entrySet()) {
			list.append(type.getKey()).append('\n');
			for (final Map.Entry<String, Field> field : ownFields(type.getValue()).entrySet()) {
				list.append('\t').append(field.getKey()).append(' ').append(field.getValue().getType().getName())
						.append('\n');
			}
		}
		return list.toString();
	}

	private static Map<String, Map<String, String>> parse(final String list) {
		final Map<String, Map<String, String>> classes = new TreeMap<>();
		Map<String, String> fields = null;
		for (final String line : list.split("\r?\n")) {
			if (line.startsWith("\t")) {
				final int space = line.indexOf(' ');
				fields.put(line.substring(1, space), line.substring(space + 1));
			}
			else if (!line.isEmpty()) {
				fields = new TreeMap<>();
				classes.put(line, fields);
			}
		}
		return classes;
	}

	/** What an older save cannot fill, or fills with something else than the class means. */
	static Set<String> problems(final Map<String, Map<String, String>> listed, final Map<String, Class<?>> classes) {
		final Set<String> problems = new TreeSet<>();
		for (final Map.Entry<String, Map<String, String>> entry : listed.entrySet()) {
			final Class<?> type = classes.get(entry.getKey());
			if (type == null) {
				problems.add(entry.getKey() + ": the class is gone or renamed");
				continue;
			}
			final Map<String, Field> fields = ownFields(type);
			final Set<String> formerNames = new HashSet<>();
			for (final Field field : fields.values()) {
				final SavedFormerly formerly = field.getAnnotation(SavedFormerly.class);
				if (formerly != null) {
					formerNames.addAll(Arrays.asList(formerly.value()));
				}
				final String was = entry.getValue().get(field.getName());
				if (was == null) {
					if ((formerly == null) && (field.getAnnotation(SavedDefault.class) == null)
							&& !SavedAddedFields.class.isAssignableFrom(type)) {
						problems.add(entry.getKey() + "#" + field.getName() + ": added without a marker");
					}
				}
				else if (!was.equals(field.getType().getName())) {
					problems.add(entry.getKey() + "#" + field.getName() + ": was " + was + ", is "
							+ field.getType().getName());
				}
			}
			for (final String name : entry.getValue().keySet()) {
				if (!fields.containsKey(name) && !formerNames.contains(name)) {
					problems.add(entry.getKey() + "#" + name + ": gone or renamed");
				}
			}
		}
		return problems;
	}

	@Test
	void theFieldsOfASaveAreThoseOfTheList() throws Exception {
		final Map<String, Class<?>> classes = savedClasses();
		Files.createDirectories(WRITTEN.getParent());
		Files.write(WRITTEN, listOf(classes).getBytes(StandardCharsets.UTF_8));
		final Set<String> problems = problems(parse(listInTheResources()), classes);
		assertTrue(problems.isEmpty(),
				"Older saves lack these or hold them otherwise:\n" + String.join("\n", problems)
						+ "\nGive an added field @SavedDefault (or its class SavedAddedFields) and a renamed one"
						+ " @SavedFormerly. If an older save loads as it is, take the list anew: copy core/" + WRITTEN
						+ " over core/test-resources/" + LIST);
	}

	private static String listInTheResources() throws IOException {
		try (InputStream in = SavedFieldListTest.class.getResourceAsStream("/" + LIST)) {
			assertTrue(in != null, "copy core/" + WRITTEN + " to core/test-resources/" + LIST);
			return new String(StreamBytes.readAll(in), StandardCharsets.UTF_8);
		}
	}

	static class Changed {
		int kept;
		int plain;
		@SavedDefault("5")
		int marked;
		@SavedFormerly("before")
		int renamed;
		long retyped;
	}

	static class ChangedWithHook implements SavedAddedFields {
		int plain;

		@Override
		public void initAddedFields(final Set<String> fieldNames) {
		}
	}

	@Test
	void anAddedARenamedAndARetypedFieldAreTold() {
		final Map<String, Class<?>> classes = new TreeMap<>();
		classes.put("Changed", Changed.class);
		classes.put("ChangedWithHook", ChangedWithHook.class);
		final Map<String, Map<String, String>> listed = parse("Changed\n\tkept int\n\tbefore int\n\tretyped int\n"
				+ "\tlost int\nChangedWithHook\nRemoved\n");
		assertEquals(new TreeSet<>(Arrays.asList("Changed#plain: added without a marker",
				"Changed#retyped: was int, is long", "Changed#lost: gone or renamed",
				"Removed: the class is gone or renamed")), problems(listed, classes));
	}
}
