package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundFilename;

/** The sounds a script makes of files are those the labels and models of the same files have, and go once. */
class ScriptSoundsTest {
	private static final int DONE = 1000;

	@TempDir
	File temp;

	private final List<String> made = new ArrayList<>();
	private final List<String> calls = new ArrayList<>();
	private final List<Consumer<Sound>> pending = new ArrayList<>();
	private final Map<String, UnitSound.ScriptFile> files = new HashMap<>();
	private final List<CSoundFilename> killed = new ArrayList<>();
	private boolean later;
	private long nextId = 1;
	private long now;
	private AudioExtension saved;
	private SessionResources.Scope scope;
	private DataSource data;
	private AudioContext context;
	private ScriptSounds sounds;

	@BeforeEach
	void setUp() throws IOException {
		for (final String name : new String[] { "Horn.wav", "Drum.wav" }) {
			final File file = new File(this.temp, "Sound/" + name);
			Files.createDirectories(file.getParentFile().toPath());
			Files.write(file.toPath(), new byte[64]);
		}
		this.data = new FolderDataSource(this.temp.toPath());
		this.scope = SessionResources.begin();
		this.saved = Extensions.audio;
		this.context = new AudioContext(new AudioContext.Listener.Placed(), null);
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				final long id = ScriptSoundsTest.this.nextId++;
				ScriptSoundsTest.this.calls.add("play " + id);
				return id;
			}

