package com.etheller.warsmash.viewer5.handlers.w3x.save;

/** A text on the screen with the milliseconds it stays, or one about to come up. */
public final class SavedMessage {
	/** The rest time of a text that stays until a script clears it. */
	public static final long STAYS = Long.MAX_VALUE;

	public String text;
	/** RGBA. */
	public int color;
	public boolean chat;
	/** Until it starts to fade, below 0 for one that is fading; until it comes up for one that is not shown yet. */
	public long restMillis;
	/** The interface sound that comes with it, or null. */
	public String soundField;
}
