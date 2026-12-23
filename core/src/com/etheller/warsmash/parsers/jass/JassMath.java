package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.util.JassNumbers;

/**
 * The script functions Sin, Cos and SquareRoot. Sine and cosine come from a table of a quarter turn in fixed point,
 * with linear steps between its entries, and are cut toward zero: they never reach 1, and Sin(-x) is not always
 * exactly -Sin(x). Scripts and replays depend on the last bit.
 */
public final class JassMath {
	/** Steps of the fixed point angle in a radian, 2^20 of them in a whole turn. */
	private static final float ANGLE_STEPS_PER_RADIAN = 166886.046875f;
	private static final int QUARTER_TURN = 1 << 18;
	/** From here on a float is a multiple of a whole turn, and past 2^63 it does not fit the integer. */
	private static final double WHOLE_TURNS_ONLY = 0x1p43;
	/** Spreads the 8 bits between two entries over 32 bits. */
	private static final long FRACTION_SCALE = 0x01010101L;
	private static final double TABLE_SCALE = 0x1p31;
	private static final double SQUARE_ROOT_MINIMUM = 0.001;

	private JassMath() {
	}

	private static final class SineTable {
		static final int LAST = 1024;
		static final int[] VALUES = new int[LAST + 1];

		static {
			for (int i = 0; i < LAST; i++) {
				VALUES[i] = (int) Math.floor(StrictMath.sin((i * Math.PI) / (2 * LAST)) * TABLE_SCALE);
			}
			VALUES[LAST] = Integer.MAX_VALUE;
		}
	}

	/** @return the sine of entry * pi / 2048 (0 to 1024) in units of 2^-31 */
	static int tableSine(final int entry) {
		return SineTable.VALUES[entry];
	}

	public static double sin(final double radians) {
		return sineOfSteps(toAngleSteps(radians));
	}

	public static double cos(final double radians) {
		return sineOfSteps(toAngleSteps(radians) + QUARTER_TURN);
	}

	public static double squareRoot(final double value) {
		return value < SQUARE_ROOT_MINIMUM ? 0 : StrictMath.sqrt(value);
	}

	private static int toAngleSteps(final double radians) {
		final double steps = JassNumbers.multiply((float) radians, ANGLE_STEPS_PER_RADIAN);
		return Math.abs(steps) < WHOLE_TURNS_ONLY ? (int) (long) steps : 0;
	}

	private static double sineOfSteps(final int steps) {
		final long fraction = (steps & 0xFF) * FRACTION_SCALE;
		final int entry = (steps >> 8) & 0x3FF;
		final int[] table = SineTable.VALUES;
		long value;
		if ((steps & QUARTER_TURN) == 0) {
			final int start = table[entry];
			value = start + ((fraction * (table[entry + 1] - start)) >>> 32);
		}
		else {
			final int start = table[SineTable.LAST - entry];
			value = start - ((fraction * (start - table[SineTable.LAST - 1 - entry])) >>> 32);
		}
		if ((steps & (QUARTER_TURN << 1)) != 0) {
			value = -value;
		}
		return JassNumbers.chop(value / TABLE_SCALE);
	}
}
