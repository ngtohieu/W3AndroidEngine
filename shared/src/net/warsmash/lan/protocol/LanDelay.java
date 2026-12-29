package net.warsmash.lan.protocol;

/** The delay of a player's link to the host as players see it: milliseconds, 0 while it is not known, and a mark of three steps. */
public final class LanDelay {
	/** The steps of the mark, which is as many bars; 0 is no mark. */
	public static final int UNKNOWN = 0;
	public static final int POOR = 1;
	public static final int FAIR = 2;
	public static final int GOOD = 3;
	private static final int GOOD_MS = 80;
	private static final int FAIR_MS = 200;
	/** A smaller change than this says nothing about the link and is not sent. */
	private static final int CHANGE_MS = 10;

	private LanDelay() {
	}

	public static int step(final int ms) {
		return ms <= 0 ? UNKNOWN : ms <= GOOD_MS ? GOOD : ms <= FAIR_MS ? FAIR : POOR;
	}

	/** What the lobby carries for a measured round trip, -1 when none is measured: a link of less than 1 ms has 1. */
	public static int told(final int rttMs) {
		return rttMs < 0 ? 0 : Math.max(1, Math.min(65535, rttMs));
	}

	/** Whether the players who were told {@code before} are to be told {@code now}. */
	public static boolean changed(final int before, final int now) {
		if (before == now) {
			return false;
		}
		return (before == 0) || (now == 0) || (Math.abs(now - before) >= Math.max(CHANGE_MS, before / 5));
	}
}
