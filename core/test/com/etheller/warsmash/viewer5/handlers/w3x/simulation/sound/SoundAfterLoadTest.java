package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/**
 * The voices made for a loaded game are heard again: a loop is started, a sound that plays once goes on where the
 * script has it, or stays silent where the backend cannot start it there.
 */
class SoundAfterLoadTest {
	private static final int START = 10;
	private static final int LOAD = 30;
	private static final float STEP = WarsmashConstants.SIMULATION_STEP_TIME;
	private static final float EPSILON = 1e-4f;

	private final List<String> calls = new ArrayList<>();
	private final List<Float> seeks = new ArrayList<>();
	private final List<Consumer<Sound>> pending = new ArrayList<>();
	private float backendDuration = 60f;
	private boolean later;
	private AudioExtension saved;
	private AudioContext context;
	private Sound sound;

	@BeforeEach
	void setUp() {
		this.saved = Extensions.audio;
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		this.sound = (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					this.calls.add(method.getName());
					return null;
				});
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				if (SoundAfterLoadTest.this.later) {
					SoundAfterLoadTest.this.pending.add(ready);
				}
				return SoundAfterLoadTest.this.later;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return SoundAfterLoadTest.this.sound;
			}

			@Override
			public float duration(final Sound buffer) {
				return SoundAfterLoadTest.this.backendDuration;
			}

			@Override
			public void seek(final Sound buffer, final long id, final float seconds) {
				SoundAfterLoadTest.this.calls.add("seek " + id);
				SoundAfterLoadTest.this.seeks.add(seconds);
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				SoundAfterLoadTest.this.calls.add(looping ? "loop" : "play");
				return 7;
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
	}

	private static SimSound file(final boolean looping, final float duration) {
		return new SimSound(SimSound.Kind.FILE, "a.wav", looping, false, false, 0, 0, "", null, null, duration);
	}

	private static SimSound label(final float... durations) {
		return new SimSound(SimSound.Kind.LABEL, "Label", false, false, false, 0, 0, "", null,
				new SoundLabelInfo(durations), durations.length == 0 ? 0 : durations[0]);
	}

	private CSoundFilename restoredFile(final SimSound sim) {
		final CSoundFilename voice = new CSoundFilename(this.sound, sim.getDuration(), this.context, sim.getLooping(),
				false, 0, 0, "");
		sim.restoreVoice(voice);
		voice.resumeAfterLoad(LOAD);
		return voice;
	}

	private CSoundFilename restoredFileAwaiting(final SimSound sim) {
		final CSoundFilename voice = new CSoundFilename(null, sim.getDuration(), this.context, sim.getLooping(),
				false, 0, 0, "");
		voice.awaitSound();
		sim.restoreVoice(voice);
		voice.resumeAfterLoad(LOAD);
		return voice;
	}

	@SuppressWarnings("unchecked")
	private static UnitSound unitSound(final float pitch, final int files) {
		final UnitSound sound = new UnitSound(null, 1, pitch, 0, 0, 0, 0, false);
		for (int i = 0; i < files; i++) {
			((List<String>) TestObjects.get(sound, "soundPaths")).add("Sound/Test.wav");
			((List<Sound>) TestObjects.get(sound, "sounds")).add(null);
			((List<FileHandle>) TestObjects.get(sound, "handles")).add(new FileHandle("Sound/Test.wav"));
			((List<Float>) TestObjects.get(sound, "durations")).add(5f);
		}
		return sound;
	}

	private CSoundFromLabel restoredLabel(final SimSound sim, final UnitSound unitSound, final int[] tick) {
		final CSoundFromLabel voice = new CSoundFromLabel(unitSound, this.context, sim.getLooping(), false, false, 0,
				0);
		sim.restoreVoice(voice);
		if (tick != null) {
			voice.setPresentedTick(() -> tick[0]);
		}
		voice.resumeAfterLoad(LOAD);
		return voice;
	}

	private void assertResumedAt(final float seconds) {
		assertEquals(Arrays.asList("play", "seek 7"), this.calls);
		assertEquals(seconds, this.seeks.get(0), EPSILON);
	}

	@Test
	void aLoopIsStartedOnce() {
		final SimSound sim = file(true, 5f);
		sim.start(START);
		restoredFile(sim);
		assertEquals(Collections.singletonList("loop"), this.calls);
	}

	@Test
	void aLoopIsStartedWhereTheBackendCannotSeek() {
		this.backendDuration = 0;
		final SimSound sim = file(true, 5f);
		sim.start(START);
		restoredFile(sim);
		assertEquals(Collections.singletonList("loop"), this.calls);
	}

	@Test
	void aSoundThatPlaysOnceGoesOnWhereItWas() {
		final SimSound sim = file(false, 5f);
		sim.start(START);
		final CSoundFilename voice = restoredFile(sim);
		assertResumedAt((LOAD - START) * STEP);
		// it is the voice that a stop ends
		voice.stop();
		assertEquals("stop", this.calls.get(2));
	}

	@Test
	void aFasterSoundIsFurtherIntoItsFile() {
		final SimSound sim = file(false, 5f);
		sim.setPitch(1.5f);
		sim.setPlayPosition(500);
		sim.start(START);
		restoredFile(sim);
		assertResumedAt(((LOAD - START) * STEP * 1.5f) + 0.5f);
	}

	@Test
	void aSoundIsSilentWhereTheBackendCannotSeek() {
		this.backendDuration = 0;
		final SimSound sim = file(false, 5f);
		sim.start(START);
		restoredFile(sim);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void aSoundWhoseFileIsOverBeforeItsScriptLengthIsSilent() {
		this.backendDuration = 0.8f;
		final SimSound sim = file(false, 1f);
		sim.setDuration(5f);
		sim.start(START);
		restoredFile(sim);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void whatDidNotPlayStaysSilent() {
		restoredFile(file(false, 5f));
		restoredFile(file(true, 5f));
		final SimSound stopped = file(false, 5f);
		stopped.start(START);
		stopped.stop();
		restoredFile(stopped);
		final SimSound stoppedLoop = file(true, 5f);
		stoppedLoop.start(START);
		stoppedLoop.stop();
		restoredFile(stoppedLoop);
		final SimSound finished = file(false, 0.5f);
		finished.start(START);
		restoredFile(finished);
		final SimSound killed = file(false, 0.5f);
		killed.start(START);
		killed.killWhenDone();
		restoredFile(killed);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void aSoundReadAfterTheLoadStartsThenWhereItIsByThen() {
		final SimSound sim = file(false, 5f);
		sim.start(START);
		final CSoundFilename voice = restoredFileAwaiting(sim);
		assertEquals(Collections.emptyList(), this.calls);
		voice.bindSound(this.sound, LOAD + 10);
		assertResumedAt(((LOAD + 10) - START) * STEP);
	}

	@Test
	void aSoundReadBeforeTheFirstFrameStartsWhereTheSaveLeftIt() {
		final SimSound sim = file(false, 5f);
		sim.start(START);
		restoredFileAwaiting(sim).bindSound(this.sound, 0);
		assertResumedAt((LOAD - START) * STEP);
	}

	@Test
	void aLoopReadAfterTheLoadStartsThen() {
		final SimSound sim = file(true, 5f);
		sim.start(START);
		restoredFileAwaiting(sim).bindSound(this.sound, LOAD + 10);
		assertEquals(Collections.singletonList("loop"), this.calls);
	}

	@Test
	void aSoundOverOrStoppedBeforeItIsReadIsSilent() {
		final SimSound sim = file(false, 5f);
		sim.start(START);
		restoredFileAwaiting(sim).bindSound(this.sound, START + 100);
		final CSoundFilename stopped = restoredFileAwaiting(sim);
		stopped.stop();
		stopped.bindSound(this.sound, LOAD + 1);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void aSoundStartedAgainBeforeItIsReadPlaysFromItsStart() {
		final SimSound sim = file(false, 5f);
		sim.start(START);
		final CSoundFilename voice = restoredFileAwaiting(sim);
		voice.start(LOAD + 2);
		voice.bindSound(this.sound, LOAD + 10);
		assertEquals(Collections.singletonList("play"), this.calls);
	}

	@Test
	void aLabelsSoundGoesOnWhereItWasAtItsOwnPitch() {
		final SimSound sim = label(5f);
		sim.start(START);
		final CSoundFromLabel voice = restoredLabel(sim, unitSound(2f, 1), null);
		assertResumedAt((LOAD - START) * STEP * 2);
		voice.stop();
		assertEquals("stop", this.calls.get(2));
	}

	@Test
	void aLabelsSoundIsSilentWhereTheBackendCannotSeek() {
		this.backendDuration = 0;
		final SimSound sim = label(5f);
		sim.start(START);
		restoredLabel(sim, unitSound(1f, 1), null);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void aLabelsSoundMadeAfterTheLoadStartsWhereItIsByThen() {
		this.later = true;
		final SimSound sim = label(5f);
		sim.start(START);
		final int[] tick = { 0 };
		restoredLabel(sim, unitSound(1f, 1), tick);
		assertEquals(Collections.emptyList(), this.calls);
		tick[0] = LOAD + 10;
		this.pending.get(0).accept(this.sound);
		assertResumedAt(((LOAD + 10) - START) * STEP);
	}

	@Test
	void aLabelsSoundStoppedBeforeItIsMadeIsSilent() {
		this.later = true;
		final SimSound sim = label(5f);
		sim.start(START);
		restoredLabel(sim, unitSound(1f, 1), new int[1]).stop();
		this.pending.get(0).accept(this.sound);
		assertEquals(Collections.emptyList(), this.calls);
	}

	@Test
	void aLabelWithoutTheFileThatPlayedIsSilent() {
		final SimSound sim = label(5f);
		sim.start(START);
		restoredLabel(sim, unitSound(1f, 0), null);
		assertEquals(Collections.emptyList(), this.calls);
	}

	/** The natives give a loaded game's sounds their voices and have them go on at the game's step. */
	@Test
	void theVoiceOfALoadedGamesSoundIsToldToResume() throws ReflectiveOperationException {
		restoreVoices(false);
		assertResumedAt((LOAD - START) * STEP);
	}

	@Test
	void theVoiceOfALoadedGamesLoopIsToldToResume() throws ReflectiveOperationException {
		restoreVoices(true);
		assertEquals(Collections.singletonList("loop"), this.calls);
	}

	private void restoreVoices(final boolean looping) throws ReflectiveOperationException {
		final SimSound sim = new SimSound(SimSound.Kind.LABEL, "Label", looping, true, false, 0, 0, "", null,
				new SoundLabelInfo(new float[] { 5f }), 5f);
		sim.start(START);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.worldScene = TestObjects.allocate(WorldScene.class);
		viewer.worldScene.audioContext = this.context;
		viewer.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(viewer.simulation, "gameTurnTick", LOAD);
		final KeyedSounds sounds = new KeyedSounds(null, null);
		final Map<String, UnitSound> known = new HashMap<>();
		known.put("Label", unitSound(1f, 1));
		TestObjects.set(sounds, "keyToSound", known);
		TestObjects.set(viewer, "uiSounds", sounds);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.SoundVoices")
				.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(viewer, null, null), "restoreVoices", new Class<?>[] { List.class },
				Collections.singletonList(sim));
	}
}
