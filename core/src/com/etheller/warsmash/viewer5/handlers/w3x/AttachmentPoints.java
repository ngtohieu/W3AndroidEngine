package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.mdx.Attachment;

/**
 * Which attachment point of a model an effect sits on. Art names the point it wants first and what would suit it better
 * after that: "chest,mount" is the chest of the mount, or the only chest of a unit that rides nothing.
 */
final class AttachmentPoints {
	private AttachmentPoints() {
	}

	/**
	 * @param names     what the effect asks for, the most important first
	 * @param everyName whether only a point with all of the names will do: art of several pieces has one for each point,
	 *                  and a model without that point goes without the piece
	 * @return the index of the point that has the first name and fits the others best (the shortest name of those that
	 *         fit as well), -1 when none does
	 */
	static int best(final List<Attachment> points, final List<String> names, final boolean everyName) {
		int best = -1;
		long bestFit = 0;
		final long wholeFit = (1L << names.size()) - 1;
		final long leastFit = everyName ? wholeFit : 1L << (names.size() - 1);
		for (int i = 0; i < points.size(); i++) {
			final String point = points.get(i).getName();
			final long fit = fit(point, names);
			if ((fit >= leastFit) && ((best == -1) || (fit > bestFit)
					|| ((fit == bestFit) && (point.length() < points.get(best).getName().length())))) {
				best = i;
				bestFit = fit;
			}
		}
		return best;
	}

	/** One bit for each name the point has, the highest for the first name. */
	private static long fit(final String point, final List<String> names) {
		long fit = 0;
		for (final String name : names) {
			fit = (fit << 1) | (hasWord(point, name) ? 1 : 0);
		}
		return fit;
	}

	/** Whether a word of the point's name begins with the name: "overhead" is no "head". */
	private static boolean hasWord(final String point, final String name) {
		int at = point.indexOf(name);
		while ((at > 0) && Character.isLetter(point.charAt(at - 1))) {
			at = point.indexOf(name, at + 1);
		}
		return at != -1;
	}
}
