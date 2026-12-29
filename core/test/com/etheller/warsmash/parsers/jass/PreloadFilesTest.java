package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.util.ProgramLockTest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** Which names a map may give PreloadGenEnd and Preloader: only paths inside the folder of the save codes. */
class PreloadFilesTest {
	@Test
	void onlyPreloadEndingsAreRun() {
		assertTrue(PreloadFiles.isPreloadName("Save\\hero.TXT"));
		assertTrue(PreloadFiles.isPreloadName("list.pld"));
		assertFalse(PreloadFiles.isPreloadName("war3map.j"));
		assertFalse(PreloadFiles.isPreloadName("hero.txt.ai"));
	}

	@Test
	void backslashesAndSlashesAreTheSame() {
		assertEquals("save/a.txt", PreloadFiles.path("save\\a.txt"));
		assertEquals("save/a.txt", PreloadFiles.path("save/a.txt"));
		assertEquals("a.txt", PreloadFiles.path("a.txt"));
	}

	@Test
	void namesLeavingTheFolderAreRefused() {
		assertNull(PreloadFiles.path(null));
		assertNull(PreloadFiles.path(""));
		assertNull(PreloadFiles.path("..\\x.txt"));
		assertNull(PreloadFiles.path("a/../../x.txt"));
		assertNull(PreloadFiles.path("/etc/x.txt"));
		assertNull(PreloadFiles.path("C:\\x.txt"));
		assertNull(PreloadFiles.path("a//x.txt"));
	}

	/** The second name of the old file shows whether it was written into, which a full disk would have cut. */
	@Test
	void aSaveCodeReplacesTheOldOneWhole(@TempDir final File temp) throws IOException {
		final File file = new File(temp, "Codes/hero.txt");
		PreloadFiles.write(file, "old");
		final File witness = new File(temp, "witness");
		java.nio.file.Files.createLink(witness.toPath(), file.toPath());
		PreloadFiles.write(file, "a longer one");
		assertEquals("a longer one", java.nio.file.Files.readAllLines(file.toPath()).get(0));
		assertEquals("old", java.nio.file.Files.readAllLines(witness.toPath()).get(0));
		assertEquals(2, file.getParentFile().list().length, "the file and its copy");
	}

	/** A code that was cut off reads as nothing in the map, which then saves the beginner's hero over it. */
	@Test
	void aSaveCodeCutOffAnywhereIsReadWhole(@TempDir final File temp) throws IOException {
		StorageRoot.set(temp);
		Gdx.files = (Files) Proxy.newProxyInstance(PreloadFilesTest.class.getClassLoader(),
				new Class[] { Files.class }, (proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		try {
			final File file = PreloadFiles.file("Codes\\hero.txt").file();
			PreloadFiles.write(file, "level 1");
			PreloadFiles.write(file, "level 90\r\n");
			final byte[] whole = java.nio.file.Files.readAllBytes(file.toPath());
			for (int at = 0; at < whole.length; at++) {
				java.nio.file.Files.write(file.toPath(), Arrays.copyOf(whole, at));
				assertArrayEquals(whole, PreloadFiles.read("Codes\\hero.txt"), "cut at " + at);
				java.nio.file.Files.write(file.toPath(), Arrays.copyOf(Arrays.copyOf(whole, at), whole.length));
				assertArrayEquals(whole, PreloadFiles.read("Codes\\hero.txt"), "zeros from " + at);
			}
		}
		finally {
			Gdx.files = null;
			StorageRoot.set(null);
		}
	}

	/** Another program has the file: the map goes on and reads what it wrote. */
	@Test
	void aMapReadsWhatItWroteBeforeItIsInTheFile(@TempDir final File temp) throws Exception {
		StorageRoot.set(temp);
		Gdx.files = (Files) Proxy.newProxyInstance(PreloadFilesTest.class.getClassLoader(),
				new Class[] { Files.class }, (proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		try {
			final File file = PreloadFiles.file("Codes\\hero.txt").file();
			PreloadFiles.write(file, "level 1");
			final Process other = ProgramLockTest.start(ProgramLockTest.class, "hold", file.getPath());
			try {
				assertEquals("held", ProgramLockTest.firstLine(other));
				final long waits = OwnTime.waits();
				assertTrue(PreloadFiles.writeInBackground("Codes\\hero.txt", "level 2"));
				assertArrayEquals("level 2".getBytes(), PreloadFiles.read("codes\\Hero.txt"));
				assertTrue(PreloadFiles.exists("CustomMapData\\Codes\\hero.txt"));
				assertTrue((OwnTime.waits() - waits) < 10, "the map waited for the other program");
				CSaveStorage.finishSmallWrites();
				assertArrayEquals("level 2".getBytes(), PreloadFiles.read("Codes\\hero.txt"));
			}
			finally {
				other.destroyForcibly().waitFor();
			}
			assertTrue(PreloadFiles.writeInBackground("Codes\\hero.txt", "level 3"));
			CSaveStorage.finishSmallWrites();
			assertEquals("level 3", new String(java.nio.file.Files.readAllBytes(file.toPath())));
			assertFalse(PreloadFiles.writeInBackground("..\\hero.txt", "outside"));
		}
		finally {
			Gdx.files = null;
			StorageRoot.set(null);
		}
	}

	@Test
	void aLeadingFolderNameIsTheFolderForReading() {
		assertEquals("a.txt", PreloadFiles.withoutFolder("CustomMapData/a.txt"));
		assertEquals("s/a.txt", PreloadFiles.withoutFolder("custommapdata/s/a.txt"));
		assertNull(PreloadFiles.withoutFolder("a.txt"));
		assertNull(PreloadFiles.withoutFolder("CustomMapData/"));
	}
}
