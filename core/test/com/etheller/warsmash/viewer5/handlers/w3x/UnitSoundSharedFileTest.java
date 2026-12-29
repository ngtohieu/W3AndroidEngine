package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;

/** A file that several labels name is decoded and held once, and let go with the last label that holds it. */
class UnitSoundSharedFileTest {
	private final List<Consumer<Sound>> pending = new ArrayList<>();
	private final List<Sound> made = new ArrayList<>();
	private final List<Object> stopped = new ArrayList<>();
	private int disposed;
	private int prefetched;
	private int plays;
	private boolean later;
	private AudioExtension saved;
	private AudioContext context;
	private SessionResources.Scope scope;

	@BeforeEach
	void setUp() {
		this.scope = SessionResources.begin();
		this.saved = Extensions.audio;
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public void prefetchSound(final FileHandle file) {
				UnitSoundSharedFileTest.this.prefetched++;
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				if (UnitSoundSharedFileTest.this.later) {
					UnitSoundSharedFileTest.this.pending.add(ready);
				}
				return UnitSoundSharedFileTest.this.later;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return sound();
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				return ++UnitSoundSharedFileTest.this.plays;
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
		this.scope.dispose();
	}

	private Sound sound() {
		final Sound sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "dispose":
						this.disposed++;
						return null;
					case "stop":
						this.stopped.add(args == null ? "all" : args[0]);
						return null;
					case "equals":
						return proxy == args[0];
					case "hashCode":
						return System.identityHashCode(proxy);
					default:
						return null;
					}
				});
		this.made.add(sound);
		return sound;
	}

	@SuppressWarnings("unchecked")
	private static UnitSound label(final String path) {
		final UnitSound sound = new UnitSound(new CompoundDataSource(new ArrayList<>()), 1, 1, 0, 0, 0, 0, false);
		TestObjects.set(sound, "wants3D", false);
		((List<String>) TestObjects.get(sound, "soundPaths")).add(path);
		((List<Sound>) TestObjects.get(sound, "sounds")).add(null);
		((List<FileHandle>) TestObjects.get(sound, "handles")).add(null);
		((List<Float>) TestObjects.get(sound, "durations")).add(0.5f);
		return sound;
	}

	private long play(final UnitSound sound) {
		return sound.play(this.context, 0, 0, 0, 0);
	}

	@Test
	void theFileIsDecodedOnceAndGoesWithTheLastLabel() {
		final UnitSound yes = label("Sound/Yes.wav");
		final UnitSound what = label("Sound/Yes.wav");
		play(yes);
		play(what);
		play(label("Sound/No.wav"));
		assertEquals(2, this.made.size());
		assertSame(yes.getLastPlayedSound(), what.getLastPlayedSound());
		assertEquals(0, yes.releaseUnplayedFor(-1000), "the other label has it still");
		assertEquals(0, this.disposed);
		play(yes);
		assertEquals(2, this.made.size());
		yes.releaseUnplayedFor(-1000);
		assertEquals(1, what.releaseUnplayedFor(-1000));
		assertEquals(1, this.disposed);
		play(yes);
		assertEquals(3, this.made.size(), "read again");
	}

	@Test
	void labelsWaitForTheSameDecoding() {
		this.later = true;
		play(label("Sound/Yes.wav"));
		play(label("Sound/Yes.wav"));
		assertEquals(1, this.pending.size());
		this.pending.get(0).accept(sound());
		assertEquals(2, this.plays);
		assertEquals(0, this.disposed);
	}

	@Test
	void whatAnotherLabelHasIsNotReadAhead() {
		play(label("Sound/Yes.wav"));
		label("Sound/Yes.wav").prefetch();
		assertEquals(0, this.prefetched, "nothing would take it");
		label("Sound/No.wav").prefetch();
		assertEquals(1, this.prefetched);
	}

	@Test
	void stoppingALabelLeavesTheOtherPlaying() {
		final UnitSound yes = label("Sound/Yes.wav");
		final UnitSound what = label("Sound/Yes.wav");
		play(yes);
		final long mine = play(what);
		what.stop();
		assertEquals("[" + mine + "]", this.stopped.toString());
	}

	@Test
	void theMenuKeepsItsOwnFiles() {
		play(label("Sound/Yes.wav"));
		final SessionResources.Scope map = SessionResources.begin();
		play(label("Sound/Yes.wav"));
		map.dispose();
		assertEquals(1, this.disposed);
		play(label("Sound/Yes.wav"));
		assertEquals(2, this.made.size());
	}

	/** A map is set up in steps between the menu's frames, and what a step had decoded comes in between them. */
	@Test
	void whatAMapHadDecodedBetweenItsStepsGoesWithTheMap() {
		this.later = true;
		final SessionResources.Scope map = SessionResources.begin();
		play(label("Sound/Yes.wav"));
		SessionResources.end(map);
		this.pending.get(0).accept(sound());
		SessionResources.resume(map);
		assertEquals(0, this.disposed);
		map.dispose();
		assertEquals(1, this.disposed);
	}

	@Test
	void whatIsDecodedAfterTheMapEndedIsLetGoOfAtOnce() {
		this.later = true;
		final SessionResources.Scope map = SessionResources.begin();
		play(label("Sound/Yes.wav"));
		map.dispose();
		this.pending.get(0).accept(sound());
		assertEquals(1, this.disposed);
		assertEquals(0, this.plays);
	}
}
