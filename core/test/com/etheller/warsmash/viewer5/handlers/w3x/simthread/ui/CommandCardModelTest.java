package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** A cleared card has nothing left of the one before, however many buttons that had and however they came into it. */
class CommandCardModelTest {
	private static void fill(final CommandCardModel card, final int count) {
		card.clear();
		for (int i = 0; i < count; i++) {
			final CommandButtonModel button = card.nextButton();
			button.slot = i;
			button.id = 1 + i;
			button.tooltip.title = "Button";
		}
	}

	private static void assertCleared(final CommandCardModel card) {
		card.clear();
		assertEquals(0, card.buttonCount);
		for (final CommandButtonModel button : card.buttons) {
			assertEquals(-1, button.slot);
			assertEquals(-1, button.charges);
			assertEquals(0, button.id);
			assertNull(button.tooltip.title);
		}
	}

	@Test
	void aNewCard() {
		assertCleared(new CommandCardModel());
	}

	@Test
	void buttonsThatFoundNoPlace() {
		final CommandCardModel card = new CommandCardModel();
		fill(card, CommandCardModel.BUILD_CAPACITY);
		assertNull(card.nextButton());
		card.buttonCount = 3;
		assertCleared(card);
		fill(card, 20);
		card.buttonCount = 0;
		assertCleared(card);
	}

	@Test
	void aCopiedCard() {
		final CommandCardModel card = new CommandCardModel();
		final CommandCardModel copy = new CommandCardModel();
		copy.clear();
		fill(card, CommandCardModel.SLOTS);
		copy.copyFrom(card);
		assertCleared(copy);
	}
}
