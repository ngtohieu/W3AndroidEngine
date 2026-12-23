package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import java.util.function.IntSupplier;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.AudioBufferSource;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.AudioPanner;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

public class CSoundFromLabel extends AbstractCSound {
	private final UnitSound sound;
	private final boolean looping;
	private final boolean is3d;
	private final boolean stopWhenOutOfRange;
	private final int fadeInRate;
	private final int fadeOutRate;
	private final AudioContext audioContext;
	private final CSoundParameters parameters = new CSoundParameters();
	private int starts;
	private int variant;
	// What the last start made heard, so that stopping ends it and not another sound's plays of the same file.
	@SavedTransient
	private Sound playedSound;
	@SavedTransient
	private long playedId;
	@SavedTransient
	private boolean playedHeard;
	// A loop whose sound is being made in the background starts when it is made, unless stopped meanwhile.
	@SavedTransient
	private boolean playWhenMade;
	// The same for a sound that plays once and that a loaded game goes on with, which played by this step.
	@SavedTransient
	private boolean resumeWhenMade;
	@SavedTransient
	private int resumeTick;
	@SavedTransient
	private IntSupplier presentedTick;

	/**
	 * @param sound the label's sound, null when the label is unknown
	 */
	public CSoundFromLabel(final UnitSound sound, final AudioContext audioContext, final boolean looping,
			final boolean is3d, final boolean stopWhenOutOfRange, final int fadeInRate, final int fadeOutRate) {
		super(sound == null ? 0 : sound.getDuration());
		this.sound = sound;
		this.audioContext = audioContext;
		this.looping = looping;
		this.is3d = is3d;
		this.stopWhenOutOfRange = stopWhenOutOfRange;
		this.fadeInRate = fadeInRate;
		this.fadeOutRate = fadeOutRate;
	}

	/** The step the player sees, for a loaded game's sound that is made only after the load. */
	public void setPresentedTick(final IntSupplier presentedTick) {
		this.presentedTick = presentedTick;
	}

	CSoundParameters getParameters() {
		return this.parameters;
	}

	/** A voice made for a loaded game continues the sequence of files the sound had reached. */
	void restoreStarts(final int starts, final int variant) {
		this.starts = starts;
		this.variant = variant;
	}

	@Override
	public void setPosition(final float x, final float y, final float z) {
		this.parameters.positioned = true;
		this.parameters.x = x;
		this.parameters.y = y;
		this.parameters.z = z;
	}

	@Override
	public void attachToUnit(final RenderUnit unit) {
		this.parameters.attachedLocation = unit == null ? null : unit.location;
	}

	@Override
	public void setDialogueSpeakerNameKey(final String key) {
		this.parameters.dialogueSpeakerNameKey = key;
	}

	@Override
	public String getDialogueSpeakerNameKey() {
		return this.parameters.dialogueSpeakerNameKey;
	}

	@Override
	public void setDialogueTextKey(final String key) {
		this.parameters.dialogueTextKey = key;
	}

	@Override
	public String getDialogueTextKey() {
		return this.parameters.dialogueTextKey;
	}

	@Override
	protected boolean isLooping() {
		return this.looping;
	}

	/**
	 * A label with several files plays one of them each start, and scripts wait by that file's length, so the file is
	 * picked from the game step and the count of starts: the same on every computer, with or without sound.
	 */
	@Override
	protected void starting(final int gameTurnTick) {
		if ((this.sound == null) || (this.sound.getSoundCount() == 0)) {
			return;
		}
		this.variant = variant(gameTurnTick, this.starts++, this.sound.getSoundCount());
		setFileDuration(this.sound.getDuration(this.variant));
	}

	public static int variant(final int gameTurnTick, final int starts, final int count) {
		int hash = (gameTurnTick * 0x9E3779B1) + starts;
		hash ^= hash >>> 16;
		hash *= 0x85EBCA6B;
		hash ^= hash >>> 13;
		hash *= 0xC2B2AE35;
		hash ^= hash >>> 16;
		return Math.floorMod(hash, count);
	}

	@Override
	protected void play() {
		if (this.sound == null) {
			return;
		}
		this.playWhenMade = false;
		this.resumeWhenMade = false;
		// a loop gives back an id to be stopped by, so it is started once its sound is made, not made by the start
		if ((this.looping || this.sound.isLooping()) && !this.sound.isMade(this.variant)
				&& this.sound.makeLater(this.variant, this::playIfWanted)) {
			this.playWhenMade = true;
			return;
		}
		playNow(this.audioContext);
	}

	private void playIfWanted() {
		if (this.playWhenMade) {
			this.playWhenMade = false;
			playNow(this.audioContext);
		}
	}

	@Override
	protected void resume(final int gameTurnTick) {
		// the label may have fewer files here than where the game was saved
		if ((this.sound == null) || (this.variant >= this.sound.getSoundCount())) {
			return;
		}
		if (this.looping || this.sound.isLooping()) {
			play();
			return;
		}
		this.resumeTick = gameTurnTick;
		if (!this.sound.isMade(this.variant) && this.sound.makeLater(this.variant, this::resumeIfWanted)) {
			this.resumeWhenMade = true;
			return;
		}
		resumeNow(gameTurnTick);
	}

	private void resumeIfWanted() {
		if (this.resumeWhenMade) {
			this.resumeWhenMade = false;
			// The first frame of a loaded game may not be shown yet, and its step is then not known.
			final int tick = this.presentedTick == null ? this.resumeTick
					: Math.max(this.resumeTick, this.presentedTick.getAsInt());
			if (isPlaying(tick)) {
				resumeNow(tick);
			}
		}
	}

	private void resumeNow(final int gameTurnTick) {
		if (this.audioContext != null) {
			playNow(new ResumedContext(this.audioContext, gameTurnTick));
		}
	}

	/** Places a sound as its own context does, but starts it where it is at a step. */
	private final class ResumedContext extends AudioContext {
		private final AudioContext placing;
		private final int gameTurnTick;

		private ResumedContext(final AudioContext placing, final int gameTurnTick) {
			super(placing.listener, placing.destination);
			this.placing = placing;
			this.gameTurnTick = gameTurnTick;
		}

		@Override
		public AudioPanner createPanner(final boolean stopWhenOutOfRange) {
			return this.placing.createPanner(stopWhenOutOfRange);
		}

		@Override
		public AudioBufferSource createBufferSource() {
			return new ResumedSource(this.gameTurnTick);
		}
	}

	private void playNow(final AudioContext audio) {
		this.parameters.updatePositionFromUnit();
		final long id = this.sound.play(audio, this.parameters.x, this.parameters.y, this.parameters.z,
				this.variant, this.looping ? Boolean.TRUE : null);
		this.playedSound = id == -1 ? null : this.sound.getLastPlayedSound();
		this.playedId = id;
		this.playedHeard = this.playedSound != null;
	}

	@Override
	protected void silence() {
		this.playWhenMade = false;
		this.resumeWhenMade = false;
		if (this.playedHeard) {
			this.playedHeard = false;
			SoundLoops.stop(this.playedSound, this.playedId);
			this.playedSound = null;
		}
	}
}
