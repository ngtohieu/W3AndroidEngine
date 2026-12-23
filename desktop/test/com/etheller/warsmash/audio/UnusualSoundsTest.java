package com.etheller.warsmash.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundFileDuration;

/** Whole sound files of the kinds custom maps bring: every depth, rate and tag is played, at its own length. */
class UnusualSoundsTest {
	private static final int PCM = 1;
	private static final int EXTENSIBLE = 0xFFFE;
	private static final int[] RATES = { 8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000 };
	private static final FileHandle FILE = new FileHandle("test.wav");

	@Test
	void everyDepthRateAndLayoutOfPcmIsOpened() throws IOException {
		for (final int tag : new int[] { PCM, EXTENSIBLE }) {
			for (final int bits : new int[] { 8, 16, 24, 32 }) {
				for (final int channels : new int[] { 1, 2 }) {
					for (final int rate : RATES) {
						final byte[] data = new byte[(rate / 10) * channels * (bits / 8)];
						final byte[] wav = wav(tag, bits, channels, rate, data, data.length);
						final String what = bits + " bits, " + channels + " channels, " + rate + " Hz, tag " + tag;
						assertOpens(what, wav, channels, rate, rate / 10);
						assertEquals(0.1f, SoundFileDuration.read(new ByteArrayInputStream(wav)), 0.001f, what);
					}
				}
			}
		}
	}

	/** A program that writes to a pipe cannot go back to fill in the length of the data. */
	@Test
	void aWavWithoutTheLengthOfItsDataPlaysToItsEnd() throws IOException {
		for (final int bits : new int[] { 8, 16 }) {
			final byte[] data = new byte[1000 * (bits / 8)];
			for (final int length : new int[] { 0, -1, Integer.MAX_VALUE, data.length + 500 }) {
				assertOpens(bits + " bits, length " + length, wav(PCM, bits, 1, 22050, data, length), 1, 22050, 1000);
			}
		}
	}

	@Test
	void aWavWithoutSamplesIsSilent() throws IOException {
		for (final int tag : new int[] { PCM, EXTENSIBLE }) {
			assertOpens("no samples", wav(tag, 16, 1, 22050, new byte[0], 0), 1, 22050, 0);
		}
	}

	@Test
	void whatNoDecoderReadsIsRefusedWithItsFormat() {
		final GdxRuntimeException e = assertThrows(GdxRuntimeException.class,
				() -> Wav.open(wav(0x31, 16, 1, 8000, new byte[65], 65), FILE));
		assertTrue(e.getCause().getMessage().contains("unsupported format: Unknown (49)"), e.getCause().getMessage());
	}

	@Test
	void everyRateAndLayoutOfMp3IsDecoded() throws IOException {
		for (final int rate : RATES) {
			for (final int channels : new int[] { 1, 2 }) {
				final byte[] mp3 = mp3(rate, channels, 20);
				final OggPcm pcm = Mp3.decode(new ByteArrayInputStream(mp3));
				assertEquals(rate, pcm.sampleRate, "rate");
				assertEquals(channels, pcm.channels, rate + " Hz");
				final float seconds = pcm.size() / (2f * channels * rate);
				assertEquals(20f * (rate >= 32000 ? 1152 : 576) / rate, seconds, 0.06f, rate + " Hz, " + channels);
				assertEquals(seconds, SoundFileDuration.read(new ByteArrayInputStream(mp3)), 0.06f, rate + " Hz");
			}
		}
	}

	/** A cover picture in the tag is as long as the sound itself and has bytes that look like the start of a frame. */
	@Test
	void aLargeTagInFrontOfAnMp3IsSkipped() throws IOException {
		final byte[] mp3 = mp3(44100, 2, 20);
		final OggPcm plain = Mp3.decode(new ByteArrayInputStream(mp3));
		for (final int size : new int[] { 100, 5000, 300000, 3000000 }) {
			final byte[] tagged = tagged(size, mp3);
			final OggPcm pcm = Mp3.decode(new ByteArrayInputStream(tagged));
			assertEquals(plain.size(), pcm.size(), "tag of " + size);
			assertEquals(44100, pcm.sampleRate);
			assertEquals(SoundFileDuration.read(new ByteArrayInputStream(mp3)),
					SoundFileDuration.read(new ByteArrayInputStream(tagged)), "tag of " + size);
		}
	}

