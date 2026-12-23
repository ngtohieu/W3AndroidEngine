package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import java.util.Arrays;

/**
 * The 0.03 s unit tick, counted like the game counts it: a float length added to the float time of the tick before,
 * each sum dropped to the float below it, so the ticks run a little ahead of whole multiples of 0.03 and the gap grows
 * through a span. A timer counted the same way meets them where the original game does.
 */
public final class CUnitClock {
	public static final float PERIOD = 0.03f;
	/** Beyond this the ticks are taken as whole multiples; no game lasts so long. */
	private static final double LAST_COUNTED_TIME = 4 * 3600;

	private static final int BLOCK = 4096;

	/** The first tick of each block of ticks counted so far. */
	private double[] starts = new double[16];
	private int startCount = 1;
	/** The ticks of the last even and the last odd block asked for, each with the first of the next block behind it. */
	private final double[][] ticks = new double[2][];
	private final int[] blocks = { -1, -1 };

	/** The index of the last tick at or before the given game time (tick 0 is the start of the game). */
	public int indexAt(final double time) {
		if (!(time < LAST_COUNTED_TIME)) {
			return (int) (time / PERIOD);
		}
		final int block = blockAt(time);
		return (block * BLOCK) + indexIn(ticksOf(block), time);
	}

	/** The time of the first tick after the given game time. */
	public double nextTickAfter(final double time) {
		if (!(time < LAST_COUNTED_TIME)) {
			return (Math.floor(time / PERIOD) + 1) * PERIOD;
		}
		final double[] near = ticksOf(blockAt(time));
		return near[indexIn(near, time) + 1];
	}

	/** The ticks lie nearly even, so the search starts at the place the time has in the block. */
	private static int indexIn(final double[] near, final double time) {
		final double place = ((time - near[0]) * BLOCK) / (near[BLOCK] - near[0]);
		int index = Math.max(0, Math.min(BLOCK - 1, (int) place));
		while ((index > 0) && (near[index] > time)) {
			index--;
		}
		while ((index < (BLOCK - 1)) && (near[index + 1] <= time)) {
			index++;
		}
		return index;
	}

	private int blockAt(final double time) {
		while (this.starts[this.startCount - 1] <= time) {
			ticksOf(this.startCount - 1);
		}
		int block = Math.max(this.startCount - 2, 0);
		while ((block > 0) && (this.starts[block] > time)) {
			block--;
		}
		return block;
	}

	private double[] ticksOf(final int block) {
		final int slot = block & 1;
		if (this.ticks[slot] == null) {
			this.ticks[slot] = new double[BLOCK + 1];
		}
		final double[] near = this.ticks[slot];
		if (this.blocks[slot] != block) {
			near[0] = this.starts[block];
			for (int i = 1; i <= BLOCK; i++) {
				near[i] = CTimer.timeAfter(near[i - 1], PERIOD);
			}
			this.blocks[slot] = block;
			if ((block + 1) == this.startCount) {
				if (this.startCount == this.starts.length) {
					this.starts = Arrays.copyOf(this.starts, this.startCount * 2);
				}
				this.starts[this.startCount++] = near[BLOCK];
			}
		}
		return near;
	}
}
