package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The hotkey editor changes keys in a file of another tool and nothing else. */
class CustomKeysKeptTest {
	private static final String FILE = "// Keys of J\u00F6rg\n\n[AHhb] // Holy Light\nButtonpos=0,2\nTip=Holy (|cffffcc00T|r)\n"
			+ "Hotkey=T,T,T // was T\nResearchhotkey = L\n\n// Paladin\n[Hpal]\nHotkey=P\n\n[Settings]\nVersion=3\n; end\n\n"
			+ "[CmdStop]\nHotkey=S\n[hfoo]\nTip=Footman\nUnhotkey=X";

	@TempDir
	Path temp;
	private File file;

	@BeforeEach
	void setUp() {
		this.file = this.temp.resolve("CustomKeys.txt").toFile();
	}

	@AfterEach
	void tearDown() {
		CustomKeys.setEarlierFile(null);
	}

	private static HotkeyCatalog.Command command(final String section, final String field, final String key) {
		return new HotkeyCatalog.Command(section, field, section, key, 0, 0, null, "", "");
	}

	private void put(final byte[] bytes) throws IOException {
		Files.write(this.file.toPath(), bytes);
	}

	private void put(final String text) throws IOException {
		put(text.getBytes(StandardCharsets.UTF_8));
	}

	private String text() throws IOException {
		return new String(Files.readAllBytes(this.file.toPath()), StandardCharsets.UTF_8);
	}

	private KeyEditor open() {
		return new KeyEditor(CustomKeys.read(this.file, false), this.file);
	}

	@Test
	void aChangedKeyChangesNothingElseWhateverTheLineEndsAndTheCharacterSet() throws IOException {
		final Charset[] charsets = { StandardCharsets.UTF_8, StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
				StandardCharsets.UTF_16BE, StandardCharsets.ISO_8859_1 };
		final String[] marks = { "", "\uFEFF", "\uFEFF", "\uFEFF", "" };
		for (int i = 0; i < charsets.length; i++) {
			for (final String end : new String[] { "\n", "\r\n", "\r" }) {
				final String before = marks[i] + FILE.replace("\n", end);
				put(before.getBytes(charsets[i]));
				final KeyEditor editor = open();
				assertEquals("T", editor.keys().own("AHhb", CustomKeys.HOTKEY));
				assertTrue(editor.bind(command("AHhb", CustomKeys.HOTKEY, "T"), "G"));
				assertTrue(editor.bind(command("AHhb", CustomKeys.RESEARCH, "O"), "44"));
				final String after = before.replace("T,T,T", "G,G,G").replace("= L", "= 44") + end + "// End" + end;
				assertArrayEquals(after.getBytes(charsets[i]), Files.readAllBytes(this.file.toPath()),
						charsets[i] + " " + marks[i].length() + " " + end.length());
				assertEquals(2, this.temp.toFile().list().length, "the file and its copy");
				assertTrue(this.temp.resolve("CustomKeys.txt.bak").toFile().delete());
				assertEquals("G", open().keys().own("AHhb", CustomKeys.HOTKEY));
			}
		}
	}

	@Test
	void aNewKeyGoesIntoItsSectionOrBehindTheLastOne() throws IOException {
		put(FILE);
		final KeyEditor editor = open();
		assertTrue(editor.bind(command("Hpal", CustomKeys.RESEARCH, "O"), "Q"));
		assertTrue(editor.bind(command("HFOO", CustomKeys.HOTKEY, "F"), "W"));
		assertTrue(editor.bind(command("CmdMove", CustomKeys.HOTKEY, "M"), "E"));
		assertEquals(FILE.replace("Hotkey=P\n", "Hotkey=P\nResearchhotkey=Q\n") + "\nHotkey=W\n\n[CmdMove]\nHotkey=E\n\n// End\n",
				text());
		assertTrue(editor.bind(command("CmdHold", CustomKeys.HOTKEY, "H"), "R"));
		assertTrue(text().endsWith("Hotkey=E\n\n[CmdHold]\nHotkey=R\n\n// End\n"));
	}

	@Test
	void aResetTakesOneKeyAndLeavesTheNotes() throws IOException {
		put(FILE);
		final KeyEditor editor = open();
		assertTrue(editor.restore(command("AHhb", CustomKeys.HOTKEY, "T")));
		assertTrue(editor.restore(command("CmdStop", CustomKeys.HOTKEY, "S")));
		assertEquals(FILE.replace("Hotkey=T,T,T // was T", "// was T").replace("[CmdStop]\nHotkey=S\n", "")
				+ "\n// End\n", text());
		assertEquals("L", editor.keys().own("AHhb", CustomKeys.RESEARCH));
	}

