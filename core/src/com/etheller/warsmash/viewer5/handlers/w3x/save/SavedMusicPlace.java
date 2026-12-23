package com.etheller.warsmash.viewer5.handlers.w3x.save;

/** The track a music player has come to and how far, for a loaded game to go on from. */
public final class SavedMusicPlace {
	/** The files of the list that plays, with semicolons between them. */
	public final String tracks;
	public final boolean random;
	public final int index;
	public final int positionMSecs;
	public final boolean stopped;

	public SavedMusicPlace(final String tracks, final boolean random, final int index, final int positionMSecs,
			final boolean stopped) {
		this.tracks = tracks;
		this.random = random;
		this.index = index;
		this.positionMSecs = positionMSecs;
		this.stopped = stopped;
	}
}
