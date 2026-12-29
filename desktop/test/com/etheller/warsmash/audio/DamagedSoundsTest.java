package com.etheller.warsmash.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/**
 * A sound that is cut or damaged at any byte ends in the error its caller reports, or plays as far as it goes, and
 * takes the memory of what it holds and not of what it claims.
 */
class DamagedSoundsTest {
	private static final int SAMPLES = 16;
	private static final int[] NUMBERS = { Integer.MAX_VALUE, Integer.MIN_VALUE, -1, 0x10000000, 0x00010000, 0 };
	/** Above the room the decoders take for a file of an unknown length. */
	private static final long MOST_MEMORY = 80L << 20;

	private interface Decoder {
		void decode(byte[] file) throws IOException;
	}

	/** One frame of sixteen samples of one value, one channel, 16 bits, 44100 a second. */
	private static byte[] flac() {
		final ByteBuffer file = ByteBuffer.allocate(42 + 11);
		file.put(new byte[] { 'f', 'L', 'a', 'C', (byte) 0x80, 0, 0, 34 });
		file.putShort((short) SAMPLES).putShort((short) SAMPLES).put(new byte[6]);
		file.putLong((44100L << 44) | (15L << 36) | SAMPLES).put(new byte[16]);
		final int frame = file.position();
		file.put(new byte[] { (byte) 0xFF, (byte) 0xF8, 0x69, 0x08, 0, SAMPLES - 1 });
		file.put((byte) crc(file.array(), frame, file.position(), 8, 0x07));
		file.put(new byte[] { 0, 0x12, 0x34 });
		final int crc = crc(file.array(), frame, file.position(), 16, 0x8005);
		return Arrays.copyOf(ByteBuffer.allocate(file.position() + 2).put(file.array(), 0, file.position())
				.putShort((short) crc).array(), file.position() + 2);
	}

	private static int crc(final byte[] bytes, final int from, final int to, final int bits, final int polynomial) {
		int crc = 0;
		for (int i = from; i < to; i++) {
			crc ^= (bytes[i] & 0xFF) << (bits - 8);
			for (int k = 0; k < 8; k++) {
				crc = (crc & (1 << (bits - 1))) != 0 ? (crc << 1) ^ polynomial : crc << 1;
			}
			crc &= (1 << bits) - 1;
		}
		return crc;
	}

	private static byte[] mp3() {
		final byte[] file = new byte[417 * 2];
		for (int i = 0; i < 2; i++) {
			file[i * 417] = (byte) 0xFF;
			file[(i * 417) + 1] = (byte) 0xFB;
			file[(i * 417) + 2] = (byte) 0x90;
		}
		return file;
	}

	/** The first page of an Ogg Vorbis stream, one channel, with the pages of its other headers missing. */
	private static byte[] ogg() {
		final ByteBuffer file = ByteBuffer.allocate(28 + 30).order(ByteOrder.LITTLE_ENDIAN);
		file.put("OggS".getBytes()).put((byte) 0).put((byte) 2).putLong(0).putInt(1).putInt(0).putInt(0);
		file.put((byte) 1).put((byte) 30);
		file.put((byte) 1).put("vorbis".getBytes()).putInt(0).put((byte) 1).putInt(44100).putInt(0).putInt(64000)
				.putInt(0).put((byte) 0xB8).put((byte) 1);
		return withPageCheck(file.array());
	}

	private static byte[] withPageCheck(final byte[] page) {
		final ByteBuffer file = ByteBuffer.wrap(page).order(ByteOrder.LITTLE_ENDIAN).putInt(22, 0);
		int crc = 0;
		for (final byte b : page) {
			crc ^= b << 24;
			for (int k = 0; k < 8; k++) {
				crc = crc < 0 ? (crc << 1) ^ 0x04C11DB7 : crc << 1;
			}
		}
		file.putInt(22, crc);
		return page;
	}

	private static byte[] wav(final int tag, final int bits, final byte[] data) {
		final ByteBuffer file = ByteBuffer.allocate(44 + data.length).order(ByteOrder.LITTLE_ENDIAN);
		file.put("RIFF".getBytes()).putInt(36 + data.length).put("WAVEfmt ".getBytes()).putInt(16);
		file.putShort((short) tag).putShort((short) 1).putInt(22050).putInt((22050 * bits) / 8)
				.putShort((short) (bits / 8)).putShort((short) bits);
		return file.put("data".getBytes()).putInt(data.length).put(data).array();
	}

