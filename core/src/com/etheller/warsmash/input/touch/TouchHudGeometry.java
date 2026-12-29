package com.etheller.warsmash.input.touch;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.MultiSelectionIcon;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;

/**
 * The usual place of each touch button in the units of the interface's 4:3 design (0.8 across, 0.6 high, y up), for a
 * visible screen that may be wider than the design and, with a larger interface, shows less of its height.
 */
public final class TouchHudGeometry {
	public static final float DESIGN_WIDTH = 0.8f;
	public static final float DESIGN_HEIGHT = 0.6f;
	public static final int HERO_BAR_SIZE = 7;
	public static final float HERO_BAR_LEFT = 0.004f;
	public static final float HERO_BAR_TOP = 0.034f;
	public static final float HERO_BUTTON_SIZE = 0.038f;
	public static final float HERO_BUTTON_STEP = 0.056f;
	/** How far the health and mana bars of a hero button reach below it, as a part of its size. */
	public static final float HERO_BARS_DEPTH = 2
			* (MultiSelectionIcon.HP_BAR_HEIGHT_RATIO + MultiSelectionIcon.HP_BAR_SPACING_RATIO);
	public static final float IDLE_WORKER_BOTTOM = 0.17f;
	public static final int GROUP_SLOTS = 10;
	public static final float GROUP_COLUMN_BOTTOM = 0.175f;
	public static final float GROUP_COLUMN_TOP = 0.555f;
	public static final float GROUP_GAP = 0.004f;
	/** The group buttons are this much larger than the size at which a full column of them fills the free height. */
	public static final float GROUP_SIZE_FACTOR = 1.2f;
	/** The hero stick is at least this far from the left edge of the visible screen, and its bottom is this high. */
	public static final float STICK_LEFT = 0.05f;
	public static final float STICK_BOTTOM = 0.215f;
	public static final float SHIFT_WIDTH = 0.0935f;
	/** How far the Hero Arena block of round buttons usually stands from the right edge and from the bottom. */
	public static final float ABILITIES_RIGHT = 0.03f;
	public static final float ABILITIES_BOTTOM = 0.02f;
	public static final float SHIFT_HEIGHT = HERO_BUTTON_SIZE;
	/** How many numbers {@link #visible} gives. */
	public static final int VISIBLE_SIZE = 9;
	/** What hangs from the sides of the screen comes no nearer to its top and bottom than this share of its height. */
	public static final float SIDE_CLEAR = ABILITIES_BOTTOM / DESIGN_HEIGHT;
	/** The share of the height that the frame along the top of the interface takes before anything to read or press. */
	private static final float RIM = 0.02f;

	private TouchHudGeometry() {
	}

	/**
	 * The part of the design space a screen of this shape shows with the interface at this size, as the game's
	 * viewport shows it: the interface is laid out in 4:3 and never drawn wider than the screen.
	 *
	 * @param aspect the screen's width over its height
	 * @param out left and right edge of the visible screen and the top the interface hangs from, then the bottom and the
	 *            top of the free band, then the bottom and the top edge of the visible screen: one narrower than 4:3
	 *            shows some more under and over the design; then the left and right between which the buttons stand,
	 *            clear of the cut-outs and the corners
	 */
	public static void visible(final float aspect, final float requestedScale, final boolean packageInterface,
			final float[] out) {
		final float fits = fittingScale(aspect);
		final float scale = fits < 1 ? fits : shownScale(aspect, requestedScale);
		final float minWidth = DESIGN_WIDTH / scale;
		final float minHeight = DESIGN_HEIGHT / scale;
		final float height = aspect >= (minWidth / minHeight) ? minHeight : minWidth / aspect;
		final float width = height * aspect;
		out[0] = (DESIGN_WIDTH - width) / 2;
		out[1] = (DESIGN_WIDTH + width) / 2;
		out[2] = Math.min(DESIGN_HEIGHT, height);
		out[3] = freeBottom(packageInterface);
		out[4] = freeTop(out[2], packageInterface);
		out[5] = (out[2] - height) / 2;
		out[6] = (out[2] + height) / 2;
		final float side = ScreenEdges.current().side(aspect, SIDE_CLEAR) * height;
		out[7] = out[0] + side;
		out[8] = out[1] - side;
	}

