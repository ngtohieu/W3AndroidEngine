package com.etheller.warsmash.viewer5.gl;

/**
 * The most of something that was in use in any frame of the last while. Memory that grows with what is drawn is let go
 * of again when that has been far less for long: one great battle would otherwise keep its memory to the end of the game.
 */
final class RecentPeak {
	/** Half a minute at 60 frames a second; a peak counts for two to three of these. */
	static final int FRAMES = 1800;
	/** So many times as much as was in use has to be held before any of it is let go. */
	private static final int FAR_BELOW = 4;

	private int frames;
	private int peak;
	private int peakBefore;

	/**
	 * Notes a frame.
	 *
	 * @param used what the frame used
	 * @param held what there is room for
	 * @return the room to keep from now on, twice the peak, or -1 to leave it as it is
	 */
	int frame(final int used, final int held) {
		this.peak = Math.max(this.peak, used);
		if (++this.frames < FRAMES) {
			return -1;
		}
		final int recent = Math.max(this.peak, this.peakBefore);
		this.frames = 0;
		this.peakBefore = this.peak;
		this.peak = 0;
		return recent < (held / FAR_BELOW) ? recent * 2 : -1;
	}
}
