package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;

class CSaveStorageWriteTest {
	/** Refuses one of the things asked of it, after half of the bytes when it is a write, and all that follow. */
	private static final class FailingDisk extends CSaveStorage.Disk {
		private int left;
		private final Error killed;

		/** @param killed what ends the program there, so that nothing is tidied up; null for a disk that is full */
		private FailingDisk(final int left, final Error killed) {
			this.left = left;
			this.killed = killed;
		}

		private boolean fails() {
			return this.left-- <= 0;
		}

		private IOException refuse() {
			if (this.killed != null) {
				throw this.killed;
			}
			return new IOException("No space left on device");
		}

		private void ask() throws IOException {
			if (fails()) {
				throw refuse();
			}
		}

		@Override
		FileOutputStream create(final File file) throws IOException {
			ask();
			return new FileOutputStream(file) {
				@Override
				public void write(final byte[] bytes, final int off, final int len) throws IOException {
					if (fails()) {
						super.write(bytes, off, len / 2);
						throw refuse();
					}
					super.write(bytes, off, len);
				}
			};
		}

		@Override
		RandomAccessFile open(final File file) throws IOException {
			ask();
			return new RandomAccessFile(file, "rw") {
				@Override
				public void write(final byte[] bytes, final int off, final int len) throws IOException {
					ask();
					super.write(bytes, off, len);
				}
			};
		}

		@Override
		void sync(final FileDescriptor file) throws IOException {
			ask();
			super.sync(file);
		}

		@Override
		void replace(final File from, final File to) throws IOException {
			ask();
			super.replace(from, to);
		}
	}

	private static boolean write(final FileHandle file, final int content, final CSaveStorage.Disk disk) {
		return CSaveStorage.writeAtomically(file, out -> {
			for (int i = 0; i < 10; i++) {
				final byte[] part = new byte[5000];
				Arrays.fill(part, (byte) content);
				out.write(part);
			}
		}, patched -> patched.write(new byte[] { 1, 2, 3, 4 }), disk);
	}

	private List<String> files() {
		return Arrays.asList(new File(this.folder, "Save").list());
	}

	@Test
	public void theSaveStaysWhicheverWriteTheFullDiskRefuses() throws IOException {
		final FileHandle file = new FileHandle(new File(this.folder, "Save/x.w3z"));
		assertTrue(write(file, 7, new CSaveStorage.Disk()));
		final byte[] before = file.readBytes();
		int refused = 0;
		while (!write(file, 8, new FailingDisk(refused, null))) {
			assertArrayEquals(before, file.readBytes(), "refused " + refused);
			assertEquals(Collections.singletonList("x.w3z"), files(), "refused " + refused);
			refused++;
		}
		// Creating it, its bytes in seven or more pieces, the sync, opening it, the patch, its sync and the move.
		assertTrue(refused >= 13, refused + " steps");
		assertEquals(8, file.readBytes()[100]);
	}

	@Test
	public void theSaveStaysWhereverTheProgramIsKilled() throws IOException {
		final FileHandle file = new FileHandle(new File(this.folder, "Save/x.w3z"));
		assertTrue(write(file, 7, new CSaveStorage.Disk()));
		final byte[] before = file.readBytes();
		final Error killed = new Error("killed");
		for (int step = 0; step < 13; step++) {
			final FailingDisk disk = new FailingDisk(step, killed);
			assertSame(killed, assertThrows(Error.class, () -> write(file, 8, disk)));
			assertArrayEquals(before, file.readBytes(), "killed at " + step);
			for (final String name : files()) {
				assertTrue(name.equals("x.w3z") || !name.endsWith(CSaveStorage.SAVE_EXTENSION), name);
			}
		}
		// What was left beside it stands in no way, and goes when it is a day old.
		for (final File left : new File(this.folder, "Save").listFiles((folder, name) -> name.endsWith(".tmp"))) {
			assertTrue(left.setLastModified(System.currentTimeMillis() - (48L * 60 * 60 * 1000)));
		}
		assertTrue(write(file, 9, new CSaveStorage.Disk()));
		assertEquals(9, file.readBytes()[100]);
		assertEquals(Collections.singletonList("x.w3z"), files());
	}

	@Test
	public void whoeverAskedForASaveIsToldHowItEnded() {
		final List<Boolean> ends = Collections.synchronizedList(new ArrayList<>());
		final FileHandle file = new FileHandle(new File(this.folder, "Save/x.w3z"));
		CSaveStorage.writeInBackground(file, out -> out.writeInt(1), null, ends::add);
		CSaveStorage.writeInBackground(file, out -> {
			throw new IOException("No space left on device");
		}, null, ends::add);
		CSaveStorage.finishBackgroundWrites();
		assertEquals(Arrays.asList(true, false), ends);
	}

	@TempDir
	File folder;

	@Test
	public void aNewSaveReplacesTheOldOne() throws IOException {
		final File file = new File(this.folder, "Save/x.w3z");
		assertTrue(CSaveStorage.writeAtomically(new FileHandle(file), out -> out.writeInt(1)));
		assertTrue(CSaveStorage.writeAtomically(new FileHandle(file), out -> out.writeInt(2)));
		assertArrayEquals(new byte[] { 0, 0, 0, 2 }, Files.readAllBytes(file.toPath()));
		assertFalse(new File(file.getPath() + ".tmp").exists());
	}

	@Test
	public void aFailedWriteLeavesThePreviousSave() throws IOException {
		final File file = new File(this.folder, "Save/y.w3z");
		assertTrue(CSaveStorage.writeAtomically(new FileHandle(file), out -> out.writeInt(7)));
		assertFalse(CSaveStorage.writeAtomically(new FileHandle(file), out -> {
			out.writeInt(8);
			throw new IOException("disk full");
		}));
		assertArrayEquals(new byte[] { 0, 0, 0, 7 }, Files.readAllBytes(file.toPath()));
		assertFalse(new File(file.getPath() + ".tmp").exists());
	}

	@Test
	public void thePatcherChangesTheBytesBeforeTheRename() throws IOException {
		final File file = new File(this.folder, "Save/z.w3z");
		assertTrue(CSaveStorage.writeAtomically(new FileHandle(file), out -> out.writeInt(0), patched -> {
			patched.seek(0);
			patched.writeInt(5);
		}));
		assertEquals(5, Files.readAllBytes(file.toPath())[3]);
	}
}
