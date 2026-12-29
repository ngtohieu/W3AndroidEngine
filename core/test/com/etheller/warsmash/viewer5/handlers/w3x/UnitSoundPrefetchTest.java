package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.AudioContext;

/**
 * A sound read ahead has its length read then too, so that its first play, in a frame of the game, finds nothing
 * left to look up.
 */
class UnitSoundPrefetchTest {
	private final AtomicInteger opened = new AtomicInteger();
	private final AtomicInteger prefetched = new AtomicInteger();
	private final List<Thread> readers = Collections.synchronizedList(new ArrayList<>());
	private AudioExtension saved;
	/** Whether the files may be opened on any thread. */
	private boolean anyThread;
	/** The sounds being decoded off this thread, null for a backend that does it at once. */
	private List<Consumer<com.badlogic.gdx.audio.Sound>> decoding;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final com.badlogic.gdx.audio.Sound buffer, final float volume, final float pitch,
					final float x, final float y, final float z, final boolean is3DSound, final float maxDistance,
					final float refDistance, final boolean looping) {
				return 0;
			}

			@Override
			public com.badlogic.gdx.audio.Sound newSound(final FileHandle file) {
				return UnitSoundPrefetchTest.silence();
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<com.badlogic.gdx.audio.Sound> ready) {
				return (UnitSoundPrefetchTest.this.decoding != null) && UnitSoundPrefetchTest.this.decoding.add(ready);
			}

			@Override
			public void prefetchSound(final FileHandle file) {
				UnitSoundPrefetchTest.this.prefetched.incrementAndGet();
			}
		};
	}

	private static com.badlogic.gdx.audio.Sound silence() {
		return (com.badlogic.gdx.audio.Sound) java.lang.reflect.Proxy.newProxyInstance(
				UnitSoundPrefetchTest.class.getClassLoader(), new Class<?>[] { com.badlogic.gdx.audio.Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "hashCode":
						return System.identityHashCode(proxy);
					case "equals":
						return proxy == args[0];
					default:
						return method.getReturnType() == long.class ? (Object) 0L : null;
					}
				});
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	private static byte[] wav(final int dataSize) {
		final ByteBuffer out = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
		out.put("RIFF".getBytes()).putInt(36 + dataSize).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16);
		out.putShort((short) 1).putShort((short) 1).putInt(22050).putInt(22050 * 2).putShort((short) 2)
				.putShort((short) 16);
		out.put("data".getBytes()).putInt(dataSize);
		return out.array();
	}

	private DataSource source() {
		final byte[] file = wav(22050 * 2);
		return new DataSource() {
			@Override
			public InputStream getResourceAsStream(final String filepath) {
				UnitSoundPrefetchTest.this.opened.incrementAndGet();
				return new ByteArrayInputStream(file);
			}

			@Override
			public IndependentStream.Opener opener(final String filepath) {
				return UnitSoundPrefetchTest.this.anyThread ? () -> {
					UnitSoundPrefetchTest.this.readers.add(Thread.currentThread());
					return new ByteArrayInputStream(file);
				} : null;
			}

			@Override
			public File getFile(final String filepath) {
				return null;
			}

			@Override
			public File getDirectory(final String filepath) {
				return null;
			}

			@Override
			public ByteBuffer read(final String path) {
				return ByteBuffer.wrap(file);
			}

			@Override
			public boolean has(final String filepath) {
				return filepath.toLowerCase().endsWith("answer.wav");
			}

			@Override
			public Collection<String> getListfile() {
				return List.of();
			}

			@Override
			public void close() {
			}
		};
	}

	@Test
	void lengthIsReadWhenTheSoundIsReadAhead() {
		final UnitSound sound = new UnitSound(source(), 1, 1, 0, 0, 0, 0, false);
		TestObjects.set(sound, "unresolvedFiles", new String[] { "Sound\\Answer.wav" });
		sound.prefetch();
		assertEquals(1, this.prefetched.get());
		final int openedByPrefetch = this.opened.get();
		assertEquals(1f, sound.getDuration(0), 0.001f);
		assertEquals(openedByPrefetch, this.opened.get(), "the first play reads no file");
	}

	/** The length of a file that may be read on any thread is not read by the one that draws. */
	@Test
	@SuppressWarnings("unchecked")
	void theLengthOfASoundFirstPlayedIsReadWhileItIsDecoded() throws Exception {
		this.anyThread = true;
		this.decoding = new ArrayList<>();
		final UnitSound sound = new UnitSound(source(), 1, 1, 0, 0, 0, 0, false);
		TestObjects.set(sound, "unresolvedFiles", new String[] { "Sound\\Answer.wav" });
		sound.play(new AudioContext(new AudioContext.Listener.Placed(), null), 0, 0, 0, 0);
		assertEquals(1, this.decoding.size());
		((Map<Integer, Future<Float>>) TestObjects.get(sound, "durationsRead")).get(0).get(10, TimeUnit.SECONDS);
		this.decoding.get(0).accept(silence());
		assertEquals(1f, sound.getDuration(0), 0.001f);
		assertEquals(1, this.readers.size());
		assertNotSame(Thread.currentThread(), this.readers.get(0));
		assertEquals(0, this.opened.get());
	}

	@Test
	void aSoundLetGoIsReadAheadAgain() {
		final UnitSound sound = new UnitSound(source(), 1, 1, 0, 0, 0, 0, false);
		TestObjects.set(sound, "unresolvedFiles", new String[] { "Sound\\Answer.wav" });
		sound.prefetch();
		sound.preload();
		assertEquals(1, sound.releaseUnplayedFor(-1));
		sound.prefetch();
		assertEquals(2, this.prefetched.get());
	}
}
