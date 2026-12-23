package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The lines of the baseline profile of the Android app that name code of the engine or of a library of this module. A
 * line for a class or method that is gone is skipped without a word when the app is built, and the method that took its
 * place starts uncompiled.
 */
class BaselineProfileTest {
	private static final Pattern LINE = Pattern.compile("([HSP]*)L([^;]+);(?:->([^(]+)(\\(.*\\).+))?");
	/** Classes only the Android app has: its own module and the Android libraries. They cannot be looked up here. */
	private static final List<String> ANDROID_ONLY = List.of("androidx/", "com/etheller/warsmash/android/",
			"com/badlogic/gdx/backends/android/",
			"com/google/common/util/concurrent/ListenableFuture");

	@Test
	void everyLineNamesCodeThatExists() throws IOException {
		final List<String> stale = new ArrayList<>();
		final Map<String, Set<String>> members = new HashMap<>();
		int checked = 0;
		for (final String line : Files.readAllLines(profile())) {
			final Matcher matcher = LINE.matcher(line);
			assertTrue(matcher.matches(), line);
			// What the Android compiler makes of a lambda is not in the classes here, only the class it is made for.
			final boolean madeForAndroid = line.contains("$$ExternalSynthetic") || line.contains(";->$r8$")
					|| line.contains(";->-$$Nest$");
			final String owner = matcher.group(2).replaceFirst("\\$\\$ExternalSynthetic.*", "");
			if (ANDROID_ONLY.stream().anyMatch(owner::startsWith)) {
				continue;
			}
			checked++;
			final Set<String> ofOwner = members.computeIfAbsent(owner, BaselineProfileTest::membersOf);
			if ((ofOwner == null)
					|| (!madeForAndroid && (matcher.group(3) != null)
							&& !ofOwner.contains(unnumbered(matcher.group(3)) + matcher.group(4)))) {
				stale.add(line);
			}
		}
		assertTrue(checked > 10000, "lines checked: " + checked);
		assertEquals("", String.join("\n", stale));
	}

	@Test
	void noLineIsThereTwice() throws IOException {
		final Set<String> seen = new HashSet<>();
		final List<String> twice = new ArrayList<>();
		for (final String line : Files.readAllLines(profile())) {
			if (!seen.add(line.substring(line.indexOf('L')))) {
				twice.add(line);
			}
		}
		assertEquals(List.of(), twice);
	}

	/** The game stands still for a save and a player waits for a load, and both are mostly done once or twice a session. */
	@Test
	void savingAndLoadingAreCompiledAhead() throws IOException {
		final Set<String> there = new HashSet<>();
		for (final String line : Files.readAllLines(profile())) {
			there.add(line.substring(line.indexOf('L')));
		}
		final String save = "com/etheller/warsmash/viewer5/handlers/w3x/save/";
		final List<String> missing = new ArrayList<>();
		for (final String owner : List.of("SavedClassNames", "SavedGame", "SavedGame$Header", "SavedGame$Loading",
				"SavedGame$PlayerSlot", "SavedGame$ScopeThreads", "SavedGameRules", "SavedGameRules$Constant", "SavedInput",
				"SavedObjectGraph", "SavedObjectGraph$Bytes", "SavedObjectGraph$BytesData", "SavedObjectGraph$ClassInfo",
				"SavedObjectGraph$FieldPlan", "SavedObjectGraph$GzipPipe", "SavedObjectGraph$GzipPipe$Chunk",
				"SavedObjectGraph$IdentityIds", "SavedObjectGraph$ObjectAllocator", "SavedObjectGraph$Reader",
				"SavedObjectGraph$Table", "SavedObjectGraph$WrittenClass", "SavedObjectGraph$Writer",
				"SavedScriptPositions", "SavedScriptPositions$Mapping", "SavedScriptPositions$Program",
				"SavedScriptPositions$Recorder", "SavedScriptPositions$Table")) {
			for (final String member : membersOf(save + owner)) {
				final String line = "L" + save + owner + ";->" + member;
				if (!member.startsWith("lambda$") && !member.startsWith("access$") && !member.startsWith("<clinit>")
						&& !there.contains(line)) {
					missing.add("HP" + line);
				}
			}
		}
		assertEquals("", String.join("\n", missing));
	}

	/** A lambda without its number, which changes with every lambda written before it in the class. */
	private static String unnumbered(final String method) {
		return method.startsWith("lambda$") ? method.substring(0, method.lastIndexOf('$')) : method;
	}

	/** The working directory of the tests is the module or the project. */
	private static Path profile() {
		final Path inProject = Path.of("android", "baseline-prof.txt");
		return Files.exists(inProject) ? inProject : Path.of("..").resolve(inProject);
	}

	/** The name and descriptor of every method the class itself declares, or null when there is no such class. */
	private static Set<String> membersOf(final String internalName) {
		final Class<?> owner;
		try {
			owner = Class.forName(internalName.replace('/', '.'), false, BaselineProfileTest.class.getClassLoader());
		}
		catch (final ClassNotFoundException e) {
			return null;
		}
		final Set<String> members = new HashSet<>();
		// Reflection does not show the class initializer.
		members.add("<clinit>()V");
		for (final Constructor<?> constructor : owner.getDeclaredConstructors()) {
			members.add("<init>" + MethodType.methodType(void.class, constructor.getParameterTypes())
					.toMethodDescriptorString());
		}
		for (final Method method : owner.getDeclaredMethods()) {
			members.add(unnumbered(method.getName()) + MethodType.methodType(method.getReturnType(), method.getParameterTypes())
					.toMethodDescriptorString());
		}
		return members;
	}
}
