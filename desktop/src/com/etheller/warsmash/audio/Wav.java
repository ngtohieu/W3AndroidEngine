/*******************************************************************************
 * Copyright 2011 See AUTHORS file.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/

package com.etheller.warsmash.audio;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.StreamUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.WavPcm;

public class Wav {
	/**
	 * Opens a file, which may hold other than 16 bit PCM (8 bit, ADPCM, A-law...) that OpenAL does not play: such a file
	 * is read whole and converted.
	 */
	static WavInputStream open(final FileHandle file) {
		return open(null, file);
	}

	/**
	 * The file as 16 bit PCM in a WAV, whatever it holds: the encodings a WAV has besides PCM, and an MP3, Ogg or
	 * FLAC stream, which maps ship under a .wav name (as one inside the WAV, with format tag 0x55, or bare).
	 */
	static byte[] toPcm16(final byte[] bytes) throws IOException {
		final AudioContent content = AudioContent.of(bytes);
		if (content == AudioContent.WAV) {
			final byte[] mpeg = WavPcm.mpegPayload(bytes);
			if (mpeg == null) {
				return WavPcm.toPcm16(bytes);
			}
			return AudioContent.decode(AudioContent.of(mpeg), mpeg).toWav();
		}
		return AudioContent.decode(content, bytes).toWav();
	}

	static WavInputStream open(final byte[] bytes, final FileHandle file) {
		GdxRuntimeException unsupported;
		try {
			final WavInputStream input = bytes != null ? new WavInputStream(new ByteArrayInputStream(bytes), file)
					: new WavInputStream(file);
			if (input.hasLength()) {
				return input;
			}
			StreamUtils.closeQuietly(input);
			unsupported = new GdxRuntimeException("WAV file without the length of its data: " + file);
		}
		catch (final GdxRuntimeException e) {
			unsupported = e;
		}
		try {
			final byte[] converted = toPcm16(bytes != null ? bytes : file.readBytes());
			return new WavInputStream(new ByteArrayInputStream(converted), file);
		}
		catch (final IOException | RuntimeException e) {
			// Not a file the converter knows either: the first error says why.
			throw unsupported;
		}
	}

	static public class Music extends OpenALMusic {
		private WavInputStream input;

		public Music(final OpenALAudio audio, final FileHandle file) {
			super(audio, file);
			this.input = open(file);
			if (audio.noDevice) {
				return;
			}
			setup(this.input.channels, this.input.sampleRate);
		}

		@Override
		public int read(final byte[] buffer) {
			if (this.input == null) {
				this.input = open(this.file);
				setup(this.input.channels, this.input.sampleRate);
			}
			try {
				return this.input.read(buffer);
			}
			catch (final IOException ex) {
				throw new GdxRuntimeException("Error reading WAV file: " + this.file, ex);
			}
		}

		@Override
		public void reset() {
			StreamUtils.closeQuietly(this.input);
			this.input = null;
		}
	}

	static public class Sound extends OpenALSound {
		public Sound(final OpenALAudio audio, final FileHandle file) {
			super(audio);
			if (audio.noDevice) {
				return;
			}

			WavInputStream input = null;
			try {
				final byte[] prefetched = audio.takePrefetchedWav(file);
				input = open(prefetched, file);
				setup(StreamUtils.copyStreamToByteArray(input, input.dataRemaining), input.channels, input.sampleRate);
			}
			catch (final IOException ex) {
				throw new GdxRuntimeException("Error reading WAV file: " + file, ex);
			}
			finally {
				StreamUtils.closeQuietly(input);
			}
		}
	}

	/** @author Nathan Sweet */
	static public class WavInputStream extends FilterInputStream {
		private static final int USUAL_LENGTH = 1 << 24;

		public int channels, sampleRate, dataRemaining;

		public WavInputStream(final FileHandle file) {
			this(file.read(), file);
		}

		public WavInputStream(final InputStream stream, final Object loggableFile) {
			super(stream);
			try {
				if ((read() != 'R') || (read() != 'I') || (read() != 'F') || (read() != 'F')) {
					throw new GdxRuntimeException("RIFF header not found: " + loggableFile);
				}

				skipFully(4);

				if ((read() != 'W') || (read() != 'A') || (read() != 'V') || (read() != 'E')) {
					throw new GdxRuntimeException("Invalid wave file header: " + loggableFile);
				}

				final int fmtChunkLength = seekToChunk('f', 'm', 't', ' ');

				// http://www-mmsp.ece.mcgill.ca/Documents/AudioFormats/WAVE/WAVE.html
				// http://soundfile.sapp.org/doc/WaveFormat/
				final int type = (read() & 0xff) | ((read() & 0xff) << 8);
				if (type != 1) {
					String name;
					switch (type) {
					case 0x0002:
						name = "ADPCM";
						break;
					case 0x0003:
						name = "IEEE float";
						break;
					case 0x0006:
						name = "8-bit ITU-T G.711 A-law";
						break;
					case 0x0007:
						name = "8-bit ITU-T G.711 u-law";
						break;
					case 0xFFFE:
						name = "Extensible";
						break;
					default:
						name = "Unknown";
					}
					throw new GdxRuntimeException(
							"WAV files must be PCM, unsupported format: " + name + " (" + type + ")");
				}

				this.channels = (read() & 0xff) | ((read() & 0xff) << 8);
				if ((this.channels != 1) && (this.channels != 2)) {
					throw new GdxRuntimeException("WAV files must have 1 or 2 channels: " + this.channels);
				}

				this.sampleRate = (read() & 0xff) | ((read() & 0xff) << 8) | ((read() & 0xff) << 16)
						| ((read() & 0xff) << 24);

				skipFully(6);

				final int bitsPerSample = (read() & 0xff) | ((read() & 0xff) << 8);
				if (bitsPerSample != 16) {
					throw new GdxRuntimeException("WAV files must have 16 bits per sample: " + bitsPerSample);
				}

				skipFully(fmtChunkLength - 16 + (fmtChunkLength & 1));

				this.dataRemaining = seekToChunk('d', 'a', 't', 'a');
			}
			catch (final Throwable ex) {
				StreamUtils.closeQuietly(this);
				throw new GdxRuntimeException("Error reading WAV file: " + loggableFile, ex);
			}
		}

		/**
		 * Whether the length of the data is one to go by: a program that could not go back to fill it in leaves 0 or
		 * the largest number, which stand for all that follows.
		 */
		private boolean hasLength() {
			try {
				return (this.dataRemaining > 0) && (this.dataRemaining <= Math.max(USUAL_LENGTH, this.in.available()));
			}
			catch (final IOException e) {
				return true;
			}
		}

		private int seekToChunk(final char c1, final char c2, final char c3, final char c4) throws IOException {
			while (true) {
				boolean found = read() == c1;
				found &= read() == c2;
				found &= read() == c3;
				found &= read() == c4;
				final int chunkLength = (read() & 0xff) | ((read() & 0xff) << 8) | ((read() & 0xff) << 16)
						| ((read() & 0xff) << 24);
				if (chunkLength == -1) {
					throw new IOException("Chunk not found: " + c1 + c2 + c3 + c4);
				}
				if (found) {
					return chunkLength;
				}
				// RIFF chunks are padded to an even length.
				skipFully(chunkLength + (chunkLength & 1));
			}
		}

		private void skipFully(int count) throws IOException {
			while (count > 0) {
				final long skipped = this.in.skip(count);
				if (skipped <= 0) {
					throw new EOFException("Unable to skip.");
				}
				count -= skipped;
			}
		}

		@Override
		public int read(final byte[] buffer) throws IOException {
			if (this.dataRemaining == 0) {
				return -1;
			}
			final int length = Math.min(super.read(buffer), this.dataRemaining);
			if (length == -1) {
				return -1;
			}
			this.dataRemaining -= length;
			return length;
		}
	}
}
