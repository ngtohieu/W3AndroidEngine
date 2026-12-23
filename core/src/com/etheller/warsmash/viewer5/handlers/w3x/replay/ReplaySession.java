package com.etheller.warsmash.viewer5.handlers.w3x.replay;

/** The recording or the playback of a game's replay, ended with the game. */
public interface ReplaySession {
	/**
	 * A value a script reads that only this player's program has, such as the camera: a recording keeps it, a
	 * playback gives the recorded one.
	 */
	float localValue(float value);

	/** As {@link #localValue}, a whole number or a flag, such as whether a key is held. */
	int localInt(int value);

	/** As {@link #localValue}, a text, such as what the player typed. */
	String localText(String text);

	/** As {@link #localValue}, the bytes of a file of the player's, null for no file. */
	byte[] localFile(byte[] bytes);

	/** The game ended at its current step (EndGame, a quit); it makes no more steps. */
	void gameEnded();

	void close();
}
