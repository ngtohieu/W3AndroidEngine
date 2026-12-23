package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;

/**
 * A sound played for the first time while the backend reads and decodes its file on another thread starts when the
 * sound is given to the game thread: every play asked for meanwhile starts then, none is lost.
 */
class UnitSoundFirstPlayTest {
	private final List<Consumer<Sound>> pending = new ArrayList<>();
	private final List<Sound> played = new ArrayList<>();
	private AudioExtension saved;
	private AudioContext context;
	private Sound sound;
	private int disposed;
	private boolean later = true;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		this.sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					if (method.getName().equals("dispose")) {
						this.disposed++;
					}
					return null;
				});
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				if (UnitSoundFirstPlayTest.this.later) {
					UnitSoundFirstPlayTest.this.pending.add(ready);
				}
				return UnitSoundFirstPlayTest.this.later;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return UnitSoundFirstPlayTest.this.sound;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				UnitSoundFirstPlayTest.this.played.add(buffer);
				return UnitSoundFirstPlayTest.this.played.size();
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	@SuppressWarnings("unchecked")
	private static UnitSound label(final boolean looping) {
		final UnitSound sound = new UnitSound(new CompoundDataSource(new ArrayList<>()), 1, 1, 0, 0, 0, 0, looping);
		((List<String>) TestObjects.get(sound, "soundPaths")).add("Sound/Test.wav");
		((List<Sound>) TestObjects.get(sound, "sounds")).add(null);
		((List<FileHandle>) TestObjects.get(sound, "handles")).add(new FileHandle("Sound/Test.wav"));
		((List<Float>) TestObjects.get(sound, "durations")).add(0.5f);
		return sound;
	}

	@Test
	void playsAskedForWhileDecodingStartWhenItIsDone() {
		final UnitSound unitSound = label(false);
		assertEquals(-1, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(-1, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(1, this.pending.size(), "one decoding for the file");
		assertEquals(0, this.played.size());
		this.pending.get(0).accept(this.sound);
		assertEquals(2, this.played.size());
		assertSame(this.played.get(0), this.played.get(1));
		// the sound is kept: the next play starts at once
		assertEquals(3, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(1, this.pending.size());
	}

	@Test
	void backendThatDecodesInlineStartsAtOnce() {
		this.later = false;
		final UnitSound unitSound = label(false);
		assertEquals(1, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(0, this.pending.size());
	}

	@Test
	void unreadableFileIsAskedForAgainAtTheNextPlay() {
		final UnitSound unitSound = label(false);
		assertEquals(-1, unitSound.play(this.context, 0, 0, 0, 0));
		this.pending.get(0).accept(null);
		assertEquals(0, this.played.size());
		assertEquals(-1, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(2, this.pending.size(), "asked again, as a play of a file that could not be read was before");
	}

	@Test
	void aUnitInTheFogHasNoVoice() {
		this.later = false;
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "location", new float[] { 300, 500, 0 });
		final UnitSound voice = label(false);
		this.context.visibility = (x, y) -> (x != 300) || (y != 500);
		assertFalse(voice.playUnitResponse(this.context, unit, 0));
		assertFalse(voice.playUnitResponse(this.context, unit));
		assertEquals(0, this.played.size());
		// what the interface says of the order, and a script's sound at the place, are heard all the same
		assertTrue(voice.playInterfaceResponse(this.context, unit));
		assertEquals(2, voice.play(this.context, 300, 500, 0, 0));
		assertEquals(2, this.played.size());

		// silence in the fog does not count as having spoken
		final RenderUnit other = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(other, "location", new float[] { 300, 500, 0 });
		assertFalse(voice.playUnitResponse(this.context, other, 0));
		other.location[0] = 900;
		assertTrue(voice.playUnitResponse(this.context, other, 0));
	}

	@Test
	void soundsNotPlayedLatelyAreLetGoAndDecodedAgainAtTheNextPlay() {
		final UnitSound unitSound = label(false);
		unitSound.play(this.context, 0, 0, 0, 0);
		this.pending.get(0).accept(this.sound);
		assertEquals(0, unitSound.releaseUnplayedFor(60_000), "played just now");
		assertEquals(0, unitSound.releaseUnplayedFor(0), "still sounding");
		assertEquals(1, unitSound.releaseUnplayedFor(-1000), "over for a while");
		assertEquals(1, this.disposed);
		assertEquals(-1, unitSound.play(this.context, 0, 0, 0, 0));
		assertEquals(2, this.pending.size(), "decoded again off this thread");
		this.pending.get(1).accept(this.sound);
		assertEquals(2, this.played.size());
	}

	@Test
	void aLoopIsNeverLetGo() {
		final UnitSound unitSound = label(true);
		unitSound.play(this.context, 0, 0, 0, 0);
		assertEquals(0, unitSound.releaseUnplayedFor(-1_000_000));
		assertEquals(0, this.disposed);
	}
}
