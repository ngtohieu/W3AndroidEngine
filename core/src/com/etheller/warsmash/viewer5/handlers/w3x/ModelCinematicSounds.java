package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.viewer5.AudioContext;

/**
 * The sound track of a model cinematic. The model holds none: UI\MiscData.txt names them in a section called after the
 * model file with "Sounds" added, one label of AnimSounds.slk per shot ("Scene1", "Scene2", ...), and a label's sound
 * runs on over the shots that follow.
 */
final class ModelCinematicSounds {
	private final DataSource dataSource;
	private final DataTable miscData;
	private final DataTable animSounds;
	private final AudioContext audioContext;
	private final String modelPath;
	private final Array<UnitSound> playing = new Array<>();

	ModelCinematicSounds(final DataSource dataSource, final DataTable miscData, final DataTable animSounds,
			final AudioContext audioContext, final String modelPath) {
		this.dataSource = dataSource;
		this.miscData = miscData;
		this.animSounds = animSounds;
		this.audioContext = audioContext;
		this.modelPath = modelPath;
	}

	/** @return the sound label of the shot, counted from 0, or null when the shot starts none */
	static String label(final DataTable miscData, final String modelPath, final int shot) {
		final String file = modelPath.substring(Math.max(modelPath.lastIndexOf('\\'), modelPath.lastIndexOf('/')) + 1);
		final int extension = file.lastIndexOf('.');
		final Element section = miscData.get((extension < 0 ? file : file.substring(0, extension)) + "Sounds");
		if (section == null) {
			return null;
		}
		final String label = section.getField("Scene" + (shot + 1));
		return label.isEmpty() ? null : label;
	}

	void shotStarted(final int shot) {
		if ((this.miscData == null) || (this.animSounds == null) || (this.audioContext == null)) {
			return;
		}
		final String label = label(this.miscData, this.modelPath, shot);
		if (label == null) {
			return;
		}
		// Its own sound, so that stopping it leaves whatever else plays the label alone.
		final UnitSound sound = UnitSound.create(this.dataSource, this.animSounds, label, "");
		this.playing.add(sound);
		sound.play(this.audioContext, 0, 0, 0);
	}

	void stop() {
		for (final UnitSound sound : this.playing) {
			sound.cancelWaitingPlays();
			sound.stop();
		}
		this.playing.clear();
	}
}
