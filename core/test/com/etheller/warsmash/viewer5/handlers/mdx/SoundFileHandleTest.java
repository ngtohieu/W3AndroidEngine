package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

/** A backend that cannot use a sound file as it is reads it again to convert it, after it closed the first stream. */
class SoundFileHandleTest {
	private static final byte[] BYTES = { 'R', 'I', 'F', 'F', 1, 2, 3, 4, 5 };

	@TempDir
	Path folder;

	private DataSource data() throws IOException {
		Files.write(this.folder.resolve("Effect.wav"), BYTES);
		return new FolderDataSource(this.folder);
	}

	@Test
	void everyReadGivesTheWholeFile() throws IOException {
		final DataSource data = data();
		final EventObjectEmitterObject.SoundFileHandle handle = new EventObjectEmitterObject.SoundFileHandle(data,
				"Effect.wav", data.getResourceAsStream("Effect.wav"));
		try (InputStream first = handle.read()) {
			assertEquals('R', first.read());
		}
		assertArrayEquals(BYTES, handle.readBytes());
		assertArrayEquals(BYTES, handle.readBytes());
	}

	@Test
	void theGivenStreamIsUsedFirstAndNotBeforeItIsAskedFor() throws IOException {
		final int[] reads = new int[1];
		final byte[] given = { 9, 8, 7 };
		final EventObjectEmitterObject.SoundFileHandle handle = new EventObjectEmitterObject.SoundFileHandle(data(),
				"Effect.wav", new ByteArrayInputStream(given) {
					@Override
					public synchronized int read(final byte[] b, final int off, final int len) {
						reads[0]++;
						return super.read(b, off, len);
					}
				});
		assertEquals("Effect.wav", handle.path());
		assertEquals(0, reads[0]);
		assertArrayEquals(given, handle.readBytes());
		assertArrayEquals(BYTES, handle.readBytes());
	}
}