	private static void assertOpens(final String what, final byte[] wav, final int channels, final int rate,
			final int frames) throws IOException {
		try (Wav.WavInputStream stream = Wav.open(wav, FILE)) {
			assertEquals(channels, stream.channels, what);
			assertEquals(rate, stream.sampleRate, what);
			assertTrue(stream.dataRemaining < (1 << 24), what + ": room is made for " + stream.dataRemaining);
			final byte[] buffer = new byte[4096];
			int total = 0;
			for (int read = stream.read(buffer); read > 0; read = stream.read(buffer)) {
				total += read;
			}
			assertEquals(frames * channels * 2, total, what);
		}
		catch (final GdxRuntimeException e) {
			throw new AssertionError(what + ": " + e.getCause(), e);
		}
	}

	private static byte[] wav(final int tag, final int bits, final int channels, final int rate, final byte[] data,
			final int length) {
		final int format = tag == EXTENSIBLE ? 40 : 16;
		final ByteBuffer out = ByteBuffer.allocate(28 + format + data.length).order(ByteOrder.LITTLE_ENDIAN);
		out.put(ascii("RIFF")).putInt(20 + format + data.length).put(ascii("WAVEfmt ")).putInt(format);
		out.putShort((short) tag).putShort((short) channels).putInt(rate).putInt((rate * channels * bits) / 8);
		out.putShort((short) ((channels * bits) / 8)).putShort((short) bits);
		if (tag == EXTENSIBLE) {
			out.putShort((short) 22).putShort((short) bits).putInt(channels == 1 ? 4 : 3);
			out.putShort((short) PCM).put(new byte[] { 0, 0, 0, 0, 0x10, 0, (byte) 0x80, 0, 0, (byte) 0xAA, 0, 0x38,
					(byte) 0x9B, 0x71 });
		}
		out.put(ascii("data")).putInt(length).put(data);
		return out.array();
	}

	/** Frames of silence, layer 3 at 64 kbit/s, or 8 for the rates below 16 kHz. */
	private static byte[] mp3(final int rate, final int channels, final int count) {
		final int version = rate >= 32000 ? 3 : rate >= 16000 ? 2 : 0;
		final int base = version == 3 ? rate : version == 2 ? rate * 2 : rate * 4;
		final int rateIndex = base == 44100 ? 0 : base == 48000 ? 1 : 2;
		final int bitRate = version == 3 ? 64000 : version == 2 ? 64000 : 32000;
		final int bitRateIndex = version == 3 ? 5 : version == 2 ? 8 : 4;
		final byte[] frame = new byte[((version == 3 ? 144 : 72) * bitRate) / rate];
		frame[0] = (byte) 0xFF;
		frame[1] = (byte) (0xE0 | (version << 3) | (1 << 1) | 1);
		frame[2] = (byte) ((bitRateIndex << 4) | (rateIndex << 2));
		frame[3] = (byte) (channels == 1 ? 0xC0 : 0);
		final byte[] out = new byte[frame.length * count];
		for (int i = 0; i < count; i++) {
			System.arraycopy(frame, 0, out, i * frame.length, frame.length);
		}
		return out;
	}

	private static byte[] tagged(final int size, final byte[] sound) {
		final byte[] out = new byte[10 + size + sound.length];
		System.arraycopy(ascii("ID3"), 0, out, 0, 3);
		out[3] = 3;
		for (int i = 0; i < 4; i++) {
			out[6 + i] = (byte) ((size >> (7 * (3 - i))) & 0x7F);
		}
		final byte[] start = Arrays.copyOf(mp3(32000, 1, 1), 4);
		for (int i = 10; i < (10 + size); i++) {
			out[i] = start[(i - 10) % 4];
		}
		System.arraycopy(sound, 0, out, 10 + size, sound.length);
		return out;
	}

	private static byte[] ascii(final String text) {
		return text.getBytes(StandardCharsets.US_ASCII);
	}
}