	@Test
	void theLastOfTwoLinesOfACommandCountsAndAResetTakesBoth() throws IOException {
		put("[CmdMove]\nHotkey=A\nTip=x\n[cmdmove]\nhotkey=B\n");
		final KeyEditor editor = open();
		assertEquals("B", editor.keys().own("CmdMove", CustomKeys.HOTKEY));
		editor.bind(command("CmdMove", CustomKeys.HOTKEY, "M"), "C");
		assertEquals("[CmdMove]\nHotkey=A\nTip=x\n[cmdmove]\nhotkey=C\n// End\n", text());
		editor.restore(command("CmdMove", CustomKeys.HOTKEY, "M"));
		assertEquals("[CmdMove]\nTip=x\n// End\n", text());
	}

	@Test
	void resetAllLeavesWhatIsNoKey() throws IOException {
		put("\uFEFF[CmdStop]\nHotkey=S\n\n[CmdHold]\nHotkey=H\n" + FILE);
		final KeyEditor editor = open();
		assertTrue(editor.resetAll());
		assertFalse(editor.anyChanged());
		// The note could be the section's before it.
		assertEquals("\uFEFF[CmdHold]\n// Keys of J\u00F6rg\n\n[AHhb] // Holy Light\nButtonpos=0,2\nTip=Holy (|cffffcc00T|r)\n// was T\n\n"
				+ "// Paladin\n[Settings]\nVersion=3\n; end\n\n[hfoo]\nTip=Footman\n// End\n", text());
		assertFalse(open().anyChanged());
	}

	@Test
	void keysOfOtherProgramsWrittenMeanwhileStay() throws IOException {
		put(FILE);
		final KeyEditor editor = open();
		put("[Hpal]\nHotkey=Z\n[AHhb]\nHotkey=Y\n// new\n");
		assertTrue(editor.bind(command("AHhb", CustomKeys.HOTKEY, "T"), "G"));
		assertEquals("[Hpal]\nHotkey=Z\n[AHhb]\nHotkey=G\n// new\n// End\n", text());
		assertEquals("Z", editor.keys().own("Hpal", CustomKeys.HOTKEY));
		assertNull(editor.keys().own("CmdStop", CustomKeys.HOTKEY));
	}

	@Test
	void aChangeThatCouldNotBeWrittenGoesWithTheNext() throws IOException {
		put(FILE);
		final KeyEditor editor = open();
		assertTrue(this.file.delete());
		// Neither to be read as a file nor to be replaced by one.
		assertTrue(new File(this.file, "in the way").mkdirs());
		assertFalse(editor.bind(command("CmdStop", CustomKeys.HOTKEY, "T"), "G"));
		assertEquals(2, this.temp.toFile().list().length, "besides the copy a half written file is left");
		assertTrue(new File(this.file, "in the way").delete());
		assertTrue(this.file.delete());
		put(FILE);
		assertTrue(editor.bind(command("Hpal", CustomKeys.HOTKEY, "O"), "H"));
		assertEquals(FILE.replace("Hotkey=S", "Hotkey=G").replace("Hotkey=P", "Hotkey=H") + "\n// End\n",
				text());
	}

	@Test
	void theSlashIsAKeyBeforeANoteToo() throws IOException {
		put("[CmdMove]\nHotkey=G//note\n");
		final KeyEditor editor = open();
		editor.bind(command("CmdMove", CustomKeys.HOTKEY, "M"), "/");
		assertEquals("[CmdMove]\nHotkey=/ //note\n// End\n", text());
		assertEquals("/", open().keys().own("CmdMove", CustomKeys.HOTKEY));
	}

	@Test
	void aResetOfTheEarlierFileIsNotUndoneByIt() throws IOException {
		final Path old = this.temp.resolve("old.txt");
		Files.write(old, "[CmdMove]\r\nHotkey=G\r\n".getBytes(StandardCharsets.UTF_8));
		CustomKeys.setEarlierFile(old.toFile());
		final KeyEditor editor = open();
		assertTrue(editor.anyChanged());
		assertTrue(editor.resetAll());
		assertFalse(open().anyChanged());
		assertTrue(Files.isRegularFile(old));
	}
}
