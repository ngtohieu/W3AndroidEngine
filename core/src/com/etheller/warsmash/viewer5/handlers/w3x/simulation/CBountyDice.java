package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Random;

/**
 * The dice of a bounty. A map can ask for billions of them; those whose result does not depend on the draws are worked
 * out at once, with the result and the state of the random stream that throwing them one by one would leave.
 */
final class CBountyDice {
	/** Below this many throwing them is quicker than working out where the stream would be. */
	private static final int MANY = 100000;
	// The generator java.util.Random is specified to be.
	private static final long MULTIPLIER = 0x5DEECE66DL;
	private static final long INCREMENT = 0xBL;
	private static final long STATE_MASK = (1L << 48) - 1;

	private CBountyDice() {
	}

	static int roll(final Random random, final int base, final int dice, final int sides) {
		if (dice <= 0) {
			return base;
		}
		if (sides <= 0) {
			return base + dice;
		}
		if ((sides == 1) && (dice > MANY)) {
			skipDraws(random, dice);
			return base + dice;
		}
		int sum = base;
		for (int i = 0; i < dice; i++) {
			sum += random.nextInt(sides) + 1;
		}
		return sum;
	}

	/** Leaves the stream as after that many draws of 32 bits or fewer. */
	static void skipDraws(final Random random, final int count) {
		// The step taken count times is again a multiplication and an addition, put together from its doublings.
		long multiplier = 1;
		long increment = 0;
		long doubledMultiplier = MULTIPLIER;
		long doubledIncrement = INCREMENT;
		for (int left = count - 1; left > 0; left >>>= 1) {
			if ((left & 1) != 0) {
				multiplier = (multiplier * doubledMultiplier) & STATE_MASK;
				increment = ((increment * doubledMultiplier) + doubledIncrement) & STATE_MASK;
			}
			doubledIncrement = ((doubledMultiplier + 1) * doubledIncrement) & STATE_MASK;
			doubledMultiplier = (doubledMultiplier * doubledMultiplier) & STATE_MASK;
		}
		final long state = ((stateAfterOneDraw(random) * multiplier) + increment) & STATE_MASK;
		random.setSeed(state ^ MULTIPLIER);
	}

	/** Random keeps its state private, but a draw is its upper 32 bits: the draws that follow tell the lower 16. */
	private static long stateAfterOneDraw(final Random random) {
		final Random copy = copy(random);
		final long upper = (copy.nextInt() & 0xFFFFFFFFL) << 16;
		final int second = copy.nextInt();
		final int third = copy.nextInt();
		for (long lower = 0; lower < (1 << 16); lower++) {
			final long next = step(upper | lower);
			if (((int) (next >>> 16) == second) && ((int) (step(next) >>> 16) == third)) {
				return upper | lower;
			}
		}
		throw new IllegalStateException("The random stream is not java.util.Random's");
	}

	private static long step(final long state) {
		return ((state * MULTIPLIER) + INCREMENT) & STATE_MASK;
	}

	private static Random copy(final Random random) {
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
			try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
				out.writeObject(random);
			}
			try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
				return (Random) in.readObject();
			}
		}
		catch (final IOException | ClassNotFoundException e) {
			throw new IllegalStateException(e);
		}
	}
}
