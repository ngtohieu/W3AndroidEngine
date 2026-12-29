package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CustomKeysFileTest {
	@TempDir
	Path temp;
	private String preferences;

	@BeforeEach
	void remember() {
		this.preferences = System.getProperty("warsmash.prefs");
		System.clearProperty("warsmash.prefs");
		StorageRoot.set(null);
		CustomKeys.setEarlierFile(null);
	}

	@AfterEach
	void restore() {
		StorageRoot.set(null);
		CustomKeys.setEarlierFile(null);
		if (this.preferences == null) {
			System.clearProperty("warsmash.prefs");
		}
		else {
			System.setProperty("warsmash.prefs", this.preferences);
		}
	}

	@Test
	void withoutAFolderOfTheirOwnTheKeysStayWhereTheyWere() {
		final File own = this.temp.resolve("own/CustomKeys.txt").toFile();
		assertEquals(own, CustomKeys.playerFile(own));
	}

	@Test
	void withAFolderOfTheirOwnTheKeysLieBesideTheProfiles() {
		final File own = this.temp.resolve("own/CustomKeys.txt").toFile();
		final File shared = this.temp.resolve("shared").toFile();
		StorageRoot.set(shared);
		assertEquals(new File(shared, "CustomKeys.txt"), CustomKeys.playerFile(own));
	}

	@Test
	void aRunWithItsOwnPreferencesNeverTakesThePlayersKeys() {
		StorageRoot.set(this.temp.resolve("shared").toFile());
		System.setProperty("warsmash.prefs", this.temp.resolve("run").toString());
		assertEquals(this.temp.resolve("run/CustomKeys.txt").toFile(),
				CustomKeys.playerFile(this.temp.resolve("own/CustomKeys.txt").toFile()));
	}

	@Test
	void theEditorAndTheGameReadAndWriteTheSameFile() throws IOException {
		final File own = this.temp.resolve("own/CustomKeys.txt").toFile();
		StorageRoot.set(this.temp.resolve("shared").toFile());
		final File editorFile = CustomKeys.playerFile(own);
		final File engineFile = CustomKeys.playerFile(own);
		assertEquals(engineFile, editorFile);
		editorFile.getParentFile().mkdirs();
		final CustomKeys written = new CustomKeys(false);
		written.set("CmdMove", CustomKeys.HOTKEY, "G");
		written.write(editorFile);
		assertEquals("G", CustomKeys.read(engineFile, false).key("CmdMove", CustomKeys.HOTKEY, "CmdMove", 0, 0));
		assertFalse(own.exists());
	}

	@Test
	void theEarlierFileIsReadOnlyWhileTheOneInTheFolderIsMissing() throws IOException {
		final File earlier = this.temp.resolve("own/CustomKeys.txt").toFile();
		earlier.getParentFile().mkdirs();
		Files.write(earlier.toPath(), "[CmdMove]\r\nHotkey=G\r\n".getBytes(StandardCharsets.UTF_8));
		final File shared = this.temp.resolve("shared/CustomKeys.txt").toFile();
		CustomKeys.setEarlierFile(earlier);
		assertEquals("G", CustomKeys.read(shared, false).key("CmdMove", CustomKeys.HOTKEY, "CmdMove", 0, 0));
		shared.getParentFile().mkdirs();
		Files.write(shared.toPath(), "[CmdMove]\r\nHotkey=H\r\n".getBytes(StandardCharsets.UTF_8));
		assertEquals("H", CustomKeys.read(shared, false).key("CmdMove", CustomKeys.HOTKEY, "CmdMove", 0, 0));
		CustomKeys.setEarlierFile(null);
		assertTrue(shared.isFile());
	}

	@Test
	void aResetLeavesNoKeysBehindInTheSecondPlace() throws IOException {
		final File shared = this.temp.resolve("shared/CustomKeys.txt").toFile();
		final File own = this.temp.resolve("own/CustomKeys.txt").toFile();
		shared.getParentFile().mkdirs();
		own.getParentFile().mkdirs();
		CustomKeys.setTwinFile(own);
		try {
			final CustomKeys keys = CustomKeys.read(shared, false);
			keys.set("CmdMove", CustomKeys.HOTKEY, "G");
			keys.write(shared);
			assertEquals("G", CustomKeys.read(own, false).key("CmdMove", CustomKeys.HOTKEY, "CmdMove", 0, 0));
			keys.clear();
			keys.write(shared);
			assertFalse(shared.isFile());
			assertFalse(own.isFile(), "turning the folder off would bring the keys back");
		}
		finally {
			CustomKeys.setTwinFile(null);
		}
	}

	@Test
	void aMoveLeavesTheOtherPlaceAsTheOneInUse() throws IOException {
		final File from = this.temp.resolve("from/CustomKeys.txt").toFile();
		final File to = this.temp.resolve("to/CustomKeys.txt").toFile();
		final File apart = this.temp.resolve("apart").toFile();
		from.getParentFile().mkdirs();
		to.getParentFile().mkdirs();
		final CustomKeys old = CustomKeys.read(to, false);
		old.set("CmdMove", CustomKeys.HOTKEY, "H");
		old.write(to);
		assertTrue(CustomKeys.takeOver(from, to, apart));
		assertFalse(to.isFile(), "keys that were reset do not come back");
		assertTrue(new File(apart, "CustomKeys.txt").isFile(), "and are not lost");
	}
}
