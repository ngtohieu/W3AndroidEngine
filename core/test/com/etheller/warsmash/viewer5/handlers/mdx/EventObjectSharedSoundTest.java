package com.etheller.warsmash.viewer5.handlers.mdx;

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
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.SharedSounds;

/** The sound of a model's event is the one a label of the same file has, and goes once. */
class EventObjectSharedSoundTest {
	private final CompoundDataSource data = new CompoundDataSource(new ArrayList<>());
	private final List<Consumer<Sound>> pending = new ArrayList<>();
	private final List<String> made = new ArrayList<>();
	private final List<String> prefetched = new ArrayList<>();
	private int disposed;
	private boolean later;
	private AudioExtension saved;
	private SessionResources.Scope scope;

	@BeforeEach
	void setUp() {
		this.scope = SessionResources.begin();
		this.saved = Extensions.audio;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				return 0;
			}

			@Override
			public void prefetchSound(final FileHandle file) {
				EventObjectSharedSoundTest.this.prefetched.add(file.path());
			}

			@Override
			public Sound newSound(final FileHandle file) {
				EventObjectSharedSoundTest.this.made.add(file.path());
				return sound();
			}

			@Override
			public Sound newSoundIfReady(final FileHandle file) {
				return EventObjectSharedSoundTest.this.later ? null : newSound(file);
			}

			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				EventObjectSharedSoundTest.this.pending.add(ready);
				return true;
			}
		};
	}

	@AfterEach
	void tearDown() {
		Extensions.audio = this.saved;
		this.scope.dispose();
	}

	private Sound sound() {
		return (Sound) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "dispose":
						this.disposed++;
						return null;
					case "equals":
						return proxy == args[0];
					case "hashCode":
						return System.identityHashCode(proxy);
					default:
						return null;
					}
				});
	}

	private FileHandle handle(final String path) {
		return DataSourceFileHandle.ofResolved(this.data, path);
	}

	private EventObjectSound event(final String path) {
		return new EventObjectSound(handle(path), handle(path));
	}

	private static Sound played(final EventObjectSound event) {
		final Sound[] played = new Sound[1];
		event.whenReady(sound -> played[0] = sound);
		return played[0];
	}

	private Sound label(final String path) {
		return SharedSounds.file(handle(path)).hold(handle(path));
	}

	@Test
	void theFileIsThatOfTheLabelHoweverItIsSpelled() {
		final Sound label = label("Units\\Human\\Footman\\FootmanDeath.wav");
		final EventObjectSound event = event("units/human/footman/FootmanDeath.wav");
		assertSame(label, played(event));
		assertEquals(1, this.made.size());
		event.dispose();
		assertEquals(0, this.disposed, "the label has it still");
	}

	@Test
	void itGoesOnceAtTheEndOfTheGame() {
		final EventObjectSound event = event("Death.wav");
		this.scope.dispose();
		event.dispose();
		assertEquals(1, this.disposed);
	}

	@Test
	void itGoesWithTheModelsWhenNothingElseHasIt() {
		event("Death.wav").dispose();
		assertEquals(1, this.disposed);
	}

	@Test
	void anEventWaitsForTheSoundALabelIsHavingMade() {
		this.later = true;
		final SharedSounds.File file = SharedSounds.file(handle("Death.wav"));
		file.makeLater(handle("Death.wav"), () -> file.hold(handle("Death.wav")));
		final EventObjectSound event = event("Death.wav");
		final List<Sound> played = new ArrayList<>();
		event.whenReady(played::add);
		assertEquals(1, this.pending.size());
		final Sound sound = sound();
		this.pending.get(0).accept(sound);
		assertEquals(1, played.size());
		assertSame(sound, played.get(0));
	}

	@Test
	void aSoundMadeForAModelThatIsGoneIsDropped() {
		this.later = true;
		final EventObjectSound event = event("Death.wav");
		event.whenReady(sound -> {
		});
		event.dispose();
		this.pending.get(0).accept(sound());
		assertEquals(1, this.disposed);
	}

	@Test
	void aLabelThatWaitsBehindAModelThatIsGoneGetsTheSound() {
		this.later = true;
		final EventObjectSound event = event("Death.wav");
		event.whenReady(sound -> {
		});
		final SharedSounds.File file = SharedSounds.file(handle("Death.wav"));
		final List<Sound> held = new ArrayList<>();
		file.makeLater(handle("Death.wav"), () -> held.add(file.isMade() ? file.hold(handle("Death.wav")) : null));
		event.dispose();
		final Sound sound = sound();
		this.pending.get(0).accept(sound);
		assertSame(sound, held.get(0));
		assertEquals(0, this.disposed);
	}

	@Test
	void whatWasReadAheadUnderAnotherSpellingIsTakenOver() {
		final FileHandle ahead = handle("Units\\Death.wav");
		SharedSounds.file(ahead).prefetch(ahead);
		SharedSounds.file(handle("units/death.wav")).prefetch(handle("units/death.wav"));
		event("units/death.wav");
		assertEquals("[Units\\Death.wav]", this.prefetched.toString());
		assertEquals(this.prefetched, this.made);
	}
}
