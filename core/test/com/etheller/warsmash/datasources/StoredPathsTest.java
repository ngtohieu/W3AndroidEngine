package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import javax.management.ObjectName;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The list of the files of an unpacked game: what is found by which name, and that it is not a string for each. */
class StoredPathsTest {
	@TempDir
	Path temp;

	private static String find(final StoredPaths paths, final String path) {
		final int hash = path.toLowerCase(Locale.US).hashCode();
		final String found = paths.find(path, hash);
		assertTrue((found == null) || paths.hasHash(hash));
		return found;
	}

	@Test
	void aFileIsFoundInAnyLetterCaseAndTheLastOfTwinsWins() {
		final List<String> stored = Arrays.asList("Units/Human/Footman.MDX", "a/ONE.txt", "a/one.txt", "a/One.txt",
				"\u017Demaitija/\u0160uo.blp", "c/\u212Aelvin.mdx", "top.j");
		final StoredPaths paths = new StoredPaths(stored);
		assertEquals(stored, paths.list());
		assertEquals("Units/Human/Footman.MDX", find(paths, "units/HUMAN/footman.mdx"));
		assertEquals("a/One.txt", find(paths, "A/one.TXT"));
		assertEquals("\u017Demaitija/\u0160uo.blp", find(paths, "\u017EEMAITIJA/\u0161UO.BLP"));
		assertEquals("c/\u212Aelvin.mdx", find(paths, "c/kelvin.mdx"));
		assertEquals("top.j", find(paths, "top.j"));
		assertNull(find(paths, "units/human/footman.mdl"));
		assertNull(find(paths, "units/human"));
		assertNull(find(paths, ""));
		assertEquals(new HashSet<>(Arrays.asList("a/ONE.txt", "a/one.txt", "a/One.txt")), paths.caseTwins);
		assertNull(new StoredPaths(Collections.singletonList("a")).caseTwins);
		assertNull(find(new StoredPaths(Collections.emptyList()), "a"));
	}

	@Test
	void manyFilesAreFoundAsInAMapOfTheirNames() {
		final Random random = new Random(5);
		final List<String> stored = new ArrayList<>();
		final Map<String, String> map = new HashMap<>();
		for (int i = 0; i < 20000; i++) {
			// "Aa" and "BB" have one hash code, so some of the different names have too
			final StringBuilder name = new StringBuilder("F").append(random.nextInt(40)).append('/');
			for (int k = 0; k < 8; k++) {
				name.append(new String[] { "q2", "pQ", "x", "X" }[random.nextInt(4)]);
			}
			stored.add(name.toString());
			map.put(name.toString().toLowerCase(Locale.US), name.toString());
		}
		final StoredPaths paths = new StoredPaths(stored);
		for (final String name : stored) {
			assertEquals(map.get(name.toLowerCase(Locale.US)), find(paths, name));
			final String other = name.toUpperCase(Locale.US) + "x";
			assertEquals(map.get(other.toLowerCase(Locale.US)), find(paths, other));
		}
	}

	private static long strings() throws Exception {
		final String histogram = (String) ManagementFactory.getPlatformMBeanServer().invoke(
				new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
				new Object[] { new String[0] }, new String[] { String[].class.getName() });
		for (final String line : histogram.split("\n")) {
			final String[] parts = line.trim().split("\\s+");
			if ((parts.length > 3) && parts[3].equals("java.lang.String")) {
				return Long.parseLong(parts[1]);
			}
		}
		throw new AssertionError(histogram);
	}

	@Test
	void theFilesOfAnUnpackedGameAreNotKeptAsStrings() throws Exception {
		final File game = Files.createDirectory(this.temp.resolve("game")).toFile();
		final int files = 60000;
		FolderIndexStore.use(this.temp.resolve("index").toFile());
		try {
			save(game, files);
			final long before = strings();
			final FolderDataSource source = new FolderDataSource(game.toPath());
			final long kept = strings() - before;
			assertEquals(files, source.getListfile().size());
			assertTrue(source.has("units\\model7\\TEXTURE59007.BLP"));
			assertTrue(kept < (files / 4), kept + " strings for " + files + " files");
		}
		finally {
			FolderDataSource.dropIndex(game);
			FolderIndexStore.use(null);
		}
	}

	private static void save(final File game, final int files) {
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < files; i++) {
			names.add("Units" + File.separator + "Model" + (i % 1000) + File.separator + "Texture" + i + ".blp");
		}
		FolderIndexStore.save(game, new FolderSignature(), names);
	}
}
