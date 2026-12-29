package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.gl.Extensions;

/**
 * The decoded files of the sound labels, of the sound events of models and of the sounds scripts make, one for each file
 * however many of them name it: the answers of a unit are often those of others too, a model's death cry is that of a label, and each kept a
 * decoded copy of its own. The menu and the map each have their own files.
 */
public final class SharedSounds {
	private final Map<String, File> files = new HashMap<>();

	private SharedSounds() {
	}

	/** The file for the labels and models of the screen that is up. The tables spell the same path in several ways. */
	public static File file(final FileHandle handle) {
		return SessionResources.part(SharedSounds.class, SharedSounds::new).files.computeIfAbsent(keyOf(handle),
				key -> SessionResources.track(new File()));
	}

	/** The same for every spelling of a file's path. */
	static String keyOf(final FileHandle handle) {
		return DataSourceFileHandle.storageKey(handle).replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	/** Those that hold it are the labels, the sound events and the scripts. */
	public static final class File implements Disposable {
		private Sound sound;
		/** The name the file was read ahead under, which the one that makes the sound may spell in another way. */
		private FileHandle readAhead;
		private int holders;
		private boolean ended;
		/** Those waiting for the sound, null while none is being made off this thread. */
		private List<Runnable> waiting;

		private File() {
		}

		public boolean isMade() {
			return this.sound != null;
		}

		/** Starts reading the file ahead unless it is there, is being made or was read ahead. */
		public void prefetch(final FileHandle handle) {
			if ((this.sound == null) && (this.waiting == null) && (this.readAhead == null)) {
				this.readAhead = handle;
				Extensions.audio.prefetchSound(handle);
			}
		}

		private FileHandle named(final FileHandle handle) {
			return this.readAhead == null ? handle : this.readAhead;
		}

		/** The sound for one more holder, made now when there is none; it stays until each has let go of it. */
		public Sound hold(final FileHandle handle) {
			if (this.sound == null) {
				take(Extensions.audio.newSound(named(handle)));
			}
			this.holders++;
			return this.sound;
		}

		/** The sound for one more holder when it is there or can be made at once, else null and nothing is held. */
		public Sound holdIfReady(final FileHandle handle) {
			if ((this.sound == null) && (this.waiting == null)) {
				take(Extensions.audio.newSoundIfReady(named(handle)));
			}
			if (this.sound != null) {
				this.holders++;
			}
			return this.sound;
		}

		private void take(final Sound made) {
			if (made != null) {
				this.readAhead = null;
				this.sound = made;
			}
		}

		/** Lets a sound go that was made for those that need it no more. */
		private void dropUnheld() {
			if (this.holders == 0) {
				free();
			}
		}

		/** The end of the screen, which may be before a model of it lets go and before a sound being made is there. */
		@Override
		public void dispose() {
			this.ended = true;
			free();
		}

		private void free() {
			if (this.sound != null) {
				this.sound.dispose();
				this.sound = null;
			}
		}

		/** Whether another than the one that asks holds the sound. */
		boolean isHeldByOthers() {
			return this.holders > 1;
		}

		/** @return whether that was the last holder, and the sound is gone */
		public boolean letGo() {
			this.holders--;
			if (this.holders > 0) {
				return false;
			}
			free();
			return true;
		}

		/**
		 * Has the sound made off this thread.
		 *
		 * @param ready is run in a later frame, when the sound {@link #isMade} or could not be made
		 * @return false when that cannot be done, or the sound is there already
		 */
		public boolean makeLater(final FileHandle handle, final Runnable ready) {
			if (this.sound != null) {
				return false;
			}
			if (this.waiting != null) {
				this.waiting.add(ready);
				return true;
			}
			final List<Runnable> asked = new ArrayList<>();
			asked.add(ready);
			final boolean started = Extensions.audio.newSoundLater(named(handle), made -> {
				this.waiting = null;
				if ((this.sound == null) && !this.ended) {
					take(made);
				}
				else if (made != null) {
					// made by another way (a preload) while this one was read, or its screen is gone
					made.dispose();
				}
				asked.forEach(Runnable::run);
				// those that asked may all be gone
				dropUnheld();
			});
			if (started) {
				this.waiting = asked;
			}
			return started;
		}
	}
}
