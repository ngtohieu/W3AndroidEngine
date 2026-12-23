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

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.StreamUtils;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.MP3Decoder;
import javazoom.jl.decoder.OutputBuffer;

/** @author Nathan Sweet */
public class Mp3 {
	static public class Music extends OpenALMusic {
		// Note: This uses a slightly modified version of JLayer.

		private Bitstream bitstream;
		private OutputBuffer outputBuffer;
		private MP3Decoder decoder;

		public Music(final OpenALAudio audio, final FileHandle file) {
			super(audio, file);
			if (audio.noDevice) {
				return;
			}
			this.bitstream = new Bitstream(file.read());
			this.decoder = new MP3Decoder();
			this.bufferOverhead = 4096;
			try {
				final Header header = this.bitstream.readFrame();
				if (header == null) {
					throw new GdxRuntimeException("Empty MP3");
				}
				final int channels = header.mode() == Header.SINGLE_CHANNEL ? 1 : 2;
				this.outputBuffer = new OutputBuffer(channels, false);
				this.decoder.setOutputBuffer(this.outputBuffer);
				setup(channels, header.getSampleRate());
			}
			catch (final BitstreamException e) {
				throw new GdxRuntimeException("error while preloading mp3", e);
			}
		}

		@Override
		public int read(final byte[] buffer) {
			try {
				boolean setup = this.bitstream == null;
				if (setup) {
					this.bitstream = new Bitstream(this.file.read());
					this.decoder = new MP3Decoder();
				}

				int totalLength = 0;
				final int minRequiredLength = buffer.length - (OutputBuffer.BUFFERSIZE * 2);
				while (totalLength <= minRequiredLength) {
					final Header header = this.bitstream.readFrame();
					if (header == null) {
						break;
					}
					if (setup) {
						final int channels = header.mode() == Header.SINGLE_CHANNEL ? 1 : 2;
						this.outputBuffer = new OutputBuffer(channels, false);
						this.decoder.setOutputBuffer(this.outputBuffer);
						setup(channels, header.getSampleRate());
						setup = false;
					}
					try {
						this.decoder.decodeFrame(header, this.bitstream);
					}
					catch (final Exception ignored) {
						// JLayer's decoder throws ArrayIndexOutOfBoundsException sometimes!?
					}
					this.bitstream.closeFrame();

					final int length = this.outputBuffer.reset();
					System.arraycopy(this.outputBuffer.getBuffer(), 0, buffer, totalLength, length);
					totalLength += length;
				}
				return totalLength;
			}
			catch (final Throwable ex) {
				reset();
				throw new GdxRuntimeException("Error reading audio data.", ex);
			}
		}

		@Override
		public void reset() {
			if (this.bitstream == null) {
				return;
			}
			try {
				this.bitstream.close();
			}
			catch (final BitstreamException ignored) {
				// The stream is dropped either way.
			}
			this.bitstream = null;
		}
	}

	/** The decoded size of a stream: an MP3 of the usual bit rates grows about twelve times. */
	private static int expectedPcmBytes(final InputStream stream) {
		try {
			return (int) Math.max(4096, Math.min(stream.available() * 12L, 1 << 24));
		}
		catch (final IOException ex) {
			return 4096;
		}
	}

	static OggPcm decode(final InputStream source) {
		final BufferedInputStream stream = new BufferedInputStream(source);
		try {
			return decodeStream(stream);
		}
		finally {
			StreamUtils.closeQuietly(stream);
		}
	}

	private static OggPcm decodeStream(final BufferedInputStream stream) {
		final OggPcm other = AudioContent.decodeOther(stream, AudioContent.MP3);
		if (other != null) {
			return other;
		}
		// Note: This uses a slightly modified version of JLayer.
		final OggPcm.Collector output = new OggPcm.Collector(expectedPcmBytes(stream));
		final Bitstream bitstream = new Bitstream(stream);
		final MP3Decoder decoder = new MP3Decoder();
		try {
			OutputBuffer outputBuffer = null;
			int sampleRate = -1, channels = -1;
			while (true) {
				final Header header = bitstream.readFrame();
				if (header == null) {
					break;
				}
				if (outputBuffer == null) {
					channels = header.mode() == Header.SINGLE_CHANNEL ? 1 : 2;
					outputBuffer = new OutputBuffer(channels, false);
					decoder.setOutputBuffer(outputBuffer);
					sampleRate = header.getSampleRate();
				}
				try {
					decoder.decodeFrame(header, bitstream);
				}
				catch (final Exception ignored) {
					// JLayer's decoder throws ArrayIndexOutOfBoundsException sometimes!?
				}
				bitstream.closeFrame();
				output.write(outputBuffer.getBuffer(), 0, outputBuffer.reset());
			}
			bitstream.close();
			return output.toPcm(channels, sampleRate);
		}
		catch (final Throwable ex) {
			throw new GdxRuntimeException("Error reading audio data.", ex);
		}
	}

	static public class Sound extends OpenALSound {
		public Sound(final OpenALAudio audio, final FileHandle file) {
			super(audio);
			if (audio.noDevice) {
				return;
			}
			OggPcm pcm = audio.takePrefetched(file);
			if (pcm == null) {
				pcm = decode(file.read());
			}
			setup(pcm);
		}
	}
}
