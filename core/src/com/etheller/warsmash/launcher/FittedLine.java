package com.etheller.warsmash.launcher;

/**
 * How a label of the launcher's own words is set in the room its place has, which was measured for English: at its own
 * size when it fits, else a little smaller, else on two lines, and only then cut.
 */
public final class FittedLine {
	/** As small as the Android launcher lets its buttons' labels get. */
	private static final float LEAST = 0.6f;
	/** A line that would get smaller than this goes on two lines where they have room. */
	private static final float LEAST_BEFORE_WRAP = 0.8f;
	private static final float WRAPPED = 0.72f;
	private static final float STEP = 0.98f;
	public static final String ELLIPSIS = "...";

	public final float size;
	public final boolean wrapped;

	private FittedLine(final float size, final boolean wrapped) {
		this.size = size;
		this.wrapped = wrapped;
	}

	/** One line, as a button's label: it is still too wide at the size given only when it has to be cut. */
	public static FittedLine line(final QuestionLayout.Measure measure, final String text, final float w,
			final float size) {
		return new FittedLine(size(measure, text, w, size, LEAST), false);
	}

	/**
	 * The size at which a line fits a width, but no smaller than the given part of its size. The letters are drawn for
	 * whole pixels, so that a size smaller by the share that is missing can still be a little too wide.
	 */
	public static float size(final QuestionLayout.Measure measure, final String text, final float w, final float size,
			final float least) {
		final float smallest = size * least;
		float fitted = size;
		if (w > 0) {
			for (float wide = measure.width(text, size); (wide > w) && (fitted > smallest); wide = measure.width(text,
					fitted)) {
				fitted = Math.max(smallest, Math.min((fitted * w) / wide, fitted * STEP));
			}
		}
		return fitted;
	}

	/**
	 * One line that gets smaller down to the given part of its size and goes on two lines only where it would be cut
	 * then, when its words fit the width and the lines the height.
	 */
	public static FittedLine lineOrTwo(final QuestionLayout.Measure measure, final String text, final float w,
			final float h, final float size, final float least) {
		final float one = size(measure, text, w, size, least);
		if (measure.width(text, one) <= w) {
			return new FittedLine(one, false);
		}
		for (float small = size * Math.max(WRAPPED, least); small >= (size * least); small *= 0.95f) {
			boolean words = true;
			for (final String word : text.split(" ")) {
				words &= measure.width(word, small) <= w;
			}
			if (words && (measure.height(text, w, small) <= h)) {
				return new FittedLine(small, true);
			}
		}
		return new FittedLine(one, false);
	}

	/**
	 * How many letters of a name fit a width at its full size with an ellipsis behind them and, last, the words that
	 * must stay readable; all of them when the name fits as it is.
	 */
	public static int kept(final QuestionLayout.Measure measure, final String name, final String ending, final float w,
			final float size) {
		if (measure.width(name + ending, size) <= w) {
			return name.length();
		}
		int kept = 0;
		for (int next = 0; next < name.length();) {
			next += Character.charCount(name.codePointAt(next));
			if (measure.width(name.substring(0, next).trim() + ELLIPSIS + ending, size) > w) {
				break;
			}
			kept = next;
		}
		while ((kept > 0) && (name.charAt(kept - 1) == ' ')) {
			kept--;
		}
		return kept;
	}

	/**
	 * The room of the words that end a line and must stay readable (why a map cannot be played, a version): what they need,
	 * but no more than half of the line. The name before them is cut first.
	 */
	public static float ending(final float need, final float room) {
		return Math.min(need, room / 2);
	}

	/**
	 * The widths of the tabs of a row: all alike while every label fits, else a long label's tab takes the room the short
	 * ones have to spare.
	 *
	 * @param needs what each tab needs for its label at the full size
	 * @param total the room of the tabs together
	 */
	public static float[] tabs(final float[] needs, final float total) {
		final float alike = total / needs.length;
		float sum = 0;
		float widest = 0;
		for (final float need : needs) {
			sum += need;
			widest = Math.max(widest, need);
		}
		final float[] widths = new float[needs.length];
		for (int i = 0; i < widths.length; i++) {
			widths[i] = widest <= alike ? alike
					: sum >= total ? (total * needs[i]) / sum : needs[i] + ((total - sum) / widths.length);
		}
		return widths;
	}

	/** One line or two in a place of the height. */
	public static FittedLine lines(final QuestionLayout.Measure measure, final String text, final float w,
			final float h, final float size) {
		final FittedLine line = line(measure, text, w, size);
		if (line.size < (size * LEAST_BEFORE_WRAP)) {
			for (float small = size * WRAPPED; small >= (size * LEAST); small *= 0.9f) {
				if (measure.height(text, w, small) <= h) {
					return new FittedLine(small, true);
				}
			}
		}
		return line;
	}
}
