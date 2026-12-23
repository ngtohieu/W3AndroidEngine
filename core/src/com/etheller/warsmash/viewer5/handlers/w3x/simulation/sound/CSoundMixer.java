package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import java.util.ArrayDeque;
import java.util.Deque;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundVolumeGroup;

/**
 * VolumeGroupSetVolume scales: every sound channel of the game belongs to one volume group. Each game has its own
 * scales; what the sound device plays is scaled by the game on screen, and by none outside of a game.
 */
public final class CSoundMixer {
	private static final int MAX_TRACKED_LOOPS = 512;
	private static CSoundMixer audible = new CSoundMixer();
	private static float soundOption = 1f;
	private static float musicOption = 1f;
	private static float ambientOption = 1f;
	private static float movementOption = 1f;
	private static float unitOption = 1f;

	private final float[] groupScales = new float[CSoundVolumeGroup.VALUES.length];
	private final Deque<PlayingLoop> playingLoops = new ArrayDeque<>();
	private Runnable musicScaleListener;
	private String environment = "";
	private boolean cinematicAudio;

	public CSoundMixer() {
		reset();
	}

	/** The mixer of the game the sound device plays. */
	public static CSoundMixer audible() {
		return audible;
	}

	/** The sounds and music played from now on are scaled by this game's groups. */
	public void makeAudible() {
		audible = this;
	}

	/** The game is over: its loops are no longer followed, and the device plays unscaled if this game had it. */
	public void release() {
		this.playingLoops.clear();
		this.musicScaleListener = null;
		if (audible == this) {
			audible = new CSoundMixer();
		}
	}

	public void reset() {
		for (int i = 0; i < this.groupScales.length; i++) {
			this.groupScales[i] = 1f;
		}
		rescaleLoops();
		notifyMusic();
	}

	public void setGroupScale(final CSoundVolumeGroup group, final float scale) {
		this.groupScales[group.ordinal()] = Math.max(0f, Math.min(1f, scale));
		rescaleLoops();
		if (group == CSoundVolumeGroup.MUSIC) {
			notifyMusic();
		}
	}

	public float getGroupScale(final CSoundVolumeGroup group) {
		return this.groupScales[group.ordinal()];
	}

	/**
	 * NewSoundEnvironment: the audio back ends (OpenAL through libGDX) expose no reverb to apply it to, so only the
	 * name is kept.
	 */
	public void setEnvironment(final String environment) {
		this.environment = environment == null ? "" : environment;
	}

	public String getEnvironment() {
		return this.environment;
	}

	/** SetCinematicAudio: the cinematic mix is made by the volume groups the script sets, so only the switch is kept. */
	public void setCinematicAudio(final boolean cinematicAudio) {
		this.cinematicAudio = cinematicAudio;
	}

	public boolean isCinematicAudio() {
		return this.cinematicAudio;
	}

	public void setMusicScaleListener(final Runnable listener) {
		this.musicScaleListener = listener;
	}

	private void notifyMusic() {
		if (this.musicScaleListener != null) {
			this.musicScaleListener.run();
		}
	}

	public float channelScale(final int channel) {
		final CSoundVolumeGroup group = groupOfChannel(channel);
		if (group == null) {
			return soundOption;
		}
		return this.groupScales[group.ordinal()] * optionScale(group);
	}

	public float musicScale() {
		return this.groupScales[CSoundVolumeGroup.MUSIC.ordinal()] * musicOption;
	}

	/** The player's own settings; scripts change only the group scales, so VolumeGroupReset leaves these alone. */
	public static void setOptionScales(final float sound, final float music, final float ambient, final float movement,
			final float unit) {
		soundOption = sound;
		musicOption = music;
		ambientOption = ambient;
		movementOption = movement;
		unitOption = unit;
		audible.rescaleLoops();
	}

	private void rescaleLoops() {
		for (final PlayingLoop loop : this.playingLoops) {
			loop.sound.setVolume(loop.id, loop.volume * channelScale(loop.channel));
		}
	}

	public static float getMusicOptionScale() {
		return musicOption;
	}

	/**
	 * A one shot sound keeps the volume it started with, but a loop has to follow a change of the settings and
	 * of the groups. It is followed until it is reported stopped.
	 */
	public void loopStarted(final Sound sound, final long id, final float volume, final int channel) {
		if (this.playingLoops.size() >= MAX_TRACKED_LOOPS) {
			this.playingLoops.removeFirst();
		}
		this.playingLoops.addLast(new PlayingLoop(sound, id, volume, channel));
	}

	public void loopStopped(final Sound sound, final long id) {
		this.playingLoops.removeIf(loop -> (loop.id == id) && (loop.sound == sound));
	}

	public void loopsStopped(final Sound sound) {
		this.playingLoops.removeIf(loop -> loop.sound == sound);
	}

	/** The game's looping sounds (ambience, movement) end, as when its screen is replaced by a movie. */
	public void stopLoops() {
		for (final PlayingLoop loop : this.playingLoops) {
			loop.sound.stop(loop.id);
		}
		this.playingLoops.clear();
	}

	private static float optionScale(final CSoundVolumeGroup group) {
		switch (group) {
		case MUSIC:
			return musicOption;
		case AMBIENTSOUNDS:
			return soundOption * ambientOption;
		case UNITMOVEMENT:
			return soundOption * movementOption;
		case UNITSOUNDS:
			return soundOption * unitOption;
		default:
			return soundOption;
		}
	}

	private static final class PlayingLoop {
		private final Sound sound;
		private final long id;
		private final float volume;
		private final int channel;

		private PlayingLoop(final Sound sound, final long id, final float volume, final int channel) {
			this.sound = sound;
			this.id = id;
			this.volume = volume;
			this.channel = channel;
		}
	}

	// Channels of the sound data: 0 general, 1 unit selection, 2 unit acknowledgement, 3 unit movement, 4 unit ready,
	// 5 combat, 6 error, 7 music, 8 interface, 9 looping movement, 10 looping ambient, 11 animations, 12 constructions,
	// 13 birth, 14 fire.
	// Channel 0 carries the dialogue (DialogSounds has no channel) and belongs to no group: the speech and cinematic
	// presets lower every other group so that it stays audible. Channel 3 holds the units' "Yes" responses
	// (UnitAckSounds), not footsteps; the editor names the SPELLS group "Animation and Spell Sounds".
	private static CSoundVolumeGroup groupOfChannel(final int channel) {
		switch (channel) {
		case 0:
			return null;
		case 1:
		case 2:
		case 3:
		case 4:
			return CSoundVolumeGroup.UNITSOUNDS;
		case 9:
			return CSoundVolumeGroup.UNITMOVEMENT;
		case 5:
			return CSoundVolumeGroup.COMBAT;
		case 6:
		case 8:
			return CSoundVolumeGroup.UI;
		case 7:
			return CSoundVolumeGroup.MUSIC;
		case 14:
			return CSoundVolumeGroup.FIRE;
		case 10:
			return CSoundVolumeGroup.AMBIENTSOUNDS;
		default:
			return CSoundVolumeGroup.SPELLS;
		}
	}
}
