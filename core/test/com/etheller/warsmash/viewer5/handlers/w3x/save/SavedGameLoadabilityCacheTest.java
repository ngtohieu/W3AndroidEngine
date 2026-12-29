package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;

class SavedGameLoadabilityCacheTest {
	@TempDir
	File folder;

	@AfterEach
	public void forget() {
		SavedGame.clearCheckedCache();
	}

	private static void write(final File file, final int magic, final int version) throws IOException {
		try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
			out.writeInt(magic);
			out.writeInt(version);
		}
	}

	@Test
	public void aFileThatIsNotASaveIsDamaged() throws IOException {
		final File file = new File(this.folder, "a.w3z");
		write(file, 1, 1);
		assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.loadability(new FileHandle(file)));
	}

	@Test
	public void anUnchangedFileIsNotReadAgainAndAChangedOneIs() throws IOException {
		final File file = new File(this.folder, "b.w3z");
		write(file, 0x57534D53, 9999);
		final long stamp = file.lastModified();
		final FileHandle handle = new FileHandle(file);
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.loadability(handle));
		// Same length and time, other content: only a cached answer can still say the old thing.
		write(file, 1, 1);
		file.setLastModified(stamp);
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.loadability(handle));
		file.setLastModified(stamp + 5000);
		assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.loadability(handle));
	}

	@Test
	public void savesCheckedAheadAreNotReadWhenTheyAreListed() throws Exception {
		final File file = new File(this.folder, "e.w3z");
		write(file, 0x57534D53, 9999);
		final long stamp = file.lastModified();
		final FileHandle handle = new FileHandle(file);
		final Field checked = SavedGame.class.getDeclaredField("CHECKED");
		checked.setAccessible(true);
		final Map<?, ?> answers = (Map<?, ?>) checked.get(null);
		synchronized (answers) {
			answers.clear();
		}
		SavedGame.checkAhead(() -> java.util.Collections.singletonList(handle));
		for (int i = 0; i < 1000; i++) {
			synchronized (answers) {
				if (!answers.isEmpty()) {
					break;
				}
			}
			Thread.sleep(5);
		}
		write(file, 1, 1);
		file.setLastModified(stamp);
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.loadability(handle));
	}

	@Test
	public void aDamagedAnswerIsNotKept() throws IOException {
		final File file = new File(this.folder, "c.w3z");
		write(file, 1, 1);
		final long stamp = file.lastModified();
		final FileHandle handle = new FileHandle(file);
		assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.loadability(handle));
		write(file, 0x57534D53, 9999);
		file.setLastModified(stamp);
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.loadability(handle));
		Files.delete(file.toPath());
	}

	/** @param breakAt the byte of the packed table to change, counted from its end; 0 leaves it whole */
	private SavedGame.Loadability ofSave(final String name, final String className, final int breakAt)
			throws IOException {
		final ByteArrayOutputStream packed = new ByteArrayOutputStream();
		try (DataOutputStream table = new DataOutputStream(new GZIPOutputStream(packed))) {
			table.writeInt(1);
			table.writeInt(1);
			table.writeUTF(className);
			table.writeInt(0);
			table.write(new byte[300_000]);
		}
		final byte[] block = packed.toByteArray();
		if (breakAt > 0) {
			block[block.length - breakAt] ^= 1;
		}
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = "Maps/Test.w3x";
		header.positions = new SavedScriptPositions.Table();
		final ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
		header.write(new DataOutputStream(headerBytes));
		final File file = new File(this.folder, name);
		try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
			headerBytes.writeTo(out);
			out.writeInt(block.length);
			out.write(block);
			final ByteArrayOutputStream objects = new ByteArrayOutputStream();
			try (GZIPOutputStream packing = new GZIPOutputStream(objects)) {
				packing.write(new byte[100_000]);
			}
			out.writeInt(objects.size());
			objects.writeTo(out);
			final ByteArrayOutputStream frames = new ByteArrayOutputStream();
			new GZIPOutputStream(frames).close();
			out.writeInt(frames.size());
			frames.writeTo(out);
			final CRC32 headerSum = new CRC32();
			headerSum.update(headerBytes.toByteArray());
			out.writeInt((int) headerSum.getValue());
		}
		return SavedGame.loadability(new FileHandle(file));
	}

	@Test
	public void theWholeTableIsCheckedThoughOnlyItsClassesAreRead() throws IOException {
		assertEquals(SavedGame.Loadability.LOADABLE, ofSave("whole.w3z", "java.util.ArrayList", 0));
		assertEquals(SavedGame.Loadability.OTHER_VERSION, ofSave("class.w3z", "com.etheller.warsmash.Missing", 0));
		assertEquals(SavedGame.Loadability.DAMAGED, ofSave("length.w3z", "java.util.ArrayList", 1));
		assertEquals(SavedGame.Loadability.DAMAGED, ofSave("checksum.w3z", "java.util.ArrayList", 5));
	}

	/** A file being copied is short, or has its whole length from the start and zeros where nothing was copied yet. */
	@Test
	public void aHalfCopiedSaveIsDamaged() throws IOException {
		assertEquals(SavedGame.Loadability.LOADABLE, ofSave("whole.w3z", "java.util.ArrayList", 0));
		final byte[] whole = Files.readAllBytes(new File(this.folder, "whole.w3z").toPath());
		final File half = new File(this.folder, "half.w3z");
		for (int length = 0; length < whole.length; length++) {
			Files.write(half.toPath(), Arrays.copyOf(whole, length));
			assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.loadability(new FileHandle(half)), "cut " + length);
		}
		for (final int copied : new int[] { whole.length / 2, whole.length - 50, whole.length - 4 }) {
			Files.write(half.toPath(), Arrays.copyOf(Arrays.copyOf(whole, copied), whole.length));
			assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.loadability(new FileHandle(half)), "zeros " + copied);
		}
	}

	@Test
	public void aSaveWrittenOverAnotherTakesItsPlace() throws Exception {
		final File file = new File(this.folder, "d.w3z");
		final FileHandle handle = new FileHandle(file);
		for (int i = 1; i <= 5; i++) {
			write(file, 0x57534D53, 9999);
			file.setLastModified(i * 10_000L);
			SavedGame.loadability(handle);
		}
		final Field checked = SavedGame.class.getDeclaredField("CHECKED");
		checked.setAccessible(true);
		assertEquals(1, ((Map<?, ?>) checked.get(null)).size());
	}

	@Test
	public void moreSavesThanAFewHundredStayKnownAndThoseGoneAreDropped() throws Exception {
		final File[] files = new File[1100];
		for (int i = 0; i < files.length; i++) {
			files[i] = new File(this.folder, "s" + i + ".w3z");
			write(files[i], 0x57534D53, 9999);
			files[i].setLastModified(1_000_000);
			SavedGame.loadability(new FileHandle(files[i]));
			if (i == 600) {
				for (int k = 0; k < 400; k++) {
					Files.delete(files[k].toPath());
				}
			}
		}
		// Same length and time, other content: only a kept answer can still say the old thing.
		write(files[500], 1, 1);
		files[500].setLastModified(1_000_000);
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.loadability(new FileHandle(files[500])));
		final Field checked = SavedGame.class.getDeclaredField("CHECKED");
		checked.setAccessible(true);
		assertEquals(700, ((Map<?, ?>) checked.get(null)).size());
	}
}
