package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The AVI of the old games: MPEG-4 frames with the MP3 sound between them. */
class AviReaderTest {
	/** Stands for the headers in front of the first picture. */
	private static final byte[] HEADER = { 0, 0, 1, 0, 0, 0, 1, 0x20, 7 };
	private static final byte[] KEY = { 0, 0, 1, (byte) 0xB6, 0x10, 1 };
	private static final byte[] CHANGE = { 0, 0, 1, (byte) 0xB6, 0x50, 2, 3 };

	@TempDir
	Path folder;

	@Test
	void theHeadersAndTheSoundAreReadWithoutLosingTheFrame() throws IOException {
		try (AviReader reader = new AviReader(movie())) {
			assertTrue(reader.isMpeg4());
			assertEquals(0, frame(reader));
			assertArrayEquals(HEADER, reader.videoHeader());
			final ByteArrayOutputStream sound = new ByteArrayOutputStream();
			assertEquals(5, reader.writeSound(Channels.newChannel(sound)));
			assertArrayEquals(new byte[] { 11, 12, 13, 14, 15 }, sound.toByteArray());
			assertEquals(1, frame(reader));
		}
	}

	@Test
	void anMpeg4MovieGoesOnFromAKeyFrame() throws IOException {
		try (AviReader reader = new AviReader(movie())) {
			assertEquals(0, reader.seekMpeg4KeyFrame(1));
			assertEquals(2, reader.seekMpeg4KeyFrame(3));
			final ByteBuffer read = ByteBuffer.allocate(64);
			assertEquals(2, reader.readFrame(read));
			assertArrayEquals(KEY, Arrays.copyOf(read.array(), read.position()));
			assertEquals(3, frame(reader));
			assertEquals(-1, frame(reader));
		}
	}

	private static long frame(final AviReader reader) throws IOException {
		return reader.readFrame(ByteBuffer.allocate(64));
	}

	/** Four frames, the first and the third key frames, with sound after the first and the second. */
	private File movie() throws IOException {
		final byte[] first = join(HEADER, KEY);
		final byte[] movi = list("movi", chunk("00dc", first), chunk("01wb", new byte[] { 11, 12, 13 }),
				list("rec ", chunk("00dc", CHANGE), chunk("01wb", new byte[] { 14, 15 })), chunk("00dc", KEY),
				chunk("00dc", CHANGE));
		final byte[] videoFormat = new byte[40];
		ByteBuffer.wrap(videoFormat).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 800).putInt(8, 368)
				.put(16, (byte) 'B').put(17, (byte) 'L').put(18, (byte) 'Z').put(19, (byte) '0');
		final byte[] soundFormat = new byte[30];
		soundFormat[0] = 0x55;
		final byte[] body = join(
				list("hdrl", list("strl", stream("vids"), chunk("strf", videoFormat)),
						list("strl", stream("auds"), chunk("strf", soundFormat))),
				movi);
		final File file = this.folder.resolve("movie.avi").toFile();
		Files.write(file.toPath(), join(ascii("RIFF"), size(body.length + 4), ascii("AVI "), body));
		return file;
	}

	private static byte[] stream(final String type) {
		final ByteBuffer header = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
		header.put(ascii(type));
		header.putInt(20, 1).putInt(24, 24);
		return chunk("strh", header.array());
	}

	private static byte[] list(final String type, final byte[]... parts) {
		return chunk("LIST", join(ascii(type), join(parts)));
	}

	/** Chunks start on even offsets. */
	private static byte[] chunk(final String id, final byte[] data) {
		return join(ascii(id), size(data.length), data, new byte[data.length & 1]);
	}

	private static byte[] size(final int value) {
		return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
	}

	private static byte[] ascii(final String text) {
		return text.getBytes(StandardCharsets.US_ASCII);
	}

	private static byte[] join(final byte[]... parts) {
		int length = 0;
		for (final byte[] part : parts) {
			length += part.length;
		}
		final ByteBuffer all = ByteBuffer.allocate(length);
		for (final byte[] part : parts) {
			all.put(part);
		}
		return all.array();
	}
}