	/** The interface size a screen of this shape shows when this one is chosen: never wider than the screen. */
	static float shownScale(final float aspect, final float requestedScale) {
		return Math.max(1, Math.min(requestedScale, fittingScale(aspect)));
	}

	/**
	 * The interface size at which the 4:3 design is as wide as the screen, or as the cut-outs and the corners leave
	 * room for: below 1 only where they do not even leave it its usual size. A camera that reaches no further in than
	 * the frame along the top of the interface hides nothing and costs no size.
	 */
	public static float fittingScale(final float aspect) {
		final float wideness = Math.max(1, aspect / (DESIGN_WIDTH / DESIGN_HEIGHT));
		return wideness * ScreenEdges.current().clearSize(aspect, aspect, aspect * (DESIGN_HEIGHT / DESIGN_WIDTH),
				RIM);
	}

	/**
	 * The largest interface size worth offering on a screen of this shape, in percent: the first step at which the 4:3
	 * design is as wide as the screen, since every further one looks the same.
	 *
	 * @param aspect the screen's width over its height
	 */
	public static int largestPercent(final float aspect) {
		final float fits = fittingPercent(aspect);
		final int steps = (int) Math.ceil(((fits - TouchSettings.MIN_HUD_PERCENT) / TouchSettings.HUD_STEP_PERCENT) - 0.01f);
		return Math.max(TouchSettings.MIN_HUD_PERCENT, Math.min(Math.round(TouchSettings.MAX_HUD_SCALE * 100),
				TouchSettings.MIN_HUD_PERCENT + (steps * TouchSettings.HUD_STEP_PERCENT)));
	}

	/** Whether the screen's shape ends the choice of sizes before the largest one there is, which the options explain. */
	public static boolean endsEarly(final float aspect) {
		return largestPercent(aspect) < Math.round(TouchSettings.MAX_HUD_SCALE * 100);
	}

	private static float fittingPercent(final float aspect) {
		return fittingScale(aspect) * 100;
	}

	/** The size a screen of this shape really shows when this one is chosen, in percent. */
	public static int shownPercent(final float aspect, final int percent) {
		return Math.max(TouchSettings.MIN_HUD_PERCENT, Math.min(percent, Math.round(fittingPercent(aspect))));
	}

	/**
	 * The size to keep when the slider is let go: a stored one that is larger than this screen can show stays when the
	 * slider still stands at its end, as another screen may show it.
	 */
	public static int keptPercent(final float aspect, final int stored, final int picked) {
		return (picked >= largestPercent(aspect)) && (stored > picked) ? stored : picked;
	}

	/** The top of the console, which the buttons stay above: the classic one is 0.21 of the interface's height. */
	public static float freeBottom(final boolean packageInterface) {
		return (packageInterface ? 0.21333f : 0.21f) * DESIGN_HEIGHT;
	}

	/** The bottom of the top bar, which the buttons stay under; the packages' interface has none. */
	public static float freeTop(final float screenTop, final boolean packageInterface) {
		return screenTop - (packageInterface ? 0 : 0.025f * DESIGN_HEIGHT);
	}

	/** The top of the group column: below the resource bar, which a larger interface brings down with the screen's top. */
	public static float groupColumnTop(final float screenTop) {
		return Math.min(GROUP_COLUMN_TOP, screenTop - (DESIGN_HEIGHT - GROUP_COLUMN_TOP));
	}

	/**
	 * The column of group buttons when it stands on the console and grows upward: the buttons have the size of the
	 * usual column's, and the column is as tall as the room under {@code top} leaves, so that it shrinks its buttons
	 * only when the groups no longer fit.
	 *
	 * @param bottom where the column starts, the top of the console
	 * @param top the highest y the column may reach
	 * @param usualTop the highest y it reaches when nothing is in its way
	 * @param out x, y, width and height
	 */
	public static void groupsFromBottom(final float screenRight, final float bottom, final float top,
			final float usualTop, final float[] out) {
		final float size = groupFullSize(usualTop - bottom) * GROUP_SIZE_FACTOR;
		final float span = Math.max(size, top - bottom);
		out[0] = screenRight - GROUP_GAP - size;
		out[1] = bottom;
		out[2] = size;
		out[3] = span;
	}

