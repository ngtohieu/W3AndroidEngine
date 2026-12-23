package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.AudioBufferSource;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * What scripts see of a sound is kept in game steps: it plays from the step it was started for its script length, the
 * same on every computer whether or not it has an audio device or has loaded the file yet.
 */
public abstract class AbstractCSound extends AllocatedHandle implements CSound {
	@SavedDefault("-1")
	private float duration = -1;
	private float fileDuration;
	private int startTick;
	private float playPosition;
	private boolean started;
	private boolean stopped;
	private boolean killWhenDone;

	protected AbstractCSound(final float fileDuration) {
		this.fileDuration = fileDuration;
	}

	protected abstract boolean isLooping();

	/** Makes the sound heard; the script state is already updated. */
	protected abstract void play();

	/** Makes the sound silent; the script state is already updated. */
	protected abstract void silence();

	@Override
	public final void start(final int gameTurnTick) {
		if (begin(gameTurnTick)) {
			play();
		}
	}

	@Override
	public final void startUnheard(final int gameTurnTick) {
		begin(gameTurnTick);
	}

	private boolean begin(final int gameTurnTick) {
		if (isKilled(gameTurnTick)) {
			return false;
		}
		this.startTick = gameTurnTick;
		this.started = true;
		this.stopped = false;
		starting(gameTurnTick);
		return true;
	}

	/** Called as a start begins, before the sound is made heard. */
	protected void starting(final int gameTurnTick) {
	}

	/** The length of the file a start plays, when it can differ between starts. */
	protected final void setFileDuration(final float fileDuration) {
		this.fileDuration = fileDuration;
	}

	@Override
	public final void stop() {
		this.stopped = true;
		silence();
	}

	@Override
	public float getDuration() {
		return this.duration >= 0 ? this.duration : this.fileDuration;
	}

	/** The length of the file itself, 0 when it is not known; {@link #getDuration} is what scripts wait for. */
	public final float getFileDuration() {
		return this.fileDuration;
	}

	@Override
	public void setDuration(final float seconds) {
		this.duration = seconds;
	}

	private float getElapsed(final int gameTurnTick) {
		return ((gameTurnTick - this.startTick) * WarsmashConstants.SIMULATION_STEP_TIME) + this.playPosition;
	}

	@Override
	public void setPlayPosition(final int millisecs) {
		this.playPosition = Math.max(0, millisecs) / 1000f;
	}

	/** Where a start begins, in seconds; the audio is played from its start when the platform cannot seek. */
	protected final float getPlayPosition() {
		return this.playPosition;
	}

	@Override
	public boolean isPlaying(final int gameTurnTick) {
		return this.started && !this.stopped
				&& (isLooping() || (getElapsed(gameTurnTick) < getDuration()));
	}

	@Override
	public final void resumeAfterLoad(final int gameTurnTick) {
		if (isPlaying(gameTurnTick)) {
			resume(gameTurnTick);
		}
	}

	/** Makes a sound that plays in a loaded game heard again; one that plays once needs a {@link ResumedSource}. */
	protected void resume(final int gameTurnTick) {
		if (isLooping()) {
			play();
		}
	}

	/** Starts a sound that plays once where it is at this step, and not at all where the backend cannot do that. */
	final class ResumedSource extends AudioBufferSource {
		private final int gameTurnTick;

		ResumedSource(final int gameTurnTick) {
			this.gameTurnTick = gameTurnTick;
		}

		@Override
		public long start(final int value, final float volume, final float pitch, final boolean looping) {
			final float length = this.buffer == null ? 0 : Extensions.audio.duration(this.buffer);
			final float played = (this.gameTurnTick - AbstractCSound.this.startTick)
					* WarsmashConstants.SIMULATION_STEP_TIME;
			final float offset = (played * (pitch > 0 ? pitch : 1)) + getPlayPosition();
			// A backend that cannot seek tells no length; a file shorter than the script length is over by now.
			if (offset >= length) {
				return -1;
			}
			final long id = super.start(value, volume, pitch, looping);
			if (id != -1) {
				Extensions.audio.seek(this.buffer, id, offset);
			}
			return id;
		}
	}

	/**
	 * 1.29: counted from the last start whether or not the sound was stopped since, and 0 for one never started.
	 */
	@Override
	public float getRemainingTime(final int gameTurnTick) {
		if (!this.started) {
			return 0;
		}
		return Math.max(0, getDuration() - getElapsed(gameTurnTick));
	}

	/** The script state another sound of the same sequence of calls has reached. */
	final void restoreScriptState(final AbstractCSound from) {
		this.duration = from.duration;
		this.fileDuration = from.fileDuration;
		this.startTick = from.startTick;
		this.playPosition = from.playPosition;
		this.started = from.started;
		this.stopped = from.stopped;
		this.killWhenDone = from.killWhenDone;
	}

	@Override
	public void killWhenDone() {
		this.killWhenDone = true;
	}

	@Override
	public boolean isKilled(final int gameTurnTick) {
		return this.killWhenDone && !isPlaying(gameTurnTick);
	}
}
