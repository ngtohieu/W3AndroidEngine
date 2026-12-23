package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommandCardSlotTest {
	/** Places a button for each pair of a column and a row; the pairs of the places they get. */
	private static int[] place(final int... wanted) {
		final boolean[] occupied = new boolean[CommandCardModel.SLOTS];
		final int[] places = new int[wanted.length];
		for (int i = 0; i < wanted.length; i += 2) {
			final int slot = CommandCardModelBuilder.freeSlot(occupied, wanted[i], wanted[i + 1]);
			occupied[slot] = true;
			places[i] = slot % CommandCardModel.COLUMNS;
			places[i + 1] = slot / CommandCardModel.COLUMNS;
		}
		return places;
	}

	@Test
	void theLaterButtonMovesRight() {
		assertArrayEquals(new int[] { 0, 2, 1, 2, 2, 2 }, place(0, 2, 0, 2, 0, 2));
	}

	@Test
	void atTheEndOfARowItGoesToTheNextRow() {
		assertArrayEquals(new int[] { 3, 0, 0, 1 }, place(3, 0, 3, 0));
	}

	@Test
	void withNothingFreeAfterItsPlaceItGoesLeft() {
		assertArrayEquals(new int[] { 3, 2, 2, 2 }, place(3, 2, 3, 2));
		assertArrayEquals(new int[] { 0, 2, 1, 2, 2, 2, 3, 2, 3, 1 }, place(0, 2, 0, 2, 0, 2, 0, 2, 0, 2));
	}

	@Test
	void aColumnOrRowOffTheCardCountsAsTheFirst() {
		assertArrayEquals(new int[] { 0, 1 }, place(7, 1));
		assertArrayEquals(new int[] { 2, 0 }, place(2, 3));
		assertArrayEquals(new int[] { 0, 2 }, place(-11, 2));
	}

	@Test
	void aColumnOrARowOfMinusElevenHidesAButton() {
		assertTrue(CommandCardModelBuilder.isHidden(0, -11));
		assertTrue(CommandCardModelBuilder.isHidden(-11, 2));
		assertTrue(CommandCardModelBuilder.isHidden(-11, -11));
		assertFalse(CommandCardModelBuilder.isHidden(0, 0));
		assertFalse(CommandCardModelBuilder.isHidden(-1, 3));
	}

	@Test
	void aFullCardHasNoPlace() {
		final boolean[] occupied = new boolean[CommandCardModel.SLOTS];
		java.util.Arrays.fill(occupied, true);
		assertEquals(-1, CommandCardModelBuilder.freeSlot(occupied, 1, 1));
	}
}
