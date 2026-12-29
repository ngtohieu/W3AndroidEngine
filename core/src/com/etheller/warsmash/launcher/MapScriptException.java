package com.etheller.warsmash.launcher;

import java.io.IOException;

/** A map is not started because its script does not compile. Logs have the message, the player {@link #shown}. */
public final class MapScriptException extends IOException {
	private static final long serialVersionUID = 1L;
	private final String scriptError;

	public MapScriptException(final Exception scriptError) {
		super("The map's script does not compile: " + scriptError.getMessage());
		this.scriptError = scriptError.getMessage();
	}

	/** The sentence in the launcher's language, with the script's error as the parser words it. */
	public String shown() {
		return shown(LauncherText::get);
	}

	/** @param words {@link LauncherText#get} for a launcher or {@link LauncherText#inGame} for the game's own menu */
	public String shown(final LauncherText.Source words) {
		return words.get("map_script_error", this.scriptError);
	}
}