	private static void damage(final byte[] file, final Decoder decoder) {
		for (int cut = 0; cut <= file.length; cut++) {
			decode(Arrays.copyOf(file, cut), decoder, "cut at " + cut);
		}
		for (int at = 0; at <= (file.length - 4); at++) {
			for (final int number : NUMBERS) {
				for (final ByteOrder order : new ByteOrder[] { ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN }) {
					final byte[] damaged = file.clone();
					ByteBuffer.wrap(damaged).order(order).putInt(at, number);
					decode(damaged, decoder, number + " at " + at);
				}
			}
		}
	}

	private static void decode(final byte[] file, final Decoder decoder, final String damage) {
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long before = memory.getThreadAllocatedBytes(Thread.currentThread().getId());
		try {
			decoder.decode(file);
		}
		catch (final IOException | RuntimeException e) {
			// what the caller reports
		}
		catch (final OutOfMemoryError e) {
			fail(damage + " takes all the memory");
		}
		final long used = memory.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
		assertTrue(used < MOST_MEMORY, damage + " takes " + used + " bytes");
	}

	@Test
	void theMadeUpFlacPlays() throws IOException {
		final OggPcm pcm = Flac.decode(flac());
		assertEquals(1, pcm.channels);
		assertEquals(44100, pcm.sampleRate);
		final byte[] samples = new byte[SAMPLES * 2];
		for (int i = 0; i < SAMPLES; i++) {
			samples[i * 2] = 0x34;
			samples[(i * 2) + 1] = 0x12;
		}
		final byte[] wav = pcm.toWav();
		assertArrayEquals(samples, Arrays.copyOfRange(wav, 44, wav.length));
	}

	@Test
	void aDamagedFlac() {
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> damage(flac(), Flac::decode));
	}

	@Test
	void aDamagedMp3() {
		assertTimeoutPreemptively(Duration.ofSeconds(60),
				() -> damage(mp3(), file -> Mp3.decode(new ByteArrayInputStream(file))));
	}

	@Test
	void aDamagedOgg() throws IOException {
		final Decoder decoder = file -> Ogg.decode(new ByteArrayInputStream(file));
		final OggPcm cut = Ogg.decode(new ByteArrayInputStream(ogg()));
		assertEquals(44100, cut.sampleRate);
		assertEquals(0, cut.size());
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			damage(ogg(), decoder);
			// the check sum of a page made to fit what it holds
			for (int at = 28; at < ogg().length; at++) {
				for (final byte value : new byte[] { 0, 1, 0x7F, (byte) 0xFF }) {
					final byte[] page = ogg();
					page[at] = value;
					decode(withPageCheck(page), decoder, value + " at " + at);
				}
			}
		});
	}

	/** A long sound is given room once, for the samples its last page counts, and not the usual share of its file. */
	@Test
	void aLongOggTakesTheRoomItsLastPageTells() {
		final int samples = 2_500_000;
		final byte[] file = Arrays.copyOf(ogg(), 3 << 20);
		ByteBuffer.wrap(file, file.length - 28, 28).order(ByteOrder.LITTLE_ENDIAN).put("OggS".getBytes())
				.put((byte) 0).put((byte) 4).putLong(samples);
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long before = memory.getThreadAllocatedBytes(Thread.currentThread().getId());
		Ogg.decode(new ByteArrayInputStream(file));
		final long used = memory.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
		assertTrue(used < (12 << 20), used + " bytes");
	}

	@Test
	void aDamagedWav() {
		final ByteArrayOutputStream samples = new ByteArrayOutputStream();
		samples.writeBytes(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8 });
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			damage(wav(1, 8, samples.toByteArray()), Wav::toPcm16);
			damage(wav(1, 16, samples.toByteArray()), Wav::toPcm16);
			damage(wav(3, 32, samples.toByteArray()), Wav::toPcm16);
			damage(wav(0x55, 0, mp3()), Wav::toPcm16);
		});
	}

	/** Whatever kind a file is, its name does not decide how it is read. */
	@Test
	void aSoundUnderTheNameOfAnotherKind() throws IOException {
		assertEquals(SAMPLES * 2, Mp3.decode(new ByteArrayInputStream(flac())).size());
		assertEquals(SAMPLES * 2, Ogg.decode(new ByteArrayInputStream(flac())).size());
		assertTrue(Flac.decode(mp3()).size() > 0);
		for (final byte[] other : new byte[][] { { 1 }, "MDLX, or some text".getBytes() }) {
			for (final Decoder decoder : new Decoder[] { Flac::decode, Wav::toPcm16 }) {
				try {
					decoder.decode(other);
				}
				catch (final IOException | RuntimeException e) {
					continue;
				}
				fail(other.length + " bytes of no sound were read");
			}
		}
	}
}
