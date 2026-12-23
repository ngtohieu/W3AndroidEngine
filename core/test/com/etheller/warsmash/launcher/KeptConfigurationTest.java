package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.ProgramLockTest;

/** The engine configuration when its file is damaged, and settings files that two programs write at once. */
public class KeptConfigurationTest {
	@TempDir
	File temp;

	private static EngineSettings settings(final File folder) {
		return new EngineSettings(new File(folder, "Save"), "Player", new File(folder, "warsmash.ini"));
	}

	/** Another program: changes a setting of its own in both files many times. */
	public static void main(final String[] arguments) throws Exception {
		final EngineSettings settings = settings(new File(arguments[0]));
		for (int i = 1; i <= Integer.parseInt(arguments[2]); i++) {
			settings.setTouch(arguments[1] + i, Integer.toString(i));
			settings.setNumber(arguments[1] + i, i);
		}
	}

	private File ini() throws IOException {
		final File ini = new File(this.temp, "warsmash.ini");
		Files.write(ini.toPath(), "[DataSources]\nCount=1\nType00=Folder\nPath00=/games/data\n"
				.getBytes(StandardCharsets.UTF_8));
		return ini;
	}

	private static String path(final File ini) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try (InputStream in = EngineSettings.open(ini)) {
			table.readTXT(in, true);
		}
		return table.get("DataSources") == null ? null : table.get("DataSources").getField("Path00");
	}

	@Test
	void aDamagedConfigurationIsReadFromItsCopyAndWrittenWhole() throws IOException {
		final File ini = ini();
		settings(this.temp).setLanguage("deDE");
		final byte[] whole = Files.readAllBytes(ini.toPath());
		for (final byte[] damaged : new byte[][] { new byte[0], new byte[whole.length], Arrays.copyOf(whole, 30),
				Arrays.copyOf(Arrays.copyOf(whole, 40), whole.length) }) {
			Files.write(ini.toPath(), damaged);
			assertEquals("/games/data", path(ini));
			assertEquals("deDE", settings(this.temp).language());
			settings(this.temp).setLanguage("deDE");
			assertArrayEquals(whole, Files.readAllBytes(ini.toPath()));
		}
	}

	@Test
	void aConfigurationThePlayerMadeShorterStaysTheirs() throws IOException {
		final File ini = ini();
		settings(this.temp).setLanguage("deDE");
		final String whole = new String(Files.readAllBytes(ini.toPath()), StandardCharsets.UTF_8);
		final String shorter = whole.substring(0, whole.indexOf("[Language]"));
		for (final String text : new String[] { shorter, shorter.trim() }) {
			Files.write(ini.toPath(), text.getBytes(StandardCharsets.UTF_8));
			assertEquals("", settings(this.temp).language());
			assertEquals("/games/data", path(ini));
		}
		assertFalse(new File(this.temp, "warsmash.ini.unread").exists());
	}

	@Test
	void aConfigurationForOtherDataKeepsTheSettingsOfADamagedOne() throws IOException {
		final File ini = ini();
		settings(this.temp).setLanguage("deDE");
		Files.write(ini.toPath(), new byte[200]);
		EngineSettings.replaceConfiguration(ini, "[DataSources]\nCount=1\nType00=Folder\nPath00=/games/other\n");
		assertEquals("/games/other", path(ini));
		assertEquals("deDE", settings(this.temp).language());
	}

	@Test
	void programsThatChangeSettingsAtOnceLoseNothingOfEachOther() throws Exception {
		final File ini = ini();
		final List<Process> programs = new ArrayList<>();
		for (final String name : new String[] { "A", "B", "C" }) {
			programs.add(ProgramLockTest.start(KeptConfigurationTest.class, this.temp.getPath(), name, "60"));
		}
		for (final Process program : programs) {
			ProgramLockTest.assertEndsWell(program);
		}
		final EngineSettings settings = settings(this.temp);
		for (final String name : new String[] { "A", "B", "C" }) {
			for (int i = 1; i <= 60; i++) {
				assertEquals(Integer.toString(i), settings.touch(name + i, ""), name + i);
				assertEquals(i, settings.number(name + i, 0), name + i);
			}
		}
		assertEquals("/games/data", path(ini));
		assertTrue(this.temp.list((folder, name) -> name.endsWith(".lock") || name.endsWith(".tmp")).length == 0);
	}
}
