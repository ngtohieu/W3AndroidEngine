package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

class SoundLabelFilesTest {
	private static String[] filesOf(final String directory, final String names) {
		final DataTable table = new DataTable(null);
		final Element row = new Element("FootmanDeath", table);
		row.setField("FileNames", names);
		row.setField("DirectoryBase", directory);
		table.put("FootmanDeath", row);
		return (String[]) TestObjects.get(UnitSound.create(null, table, "Footman", "Death"), "unresolvedFiles");
	}

	@Test
	void commasAndSpacesDivideTheFiles() {
		assertArrayEquals(new String[] { "a.wav", "b.wav", "c.wav" }, SoundLabelFiles.names("a.wav,b.wav c.wav"));
		assertArrayEquals(new String[] { "a.wav", "b.wav" }, SoundLabelFiles.names(" a.wav, b.wav ,"));
		assertArrayEquals(new String[0], SoundLabelFiles.names(""));
	}

	@Test
	void theFolderNeedsNoBackslash() {
		assertEquals("Units\\Human\\a.wav", SoundLabelFiles.path("Units\\Human", "a.wav"));
		assertEquals("Units\\Human\\a.wav", SoundLabelFiles.path("Units\\Human\\", "a.wav"));
		assertEquals("a.wav", SoundLabelFiles.path("", "a.wav"));
	}

	@Test
	void aLabelsFiles() {
		assertArrayEquals(new String[] { "Units\\Human\\a.wav", "Units\\Human\\b.wav" },
				filesOf("Units\\Human", "a.wav b.wav"));
	}
}
