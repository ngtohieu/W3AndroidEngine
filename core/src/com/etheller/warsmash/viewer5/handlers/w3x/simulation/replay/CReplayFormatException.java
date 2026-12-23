package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

/** A replay written in a format this engine does not know, that is by another version of it; the file may be whole. */
public class CReplayFormatException extends CReplayException {
	private static final long serialVersionUID = 1L;

	CReplayFormatException(final int formatVersion) {
		super("replay format " + formatVersion + ", this engine plays format " + CReplay.FORMAT_VERSION);
	}
}
