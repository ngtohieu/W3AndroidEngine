package com.etheller.warsmash.viewer5.handlers.w3x.save;

/** A ping on the minimap that has not ended yet. */
public final class SavedMinimapPing {
	public float x;
	public float y;
	public float secondsLeft;
	public int red;
	public int green;
	public int blue;
	/** The sequences of the ping's model it is shown with and ends with. */
	public int sequence;
	public int deathSequence;
}
