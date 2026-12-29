package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.SharedSounds;

/**
 * A sound file of an event object. A model is built in one go, and decoding all of its sounds then held the game up,
 * so a file not decoded ahead is read and decoded on a helper thread where the backend can, when it is first played.
 * The decoded file is shared with the sound labels that name it.
 */
final class EventObjectSound implements Disposable {
	private final FileHandle backgroundHandle;
	private final FileHandle ownHandle;
	private final SharedSounds.File file;
	private Sound sound;
	// The plays that wait for the sound, null while none is being made.
	private List<Consumer<Sound>> waiting;
	private boolean disposed;

	/**
	 * @param backgroundHandle names the file as a read ahead of it does, so that it is taken over
	 * @param ownHandle        reads the file where the calling thread has to
	 */
	EventObjectSound(final FileHandle backgroundHandle, final FileHandle ownHandle) {
		this.backgroundHandle = backgroundHandle;
		this.ownHandle = ownHandle;
		this.file = SharedSounds.file(backgroundHandle);
		this.sound = this.file.holdIfReady(backgroundHandle);
	}

	/**
	 * Runs the play with the sound: now when it is made, else in a frame after it is done, so that the first play of
	 * the sound is not lost. The play is given null when the sound cannot be made.
	 */
	void whenReady(final Consumer<Sound> play) {
		if (this.sound != null) {
			play.accept(this.sound);
			return;
		}
		if (this.waiting != null) {
			this.waiting.add(play);
			return;
		}
		final List<Consumer<Sound>> plays = new ArrayList<>();
		plays.add(play);
		boolean started = false;
		try {
			started = this.file.makeLater(this.backgroundHandle, () -> {
				this.waiting = null;
				if (this.disposed) {
					return;
				}
				if (this.file.isMade()) {
					this.sound = this.file.hold(this.ownHandle);
				}
				else {
					DataErrors.report(DataErrors.MISSING_SOUND, this.backgroundHandle.path(),
							"Sound file not read: " + this.backgroundHandle.path());
				}
				for (final Consumer<Sound> waitingPlay : plays) {
					waitingPlay.accept(this.sound);
				}
			});
		}
		catch (final RuntimeException exc) {
			started = false;
		}
		if (started) {
			this.waiting = plays;
			return;
		}
		try {
			this.sound = this.file.hold(this.ownHandle);
		}
		catch (final RuntimeException exc) {
			Log.error(exc);
		}
		play.accept(this.sound);
	}

	@Override
	public void dispose() {
		this.disposed = true;
		if (this.sound != null) {
			this.sound = null;
			this.file.letGo();
		}
	}
}
