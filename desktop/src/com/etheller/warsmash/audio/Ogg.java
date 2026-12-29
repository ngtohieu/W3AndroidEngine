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
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.StreamUtils;

/** @author Nathan Sweet */
public class Ogg {
	private static final int PAGE_HEADER = 27;
	/** The smallest share of its samples a file is made to: 45 kbit a second for 44.1 kHz stereo. */
	private static final long MOST_EXPANSION = 32;

	static public class Music extends OpenALMusic {
		private OggInputStream input;
		private OggInputStream previousInput;

		public Music(final OpenALAudio audio, final FileHandle file) {
			super(audio, file);
			if (audio.noDevice) {
				return;
			}
			this.input = new OggInputStream(file.read());
			setup(this.input.getChannels(), this.input.getSampleRate());
		}

		@Override
		public int read(final byte[] buffer) {
			if (this.input == null) {
				this.input = new OggInputStream(this.file.read(), this.previousInput);
				setup(this.input.getChannels(), this.input.getSampleRate());
				this.previousInput = null; // release this reference
			}
			return this.input.read(buffer);
		}

		@Override
		public void reset() {
			StreamUtils.closeQuietly(this.input);
			this.previousInput = null;
			this.input = null;
		}

		@Override
		protected void loop() {
			StreamUtils.closeQuietly(this.input);
			this.previousInput = this.input;
			this.input = null;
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
		final OggPcm other = AudioContent.decodeOther(stream, AudioContent.OGG);
		if (other != null) {
			return other;
		}
		OggInputStream input = null;
		try {
			final byte[] file = stream.readAllBytes();
			input = new OggInputStream(new ByteArrayInputStream(file));
			final OggPcm.Collector output = new OggPcm.Collector(expectedPcmBytes(file, input.getChannels()));
			final byte[] buffer = new byte[2048];
			while (!input.atEnd()) {
				final int length = input.read(buffer);
				if (length == -1) {
					break;
				}
				output.write(buffer, 0, length);
			}
			return output.toPcm(input.getChannels(), input.getSampleRate());
		}
		catch (final IOException e) {
			throw new GdxRuntimeException("Error reading audio data.", e);
		}
		finally {
			StreamUtils.closeQuietly(input);
		}
	}

	/**
	 * The bytes the samples of a file take, as its last page says: room that has to grow holds a long sound three times
	 * over while it is copied. A damaged file can claim gigabytes, so past what a file of this size can hold the usual
	 * share of it is taken.
	 */
	static int expectedPcmBytes(final byte[] file, final int channels) {
		final long usual = Math.max(4096, Math.min(file.length * 8L, 1 << 24));
		for (int at = file.length - PAGE_HEADER; at >= 0; at--) {
			if ((file[at] == 'O') && (file[at + 1] == 'g') && (file[at + 2] == 'g') && (file[at + 3] == 'S')) {
				final long samples = ByteBuffer.wrap(file, at + 6, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
				final long most = Math.min(file.length * MOST_EXPANSION, Integer.MAX_VALUE - 8);
				if ((samples > 0) && (samples <= (most / (channels * 2L)))) {
					return (int) (samples * channels * 2L);
				}
				break;
			}
		}
		return (int) usual;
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
