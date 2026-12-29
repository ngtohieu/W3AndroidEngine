package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.SoundLoops;

/**
 * The sounds scripts make of files. All handles of a file are together one holder of its {@link SharedSounds.File},
 * beside the labels and models that name the same file.
 */
final class ScriptSounds {
	private static final class Held {
		private final SharedSounds.File file;
		/** Loops that a handle started again without stopping them, which no handle knows any more. */
		private final List<Long> loopsLeft = new ArrayList<>();

		private Held(final SharedSounds.File file) {
			this.file = file;
		}
	}

	private final Function<String, UnitSound.ScriptFile> files;
	private final Map<Sound, Held> held = new IdentityHashMap<>();
	private final SharedFileSounds<Sound> sounds;

	/** @param files gives what a script's sound path plays */
	ScriptSounds(final Function<String, UnitSound.ScriptFile> files) {
		this.files = files;
		this.sounds = new SharedFileSounds<>(path -> files.apply(path).getSoundKey(), this::make, this::makeLater,
				this::letGo);
	}

	Sound acquire(final String path) {
		return this.sounds.acquire(path, this.files.apply(path).getDuration());
	}

	void acquireLater(final String path, final Consumer<Sound> ready) {
		this.sounds.acquireLater(path, this.files.apply(path).getDuration(), ready);
	}

	Sound pin(final String path) {
		return this.sounds.pin(path, this.files.apply(path).getDuration());
	}

	void release(final Sound sound, final long nowMillis) {
		this.sounds.release(sound, nowMillis);
	}

	void sweep(final long nowMillis) {
		this.sounds.sweep(nowMillis);
	}

	String fileNameOf(final Sound sound) {
		return this.sounds.fileNameOf(sound);
	}

	/** Has a loop that no handle can stop any more end when the last handle of its file is done. */
	void loopLeft(final Sound sound, final long id) {
		final Held holding = this.held.get(sound);
		if (holding != null) {
			holding.loopsLeft.add(id);
		}
	}

	/** At the end of the game, where the sounds are freed with everything else the game made. */
	void clear() {
		this.sounds.clear();
		this.held.clear();
	}

	private Sound make(final String path) {
		final UnitSound.ScriptFile script = this.files.apply(path);
		final FileHandle handle = script.getHandle();
		if (handle == null) {
			DataErrors.report(DataErrors.MISSING_SOUND, script.getResolvedPath(),
					"Sound file not found: " + script.getResolvedPath());
			return null;
		}
		final SharedSounds.File file = SharedSounds.file(handle);
		final long start = PerfStats.ENABLED ? System.nanoTime() : 0;
		final Sound sound;
		try {
			sound = file.hold(handle);
		}
		catch (final Exception exc) {
			Log.error(exc);
			return null;
		}
		if (PerfStats.ENABLED) {
			PerfStats.loaded(script.getResolvedPath(), System.nanoTime() - start);
		}
		if (sound == null) {
			file.letGo();
			return null;
		}
		this.held.put(sound, new Held(file));
		return sound;
	}

	private boolean makeLater(final String path, final Consumer<Sound> done) {
		final FileHandle handle = this.files.apply(path).getHandle();
		if (handle == null) {
			return false;
		}
		final SharedSounds.File file = SharedSounds.file(handle);
		try {
			return file.makeLater(handle, () -> {
				final Sound sound = file.isMade() ? file.hold(handle) : null;
				if (this.held.containsKey(sound)) {
					// a handle needed the sound at once meanwhile, and it is held for all of them already
					file.letGo();
					done.accept(null);
					return;
				}
				if (sound != null) {
					this.held.put(sound, new Held(file));
				}
				done.accept(sound);
			});
		}
		catch (final RuntimeException exc) {
			return false;
		}
	}

	/** Nothing a script started may go on, but what a label or a model plays of the same file does. */
	private void letGo(final Sound sound) {
		final Held holding = this.held.remove(sound);
		if (holding.file.isHeldByOthers()) {
			for (final long id : holding.loopsLeft) {
				SoundLoops.stop(sound, id);
			}
		}
		else {
			SoundLoops.stopAll(sound);
		}
		holding.file.letGo();
	}
}