	/**
	 * How much smaller the hero buttons are drawn so that this many of them fit one under the other; 1 while they do.
	 *
	 * @param room the height from the top of the first button down to what the last one has to stay above
	 */
	public static float heroFit(final float room, final int buttons) {
		final float needs = ((buttons - 1) * HERO_BUTTON_STEP) + (HERO_BUTTON_SIZE * (1 + HERO_BARS_DEPTH));
		return (buttons <= 0) || (room <= 0) ? 1 : Math.min(1, room / needs);
	}

	/** The size of a group button when all the rows of a column of this height are used, which is the smallest it takes. */
	public static float groupFullSize(final float span) {
		return (span - (GROUP_GAP * GROUP_SLOTS)) / (GROUP_SLOTS + 1);
	}

	/**
	 * The size of the group buttons when {@code rows} of them stand in a column: the full size while they fit, else as
	 * large as lets them fit, never below the size of a full column.
	 *
	 * @param size the size of one button when the column is not crowded
	 * @param span the height of the column
	 * @param gap the space between two buttons
	 */
	public static float groupRowSize(final float size, final float span, final float gap, final int rows) {
		final float fits = (span - (gap * (rows - 1))) / rows;
		return Math.max(size / GROUP_SIZE_FACTOR, Math.min(size, fits));
	}

	/**
	 * @param out x, y, width and height of the element's usual rectangle
	 */
	public static void usual(final Element element, final float screenLeft, final float screenRight,
			final float screenTop, final float[] out) {
		switch (element) {
		case GROUPS: {
			final float span = groupColumnTop(screenTop) - GROUP_COLUMN_BOTTOM;
			final float size = groupFullSize(span) * GROUP_SIZE_FACTOR;
			out[0] = screenRight - GROUP_GAP - size;
			out[1] = GROUP_COLUMN_BOTTOM;
			out[2] = size;
			out[3] = span;
			break;
		}
		case STICK: {
			// The platform knows the stick's size, which follows the screen's pixels; the editor replaces this one.
			final float size = 0.12f;
			out[0] = screenLeft + STICK_LEFT;
			out[1] = STICK_BOTTOM;
			out[2] = size;
			out[3] = size;
			break;
		}
		case ABILITIES: {
			// The platform knows the block's size, which follows the screen's pixels; the editor replaces this one.
			final float size = 0.2f;
			out[0] = screenRight - ABILITIES_RIGHT - size;
			out[1] = ABILITIES_BOTTOM;
			out[2] = size;
			out[3] = size;
			break;
		}
		case SHIFT:
			out[0] = screenLeft + HERO_BAR_LEFT + HERO_BUTTON_SIZE + GROUP_GAP;
			out[1] = IDLE_WORKER_BOTTOM + ((HERO_BUTTON_SIZE - SHIFT_HEIGHT) / 2);
			out[2] = SHIFT_WIDTH;
			out[3] = SHIFT_HEIGHT;
			break;
		case IDLE:
			out[0] = screenLeft + HERO_BAR_LEFT;
			out[1] = IDLE_WORKER_BOTTOM;
			out[2] = HERO_BUTTON_SIZE;
			out[3] = HERO_BUTTON_SIZE;
			break;
		case HEROES:
		default: {
			final float height = ((HERO_BAR_SIZE - 1) * HERO_BUTTON_STEP) + HERO_BUTTON_SIZE;
			out[0] = screenLeft + HERO_BAR_LEFT;
			out[1] = screenTop - HERO_BAR_TOP - height;
			out[2] = HERO_BUTTON_SIZE;
			out[3] = height;
			break;
		}
		}
	}
}
