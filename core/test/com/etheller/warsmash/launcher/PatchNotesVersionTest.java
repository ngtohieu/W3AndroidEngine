package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;

import com.nikoltu.w3prep.FolderAccess;

class PatchNotesVersionTest {
	private static String newest(final String text, final String best) throws IOException {
		return PatchNotesVersion.newest(new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1)), best);
	}

	@Test
	void newestHeadingWins() throws IOException {
		final String notes = "---\nPatch 1.21b\n---\nPatch 1.21\n  patch 1.03 and patch 1.04.\nPatch 1.20e\n";
		assertEquals("1.21b", newest(notes, ""));
	}

	@Test
	void testRealmHeadingAndProseAreIgnored() throws IOException {
		assertEquals("1.24e", newest("Patch 1.25 (PTR)\nPatch 1.24e\npatch to version 1.99, in that order.\n", ""));
	}

	@Test
	void headingsOfOtherLanguagesCount() throws IOException {
		assertEquals("1.21b", newest("Parche 1.21b\nParche 1.21\n", ""));
		final byte[] korean = "\ud328\uce58 1.24e\n".getBytes(StandardCharsets.UTF_8);
		assertEquals("1.24e", PatchNotesVersion.newest(new ByteArrayInputStream(korean), ""));
		final byte[] russian = "\u0412\u0435\u0440\u0441\u0438\u044f 1.23a \n".getBytes("windows-1251");
		assertEquals("1.23a", PatchNotesVersion.newest(new ByteArrayInputStream(russian), ""));
	}

	@Test
	void proseBrokenBeforeAVersionIsNoHeading() throws IOException {
		assertEquals("1.21", newest("Patch 1.21\nfixed since\npatch 1.99\n- 1.98\nAs of patch 1.97\nBalance, 1.96\n"
				+ "Parche 1.95 (PTR)\nGame version: 1.94\n", ""));
	}

	@Test
	void bestOfTwoHistories() throws IOException {
		assertEquals("1.21b", newest("Patch 1.20e\n", newest("Patch 1.21b\n", "")));
		assertEquals("1.21b", newest("Patch 1.21b\n", newest("Patch 1.20e\n", "")));
	}

	@Test
	void noHeadingNamesNothing() throws IOException {
		assertEquals("", newest("no history here\n", ""));
		assertEquals("", PatchNotesVersion.shown(""));
	}

	@Test
	void historyEndsAt126() {
		assertEquals("1.21b", PatchNotesVersion.shown("1.21b"));
		assertEquals("1.26+", PatchNotesVersion.shown("1.26"));
	}

	@Test
	void unknownVersionText() {
		assertTrue(PatchNotesVersion.isUnknown("unknown"));
		assertTrue(PatchNotesVersion.isUnknown(""));
		assertFalse(PatchNotesVersion.isUnknown("1.21"));
		assertTrue(PatchNotesVersion.isNotes("Patch-TFT.txt"));
	}

	@Test
	void installFolderReadThroughTheAccessLayerNamesItsVersion() throws IOException {
		final File dir = Files.createTempDirectory("install").toFile();
		try {
			Files.write(new File(dir, "Patch.txt").toPath(), "Patch 1.21b\n".getBytes(StandardCharsets.ISO_8859_1));
			assertEquals("1.21b", PatchNotesVersion.ofInstall(FolderAccess.of(dir.toPath())));
			assertEquals("", PatchNotesVersion.ofInstall(FolderAccess.of(Files.createTempDirectory("empty"))));
		}
		finally {
			for (final File file : dir.listFiles()) {
				file.delete();
			}
			dir.delete();
		}
	}

	@Test
	void folderWithMarkerSayingUnknownShowsNotesVersion() throws IOException {
		final File dir = Files.createTempDirectory("notes").toFile();
		try {
			Files.write(new File(dir, "patch-tft.txt").toPath(), "Patch 1.21b\n".getBytes(StandardCharsets.ISO_8859_1));
			Files.write(new File(dir, "w3-datapacker.txt").toPath(),
					"tool=t\ngameVersion=unknown\nentries=2\n".getBytes(StandardCharsets.UTF_8));
			assertEquals("1.21b", PatchNotesVersion.ofFolder(dir));
			assertEquals("1.21b", DataFolderCheck.folderGameVersion(dir));
		}
		finally {
			for (final File file : dir.listFiles()) {
				file.delete();
			}
			dir.delete();
		}
	}
}
