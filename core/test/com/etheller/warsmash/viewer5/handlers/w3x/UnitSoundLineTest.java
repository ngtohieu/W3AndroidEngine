package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;

/** Which line of its sound a unit says, and at which pitch. */
class UnitSoundLineTest {
	private final List<Sound> played = new ArrayList<>();
	private final List<Float> pitches = new ArrayList<>();
	private AudioExtension saved;
	private AudioContext context;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return sound();
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				UnitSoundLineTest.this.played.add(buffer);
				UnitSoundLineTest.this.pitches.add(pitch);
				return UnitSoundLineTest.this.played.size();
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	private static Sound sound() {
		return (Sound) Proxy.newProxyInstance(UnitSoundLineTest.class.getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> method.getName().equals("equals") ? proxy == args[0] : null);
	}

	@SuppressWarnings("unchecked")
	private static void addFiles(final UnitSound sound, final int count) {
		for (int i = 0; i < count; i++) {
			((List<String>) TestObjects.get(sound, "soundPaths")).add("Sound/" + i + ".wav");
			((List<Sound>) TestObjects.get(sound, "sounds")).add(sound());
			((List<FileHandle>) TestObjects.get(sound, "handles")).add(new FileHandle("Sound/" + i + ".wav"));
			((List<Float>) TestObjects.get(sound, "durations")).add(0f);
		}
	}

	private static UnitSound row(final String flags, final String variance) throws IOException {
		final DataTable table = new DataTable(null);
		table.readSLK(new ByteArrayInputStream(String.join("\n", "ID;PWXL;N;E", "B;X6;Y2;D0",
				"C;X1;Y1;K\"SoundName\"", "C;X2;K\"FileNames\"", "C;X3;K\"Flags\"", "C;X4;K\"Pitch\"",
				"C;X5;K\"PitchVariance\"", "C;X6;K\"Volume\"", "C;X1;Y2;K\"OwnWhat\"", "C;X2;K\"\"",
				"C;X3;K\"" + flags + "\"", "C;X4;K1", "C;X5;K" + variance, "C;X6;K127", "E", "")
				.getBytes(StandardCharsets.UTF_8)));
		return UnitSound.create(null, table, "Own", "What");
	}

	/** With thirty lines ten redraws all but always give another; drawing without looking back repeats some 66 times. */
	@Test
	void aUnitDoesNotSayTheSameLineTwiceInARow() {
		final UnitSound voice = new UnitSound(null, 1, 1, 0, 0, 0, 0, false);
		addFiles(voice, 30);
		int repeats = 0;
		for (int i = 0; i < 2000; i++) {
			final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(unit, "location", new float[3]);
			voice.playUnitResponse(this.context, unit);
		}
		for (int i = 1; i < this.played.size(); i++) {
			repeats += this.played.get(i) == this.played.get(i - 1) ? 1 : 0;
		}
		assertEquals(0, repeats);
	}

	@Test
	void aRepeatIsDrawnAgainTenTimesAtMost() {
		final int[] draws = new int[1];
		assertEquals(1, UnitSound.randomLine(3, 1, () -> {
			draws[0]++;
			return 0.4;
		}));
		assertEquals(11, draws[0]);
		draws[0] = 0;
		assertEquals(2, UnitSound.randomLine(3, 1, () -> draws[0]++ == 0 ? 0.4 : 0.9));
		assertEquals(2, draws[0]);
	}

	@Test
	void aSoundOfOneFilePlaysIt() {
		assertEquals(0, UnitSound.randomLine(1, 0, () -> 0.9));
		assertEquals(0, UnitSound.randomLine(0, -1, () -> 0.9));
	}

	private float pitchSpread(final UnitSound sound) {
		addFiles(sound, 60);
		this.pitches.clear();
		for (int i = 0; i < 60; i++) {
			sound.play(this.context, 0, 0, 0, i);
		}
		float lowest = Float.MAX_VALUE;
		float highest = -Float.MAX_VALUE;
		for (final float pitch : this.pitches) {
			lowest = Math.min(lowest, pitch);
			highest = Math.max(highest, pitch);
		}
		return highest - lowest;
	}

	@Test
	void thePitchVariesOnlyWhereTheRowAsksForIt() throws IOException {
		assertEquals(0f, pitchSpread(row("WANT3D", "0.2")));
		assertNotEquals(0f, pitchSpread(row("WANT3D,RANDOMPITCH", "0.2")));
		assertNotEquals(0f, pitchSpread(row("WANT3D|RANDOMPITCH", "0.2")));
		assertEquals(0f, pitchSpread(row("RANDOMPITCH", "0")));
		assertEquals(0f, pitchSpread(row("WANT3D,RANDOMPITCH", "1")));
	}
}
