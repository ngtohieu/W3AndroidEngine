package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.TestObjects;

/** A folder that the data have not is asked once whether it is there, not for each file; every other one as before. */
class MissingFolderTest {
	private static void write(final Path root, final String path, final String text) throws IOException {
		final Path file = root.resolve(path);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	/** The source, with a count of the questions for a file. */
	private static DataSource counted(final DataSource source, final AtomicInteger asked) {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					if (Arrays.asList("has", "read", "findFirst", "opener", "getResourceAsStream", "getFile", "originOf",
							"fileOnDisk").contains(method.getName())) {
						asked.incrementAndGet();
					}
					return method.invoke(source, args);
				});
	}

	@Test
	void aMissingFolderIsNotAskedForItsFiles(@TempDir final Path dir) throws IOException {
		write(dir, "Units/a.txt", "a");
		final AtomicInteger asked = new AtomicInteger();
		final SubdirDataSource missing = new SubdirDataSource(counted(new FolderDataSource(dir), asked), "Custom_V1\\",
				path -> path);
		for (int i = 0; i < 100; i++) {
			assertFalse(missing.has("units\\a.txt"));
			assertNull(missing.read("units\\a.txt"));
			assertNull(missing.findFirst("units\\a.txt", "units\\b.txt"));
			assertNull(missing.opener("units\\a.txt"));
			assertNull(missing.getResourceAsStream("units\\a.txt"));
			assertNull(missing.getFile("units\\a.txt"));
			assertNull(missing.originOf("units\\a.txt"));
			assertNull(missing.fileOnDisk("units\\a.txt"));
		}
		assertEquals(0, asked.get());
	}

	@Test
	void aFolderIsFoundInAnyCaseAndWithEitherSeparator(@TempDir final Path dir) throws IOException {
		write(dir, "custom_v1/Units/a.txt", "a");
		final DataSource data = new CompoundDataSource(Arrays.asList(new FolderDataSource(dir)));
		assertTrue(new SubdirDataSource(data, "Custom_V1\\").has("units\\a.txt"));
		assertTrue(new SubdirDataSource(new SubdirDataSource(data, "Custom_V1/"), "UNITS\\").has("A.txt"));
		assertFalse(data.mayHaveFolder("Custom_V\\"));
	}

	@Test
	void theFoldersAboveAFileAreThereAndNoOthers(@TempDir final Path dir) throws IOException {
		write(dir, "A/b/C/d.txt", "d");
		final DataSource data = new FolderDataSource(dir);
		assertTrue(data.mayHaveFolder(""));
		assertTrue(data.mayHaveFolder("a\\"));
		assertTrue(data.mayHaveFolder("a/B\\"));
		assertTrue(data.mayHaveFolder("A:b:c/"));
		assertFalse(data.mayHaveFolder("b\\"));
		assertFalse(data.mayHaveFolder("a\\c\\"));
		assertFalse(data.mayHaveFolder("a\\b\\c\\d.txt\\"));
	}

	/** Its hash index answers for a missing file at once, while a folder can only be found by reading every path. */
	@Test
	void theGameStorageIsNotReadThroughForAFolder() throws NoSuchMethodException {
		assertEquals(DataSource.class,
				CascDataSource.class.getMethod("mayHaveFolder", String.class).getDeclaringClass());
	}

	@Test
	void aFolderThatOnlyAnAliasNamesIsThere(@TempDir final Path dir) throws IOException {
		write(dir, "textures/real.blp", "a");
		write(dir, "filealiases.json", "[{\"src\":\"Melee_V1/Shown.blp\",\"dest\":\"Textures/real.blp\"}]");
		final DataSource data = new CompoundDataSource(Arrays.asList(new FolderDataSource(dir)));
		assertTrue(new SubdirDataSource(data, "Melee_V1\\").has("shown.blp"));
	}

	/** A map asks for dozens of folders at several sources, and the newer game has tens of thousands of aliases. */
	@Test
	void theAliasesAreReadThroughOnceForAllFolders(@TempDir final Path dir) throws IOException {
		write(dir, "textures/real.blp", "a");
		write(dir, "filealiases.json", "[{\"src\":\"Melee_V1/Shown.blp\",\"dest\":\"Textures/real.blp\"}]");
		final CompoundDataSource data = new CompoundDataSource(Arrays.asList(new FolderDataSource(dir)));
		final AtomicInteger readThrough = new AtomicInteger();
		TestObjects.set(data, "parsedAliases", new CascDataSource.ParsedAliases(null,
				new HashMap<String, String>(Collections.singletonMap("melee_v1\\shown.blp", "textures\\real.blp")) {
					@Override
					public Set<String> keySet() {
						readThrough.incrementAndGet();
						return super.keySet();
					}
				}));
		for (int i = 0; i < 50; i++) {
			assertFalse(data.mayHaveFolder("Custom_V" + i + "\\"));
			assertTrue(data.mayHaveFolder("Melee_V1/"));
		}
		assertEquals(1, readThrough.get());
	}

	@Test
	void aSourceAddedLaterBringsItsFolder(@TempDir final Path dir) throws IOException {
		write(dir, "game/a.txt", "a");
		write(dir, "more/Custom_V1/a.txt", "a");
		final CompoundDataSource data = new CompoundDataSource(
				Arrays.asList(new FolderDataSource(dir.resolve("game"))));
		final SubdirDataSource folder = new SubdirDataSource(data, "Custom_V1\\");
		assertFalse(folder.has("a.txt"));
		data.addSource(new FolderDataSource(dir.resolve("more")));
		assertTrue(folder.has("a.txt"));
	}
}
