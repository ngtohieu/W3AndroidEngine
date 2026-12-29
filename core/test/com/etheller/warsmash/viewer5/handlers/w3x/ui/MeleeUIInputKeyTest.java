package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;

class MeleeUIInputKeyTest {
	@Test
	void aButtonAnswersToItsOwnKeyInAnyLayout() {
		// Classic layout: Water Elemental on the second place of the top row keeps the data's key W.
		assertTrue(MeleeUIInput.slotMatches(false, 'W', 'W', Input.Keys.W, Input.Keys.W));
		// Stop in the same layout is on the third row; its key is S, so the grid's W does not press it.
		assertFalse(MeleeUIInput.slotMatches(false, 'S', 'W', Input.Keys.W, Input.Keys.W));
		// The grid layout gives the button its place's key; a key the player set on it wins over the place.
		assertTrue(MeleeUIInput.slotMatches(true, 'G', 'G', Input.Keys.G, Input.Keys.Q));
		assertFalse(MeleeUIInput.slotMatches(true, 'G', 'Q', Input.Keys.Q, Input.Keys.Q));
	}

	@Test
	void aButtonWithoutKeyAnswersToItsPlaceOnlyInTheGridLayout() {
		assertTrue(MeleeUIInput.slotMatches(true, '\0', 'X', Input.Keys.X, Input.Keys.X));
		assertFalse(MeleeUIInput.slotMatches(false, '\0', 'X', Input.Keys.X, Input.Keys.X));
		assertFalse(MeleeUIInput.slotMatches(true, '\0', 'Q', Input.Keys.Q, Input.Keys.X));
	}

	@Test
	void escapeAnswersToTheTildeKey() {
		assertTrue(MeleeUIInput.slotMatches(false, '~', ' ', Input.Keys.ESCAPE, Input.Keys.C));
	}

	@Test
	void aKeyWithoutNameIsNoLetter() {
		// Android's own codes of the Control keys (113, 114) have no name in libGDX; the key press must not fail on that.
		assertEquals(MeleeUIInput.NO_LETTER, MeleeUIInput.keyLetter(113));
		assertEquals(MeleeUIInput.NO_LETTER, MeleeUIInput.keyLetter(114));
		assertEquals(MeleeUIInput.NO_LETTER, MeleeUIInput.keyLetter(Input.Keys.CONTROL_LEFT));
		assertEquals('W', MeleeUIInput.keyLetter(Input.Keys.W));
		assertEquals(' ', MeleeUIInput.keyLetter(Input.Keys.SPACE));
	}

	@Test
	void keysWithoutCharacterPressNoButton() {
		final int[] keys = { Input.Keys.SHIFT_LEFT, Input.Keys.CONTROL_RIGHT, Input.Keys.ALT_LEFT, Input.Keys.F1,
				Input.Keys.F12, Input.Keys.LEFT, Input.Keys.UP, Input.Keys.ESCAPE, Input.Keys.TAB, Input.Keys.ENTER,
				113, 114 };
		for (final int key : keys) {
			final char letter = MeleeUIInput.keyLetter(key);
			// A button whose key is a space (a player's own key) must answer to the space bar only.
			assertFalse(MeleeUIInput.slotMatches(false, ' ', letter, key, Input.Keys.Q), Input.Keys.toString(key));
			assertFalse(MeleeUIInput.slotMatches(false, '\0', letter, key, Input.Keys.Q), Input.Keys.toString(key));
		}
		assertTrue(MeleeUIInput.slotMatches(false, ' ', MeleeUIInput.keyLetter(Input.Keys.SPACE), Input.Keys.SPACE,
				Input.Keys.Q));
	}

	@Test
	void theKeypadGivesTheInventorySlots() {
		final int[] sixSlots = { Input.Keys.NUMPAD_7, Input.Keys.NUMPAD_8, Input.Keys.NUMPAD_4, Input.Keys.NUMPAD_5,
				Input.Keys.NUMPAD_1, Input.Keys.NUMPAD_2 };
		for (int slot = 0; slot < sixSlots.length; slot++) {
			assertEquals(slot, KeyUse.inventorySlot(sixSlots[slot], 2));
		}
		for (final int key : new int[] { Input.Keys.NUMPAD_0, Input.Keys.NUMPAD_3, Input.Keys.NUMPAD_6,
				Input.Keys.NUMPAD_9, Input.Keys.NUM_7, Input.Keys.A }) {
			assertEquals(-1, KeyUse.inventorySlot(key, 2));
		}
		assertEquals(2, KeyUse.inventorySlot(Input.Keys.NUMPAD_9, 3));
		assertEquals(8, KeyUse.inventorySlot(Input.Keys.NUMPAD_3, 3));
	}

	@Test
	void controlAndShiftKeepADigitForItsGroup() {
		for (int key = Input.Keys.NUM_0; key <= Input.Keys.NUM_9; key++) {
			assertEquals(KeyUse.CONTROL_GROUP, KeyUse.of(key, 2, false, false, false));
			assertEquals(KeyUse.COMMAND, KeyUse.of(key, 2, false, false, true));
			assertEquals(KeyUse.CONTROL_GROUP, KeyUse.of(key, 2, false, true, true));
			assertEquals(KeyUse.CONTROL_GROUP, KeyUse.of(key, 2, true, false, true));
		}
	}

	@Test
	void theNumericPadIsTheInventorysWhereItHasASlot() {
		assertEquals(KeyUse.INVENTORY, KeyUse.of(Input.Keys.NUMPAD_7, 2, false, false, true));
		assertEquals(KeyUse.COMMAND, KeyUse.of(Input.Keys.NUMPAD_9, 2, false, false, true));
		assertEquals(KeyUse.INVENTORY, KeyUse.of(Input.Keys.NUMPAD_9, 3, false, false, true));
		assertEquals(KeyUse.COMMAND, KeyUse.of(Input.Keys.NUMPAD_7, 0, false, false, true));
		assertEquals('7', MeleeUIInput.keyLetter(Input.Keys.NUMPAD_7));
	}
}
