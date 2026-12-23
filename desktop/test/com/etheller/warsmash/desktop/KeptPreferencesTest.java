package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.backends.lwjgl.LwjglPreferences;
import com.badlogic.gdx.files.FileHandle;

/** The desktop's preferences: the format of libGDX, a whole file at every moment, and more than one program. */
public class KeptPreferencesTest {
	@TempDir
	File temp;

	/** Another program that has the same preferences open and changes keys of its own. */
	public static void main(final String[] arguments) {
		final Preferences preferences = new KeptPreferences(new File(arguments[0]));
		for (int i = 0; i < 60; i++) {
			preferences.putInteger(arguments[1] + i, i);
			preferences.flush();
		}
	}

	private File file() {
		return new File(this.temp, "prefs/launcher");
	}

	@Test
	void theFormatIsTheOneOfTheBackend() {
		file().getParentFile().mkdirs();
		final Preferences before = new LwjglPreferences(new FileHandle(file()));
		before.putString("name", "J\u00e4ger <&> \u5730").putBoolean("on", true).putLong("time", 1L << 40)
				.putFloat("size", 1.5f);
		before.flush();
		final Preferences kept = new KeptPreferences(file());
		assertEquals(before.get(), kept.get());
		assertTrue(kept.getBoolean("on"));
		assertEquals(1L << 40, kept.getLong("time"));
		assertEquals(1.5f, kept.getFloat("size"));
		assertEquals(7, kept.getInteger("none", 7));
		kept.remove("on");
		kept.putInteger("count", 3);
		kept.flush();
		final Preferences after = new LwjglPreferences(new FileHandle(file()));
		assertEquals(kept.get(), after.get());
		assertFalse(after.contains("on"));
		assertEquals(3, after.getInteger("count"));
	}

	@Test
	void aDamagedFileIsReadFromItsCopy() throws IOException {
		final Preferences first = new KeptPreferences(file());
		first.putString("map", "Maps\\One.w3x");
		first.flush();
		final byte[] whole = Files.readAllBytes(file().toPath());
		for (final byte[] damaged : new byte[][] { new byte[0], Arrays.copyOf(whole, whole.length - 20),
				new byte[whole.length] }) {
			Files.write(file().toPath(), damaged);
			final Preferences again = new KeptPreferences(file());
			assertEquals("Maps\\One.w3x", again.getString("map"));
			again.putInteger("count", damaged.length);
			again.flush();
			assertEquals("Maps\\One.w3x", new LwjglPreferences(new FileHandle(file())).getString("map"));
		}
	}

	/** The profile list of the engine: a changed count would take profiles out of it. */
	@Test
	void noDamagedPlaceCostsASettingItsCopyHas() throws IOException {
		final Preferences first = new KeptPreferences(file());
		first.putInteger("ProfileCount", 3).putString("Profile0_Name", "Anna").putString("Profile1_Name", "J\u00e4ger")
				.putString("Profile2_Name", "Clara").putString("CurrentProfile", "Clara");
		first.flush();
		final byte[] whole = Files.readAllBytes(file().toPath());
		for (int at = 0; at < whole.length; at++) {
			final byte[] changed = whole.clone();
			changed[at] ^= 0x02;
			for (final byte[] damaged : new byte[][] { Arrays.copyOf(whole, at),
					Arrays.copyOf(Arrays.copyOf(whole, at), whole.length), changed }) {
				Files.write(file().toPath(), damaged);
				assertEquals(first.get(), new KeptPreferences(file()).get(), "damaged at " + at);
			}
		}
	}

	@Test
	void aNumberDamagedInAFileWithoutACopyCostsThatSettingOnly() throws IOException {
		final Preferences first = new KeptPreferences(file());
		first.putInteger("race", 3).putLong("time", 5).putFloat("size", 2).putString("skin", "classic");
		first.flush();
		assertTrue(new File(file().getPath() + ".bak").delete());
		final String text = new String(Files.readAllBytes(file().toPath()), java.nio.charset.StandardCharsets.UTF_8);
		Files.write(file().toPath(), text.replace(">3<", ">x<").replace(">5<", ">y<").replace(">2.0<", ">z.0<")
				.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		final Preferences read = new KeptPreferences(file());
		assertEquals(1, read.getInteger("race", 1));
		assertEquals(2, read.getLong("time", 2));
		assertEquals(4, read.getFloat("size", 4));
		assertEquals("classic", read.getString("skin"));
	}

	@Test
	void eachOfTwoWritesOnlyWhatItChanged() {
		final Preferences one = new KeptPreferences(file());
		one.putString("skin", "a").putString("old", "x");
		one.flush();
		final Preferences two = new KeptPreferences(file());
		one.putString("skin", "b");
		one.remove("old");
		one.flush();
		two.putString("map", "m");
		two.flush();
		assertEquals("b", two.getString("skin"));
		assertFalse(two.contains("old"));
		one.flush();
		assertEquals("m", one.getString("map"));
		assertEquals(one.get(), new KeptPreferences(file()).get());
	}

	@Test
	void programsThatWriteAtOnceLoseNothing() throws Exception {
		final List<Process> programs = new ArrayList<>();
		for (final String name : new String[] { "a", "b", "c" }) {
			programs.add(new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").getPath(), "-cp",
					System.getProperty("java.class.path"), KeptPreferencesTest.class.getName(), file().getPath(), name)
							.inheritIO().start());
		}
		for (final Process program : programs) {
			assertEquals(0, program.waitFor());
		}
		assertEquals(180, new KeptPreferences(file()).get().size());
		assertEquals(2, file().getParentFile().list().length);
	}
}
