package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.TestArchive;

import mpq.MPQArchive;

/** Damaged models, tables and scripts name files no source has, some of them no file at all: they are only not found. */
class OddNamesTest {
	private static final byte[] FILE = { 1, 2, 3 };
	private static final String[] ODD = { "", " ", ".", "..", "\\", "/", "\0", "a\0b.blp", "..\\..\\file.blp",
			"C:\\file.blp", "\\\\host\\file.blp", "Units\\", "Units\\\\\\", "\uD800.blp", "\uFFFF\u0001", "\n", "*?<>|\":",
			"%00%s{0}", "(listfile)x", "x".repeat(300) + ".blp", "x\\".repeat(5000), "\u00fc".repeat(70000) };

	@TempDir
	Path folder;

	private List<DataSource> sources() throws Exception {
		Files.createDirectories(this.folder.resolve("Units"));
		Files.write(this.folder.resolve("Units").resolve("File.blp"), FILE);
		final SeekableInMemoryByteChannel archive = new SeekableInMemoryByteChannel(
				TestArchive.archive(Map.of("Units\\File.blp", FILE)));
		final DataSource folderSource = new FolderDataSource(this.folder);
		final DataSource archiveSource = new MpqDataSource(new MPQArchive(archive), archive);
		return Arrays.asList(folderSource, archiveSource, new CompoundDataSource(List.of(archiveSource, folderSource)));
	}

	@Test
	void aNameNoFileHasIsNotFound() throws Exception {
		for (final DataSource source : sources()) {
			for (final String name : ODD) {
				final String where = source.getClass().getSimpleName() + ": "
						+ name.substring(0, Math.min(name.length(), 20));
				assertFalse(source.has(name), where);
				assertNull(source.getResourceAsStream(name), where);
				assertNull(source.read(name), where);
				assertNull(source.findFirst(name, name + ".tga"), where);
			}
		}
	}

	@Test
	void theCaseAndTheSlashesOfANameDoNotMatter() throws Exception {
		for (final DataSource source : sources()) {
			for (final String name : new String[] { "Units\\File.blp", "units/file.blp", "UNITS\\FILE.BLP" }) {
				assertTrue(source.has(name), source.getClass().getSimpleName() + ": " + name);
				assertArrayEquals(FILE, content(source, name));
				assertEquals(FILE.length, source.read(name).remaining());
			}
		}
	}

	private static byte[] content(final DataSource source, final String name) throws IOException {
		try (InputStream stream = source.getResourceAsStream(name)) {
			return stream.readAllBytes();
		}
	}
}