			@Override
			public Sound newSound(final FileHandle file) {
				ScriptSoundsTest.this.made.add(file.path());
				return sound(file.path());
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				if (ScriptSoundsTest.this.later) {
					ScriptSoundsTest.this.made.add(file.path());
					ScriptSoundsTest.this.pending.add(ready);
				}
				return ScriptSoundsTest.this.later;
			}
		};
		this.sounds = new ScriptSounds(this::file);
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
		this.scope.dispose();
	}

	private UnitSound.ScriptFile file(final String path) {
		return this.files.computeIfAbsent(path == null ? "" : path, key -> UnitSound.scriptFile(this.data, key));
	}

	private Sound sound(final String name) {
		return (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "equals":
						return proxy == args[0];
					case "hashCode":
						return System.identityHashCode(proxy);
					case "dispose":
						this.calls.add("dispose");
						return null;
					case "stop":
						this.calls.add(args == null ? "stop all" : "stop " + args[0]);
						return null;
					default:
						return null;
					}
				});
	}

	private int count(final String call) {
		int count = 0;
		for (final String made : this.calls) {
			count += made.equals(call) ? 1 : 0;
		}
		return count;
	}

	private SharedSounds.File label(final String path) {
		return SharedSounds.file(handle(path));
	}

	private FileHandle handle(final String path) {
		return DataSourceFileHandle.ofResolved(this.data, path);
	}

	/** A handle as the script's voices are made and followed. */
	private CSoundFilename scriptSound(final String path, final boolean looping) {
		final CSoundFilename handle = new CSoundFilename(null, 2f, this.context, looping, false, 0, 0, "");
		handle.setOwner(new CSoundFilename.Owner() {
			@Override
			public void watchKilled(final CSoundFilename one) {
				ScriptSoundsTest.this.killed.add(one);
			}

			@Override
			public void releaseSound(final Sound sound) {
				ScriptSoundsTest.this.sounds.release(sound, ScriptSoundsTest.this.now);
			}

			@Override
			public void loopLeft(final Sound sound, final long id) {
				ScriptSoundsTest.this.sounds.loopLeft(sound, id);
			}
		});
		handle.awaitSound();
		this.sounds.acquireLater(path, made -> handle.bindSound(made, 0));
		return handle;
	}

	private void frame(final int tick, final long millis) {
		this.now = millis;
		this.killed.removeIf(one -> one.releaseIfDone(tick));
		this.sounds.sweep(millis);
	}

	@Test
	void aScriptTakesTheSoundOfTheLabelHoweverItSpellsThePath() {
		final Sound label = label("Sound\\Horn.wav").hold(handle("Sound\\Horn.wav"));
		assertSame(label, this.sounds.acquire("sound/horn.wav"));
		assertSame(label, this.sounds.acquire("Sound\\Horn.mp3"));
		assertEquals(1, this.made.size());
		this.sounds.release(label, 0);
		this.sounds.sweep(1_000_000);
		assertEquals(0, count("dispose"), "a handle has it still");
		this.sounds.release(label, 0);
		this.sounds.sweep(1_000_000);
		assertEquals(0, count("dispose"), "the label has it still");
		assertTrue(label("Sound\\Horn.wav").letGo());
		assertEquals(1, count("dispose"));
	}

	@Test
	void theLastUserFreesItWhenThatIsTheScript() {
		final SharedSounds.File label = label("Sound\\Horn.wav");
		final Sound sound = label.hold(handle("Sound\\Horn.wav"));
		this.sounds.acquire("Sound\\Horn.wav");
		assertFalse(label.letGo());
		assertEquals(0, count("dispose"));
		this.sounds.release(sound, 0);
		this.sounds.sweep(1_000_000);
		assertEquals(1, count("dispose"));
		this.scope.dispose();
		assertEquals(1, count("dispose"));
	}

	@Test
	void aSoundDestroyedWhileItPlaysIsHeardToItsEndAndLeavesTheLabelsPlays() {
		final SharedSounds.File label = label("Sound\\Horn.wav");
		label.hold(handle("Sound\\Horn.wav"));
		final CSoundFilename handle = scriptSound("Sound\\Horn.wav", false);
		handle.start(0);
		handle.killWhenDone();
		frame(1, 100);
		assertEquals("[play 1]", this.calls.toString());
		frame(DONE, 10_000);
		frame(DONE, 1_000_000);
		assertEquals("[play 1]", this.calls.toString(), "nothing of the label's is stopped or freed");
		assertTrue(label.letGo());
		assertEquals("[play 1, dispose]", this.calls.toString());
	}

	@Test
	void aLoopStartedAgainEndsWithItsHandlesThoughALabelKeepsTheFile() {
		label("Sound\\Horn.wav").hold(handle("Sound\\Horn.wav"));
		final CSoundFilename handle = scriptSound("Sound\\Horn.wav", true);
		handle.start(0);
		handle.start(5);
		handle.killWhenDone();
		handle.stop();
		frame(DONE, 10_000);
		final List<String> before = new ArrayList<>(this.calls);
		frame(DONE, 1_000_000);
		final List<String> after = new ArrayList<>(this.calls.subList(before.size(), this.calls.size()));
		assertEquals(2, count("play 1") + count("play 2"));
		assertEquals(1, count("stop 2"), this.calls::toString);
		assertEquals("[stop 1]", after.toString());
	}

	@Test
	void aSoundMadeAgainEachSecondIsDecodedOnceAndGoesOnce() {
		for (int second = 0; second < 60; second++) {
			final CSoundFilename handle = scriptSound((second % 2) == 0 ? "Sound\\Drum.wav" : "sound/drum.wav", false);
			handle.killWhenDone();
			frame(DONE, second * 1000L);
		}
		assertEquals(1, this.made.size());
		assertEquals(0, count("dispose"));
		frame(DONE, 1_000_000);
		assertEquals(1, count("dispose"));
	}

	@Test
	void aSoundOfALoadedGameStaysAndIsFreedWithTheGame() {
		final Sound restored = this.sounds.pin("Sound\\Horn.wav");
		assertEquals("Sound\\Horn.wav", this.sounds.fileNameOf(restored));
		final SharedSounds.File label = label("Sound\\Horn.wav");
		assertSame(restored, label.hold(handle("Sound\\Horn.wav")));
		final CSoundFilename handle = scriptSound("Sound\\Horn.wav", false);
		handle.killWhenDone();
		frame(DONE, 0);
		frame(DONE, 1_000_000);
		assertFalse(label.letGo());
		assertEquals(0, count("dispose"));
		this.sounds.clear();
		this.scope.dispose();
		assertEquals(1, count("dispose"));
	}

	@Test
	void aSoundNeededAtOnceWhileItIsDecodedIsHeldOnce() {
		this.later = true;
		final List<Sound> got = new ArrayList<>();
		this.sounds.acquireLater("Sound\\Horn.wav", got::add);
		final Sound now = this.sounds.acquire("Sound\\Horn.wav");
		assertEquals(1, got.size());
		assertSame(now, got.get(0));
		this.pending.get(0).accept(sound("late"));
		assertEquals(1, count("dispose"), "the one that came late");
		this.sounds.release(now, 0);
		this.sounds.release(now, 0);
		this.sounds.sweep(1_000_000);
		assertEquals(2, count("dispose"));
	}

	@Test
	void aSoundWaitsForTheDecodingALabelStarted() {
		this.later = true;
		final SharedSounds.File label = label("Sound\\Horn.wav");
		label.makeLater(handle("Sound\\Horn.wav"), () -> label.hold(handle("Sound\\Horn.wav")));
		final List<Sound> got = new ArrayList<>();
		this.sounds.acquireLater("sound/horn.wav", got::add);
		assertEquals(1, this.pending.size());
		final Sound sound = sound("made");
		this.pending.get(0).accept(sound);
		assertSame(sound, got.get(0));
	}

	@Test
	void aFileThatIsMissingOrCannotBeDecodedGivesNoSound() {
		assertNull(this.sounds.acquire("Sound\\Nothing.wav"));
		assertNull(this.sounds.acquire(null));
		this.later = true;
		final List<Sound> got = new ArrayList<>();
		this.sounds.acquireLater("Sound\\Horn.wav", got::add);
		this.pending.get(0).accept(null);
		assertEquals(1, got.size());
		assertNull(got.get(0));
		assertNotNull(label("Sound\\Horn.wav").hold(handle("Sound\\Horn.wav")));
	}

	@Test
	void thePreloadOfAScriptReadsAFileOnceForAllThatNameIt() {
		final List<String> ahead = new ArrayList<>();
		final AudioExtension audio = Extensions.audio;
		Extensions.audio = (AudioExtension) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { AudioExtension.class }, (proxy, method, args) -> {
					if ("prefetchSound".equals(method.getName())) {
						ahead.add(((FileHandle) args[0]).path());
						return null;
					}
					return method.invoke(audio, args);
				});
		file("Sound\\Horn.wav").prefetch();
		file("sound/horn.wav").prefetch();
		file("Sound\\Nothing.wav").prefetch();
		assertEquals(1, ahead.size());
		this.sounds.acquire("sound/horn.wav");
		assertEquals(ahead, this.made, "the one read ahead is taken");
	}

	/** The end of the game through the viewer, which a sound of a script and one of a label reach alike. */
	@Test
	void theViewerHandsOutTheSharedSounds() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptSounds", this.sounds);
		final Sound sound = viewer.getFileSound("Sound\\Horn.wav");
		assertSame(sound, label("Sound\\Horn.wav").hold(handle("Sound\\Horn.wav")));
		assertSame(sound, viewer.getRestoredFileSound("Sound\\Horn.wav"));
		assertEquals("Sound\\Horn.wav", viewer.getFileSoundName(sound));
	}

	/** A label's stop ends all its own loops, however many, while a script holds the file they play. */
	@Test
	void everyPlacedLoopOfALabelEndsWithIt() {
		this.context.world = true;
		final UnitSound ambience = new UnitSound(this.data, 1, 1, 0, 100, 1000, 1000, true);
		TestObjects.set(ambience, "unresolvedFiles", new String[] { "Sound\\Horn.wav" });
		this.sounds.acquire("Sound\\Horn.wav");
		final List<Long> ids = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			// heard and out of hearing
			ids.add(ambience.play(this.context, i * 1000, 0, 0, 0));
			ambience.play(this.context, 0, 0, 0, 0, false);
		}
		assertTrue(ids.stream().allMatch(SoundLoops::isPlaced));
		ambience.stop();
		assertEquals(0, ids.stream().filter(SoundLoops::isLive).count(), "loops that go on");
	}
}
