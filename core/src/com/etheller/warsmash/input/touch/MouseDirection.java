package com.etheller.warsmash.input.touch;

import java.util.Locale;

/**
 * How far the motion of a captured mouse is turned before it moves the pointer. The system turns it with the display,
 * but some devices leave it as on an upright screen, and nothing in the motion itself tells which of the two it is.
 */
public enum MouseDirection {
	/** As the system tells it. */
	AUTOMATIC(1, 0, "options_mouse_direction_auto"),
	TURNED_LEFT(0, 1, "options_mouse_direction_left"),
	TURNED_RIGHT(0, -1, "options_mouse_direction_right");

	/** The entry of the [Touch] settings. */
	public static final String KEY = "MouseDirection";
	/** The entries of the switches that turn a screen direction round, after the turning. */
	public static final String INVERT_X_KEY = "MouseInvertX";
	public static final String INVERT_Y_KEY = "MouseInvertY";
	/** A direction there used to be: it is both switches. */
	private static final String UPSIDE_DOWN = "UPSIDE_DOWN";

	/** The name of its text. */
	public final String label;
	private final int cos;
	private final int sin;

	MouseDirection(final int cos, final int sin, final String label) {
		this.cos = cos;
		this.sin = sin;
		this.label = label;
	}

	/** The way to the right on the screen, for a motion told in screen pixels with y downwards. */
	public float x(final float dx, final float dy) {
		return (this.cos * dx) + (this.sin * dy);
	}

	/** The way down on the screen. */
	public float y(final float dx, final float dy) {
		return (this.cos * dy) - (this.sin * dx);
	}

	/**
	 * @param saved     the switch's own entry, empty or null while it was never set
	 * @param direction the direction's entry
	 */
	public static boolean inverted(final String saved, final String direction) {
		if ((saved == null) || saved.trim().isEmpty()) {
			return (direction != null) && UPSIDE_DOWN.equalsIgnoreCase(direction.trim());
		}
		return "1".equals(saved.trim());
	}

	/** @return the direction the text names, automatic for a missing or unknown one */
	public static MouseDirection parse(final String value) {
		if (value != null) {
			final String name = value.trim().toUpperCase(Locale.ROOT);
			for (final MouseDirection direction : values()) {
				if (direction.name().equals(name)) {
					return direction;
				}
			}
		}
		return AUTOMATIC;
	}
}
