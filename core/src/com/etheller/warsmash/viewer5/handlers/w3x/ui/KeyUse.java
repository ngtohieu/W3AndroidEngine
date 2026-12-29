package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.Input;

/**
 * What a key does that the control groups, the inventory and the command card could all take. Measured on 1.29: a digit
 * chooses its control group as long as somebody lives in that, also when a command shows the digit. That the command has
 * it while the group is empty is our own addition; with Control or Shift the digit always belongs to the group. The
 * numeric pad uses the items of a unit with an inventory; there a command keeps its digit in the row above the letters,
 * and the pad's other keys press it as well.
 */
enum KeyUse {
	COMMAND, CONTROL_GROUP, INVENTORY;

	/**
	 * @param inventoryWidth the columns of the inventory, 0 when the unit has none
	 * @param groupHasUnits  whether somebody lives in the control group of a digit
	 * @param onCommandCard  whether a button of the command card has the key
	 */
	static KeyUse of(final int keycode, final int inventoryWidth, final boolean controlOrShift,
			final boolean groupHasUnits, final boolean onCommandCard) {
		if ((keycode >= Input.Keys.NUM_0) && (keycode <= Input.Keys.NUM_9)) {
			return onCommandCard && !controlOrShift && !groupHasUnits ? COMMAND : CONTROL_GROUP;
		}
		return inventorySlot(keycode, inventoryWidth) >= 0 ? INVENTORY : COMMAND;
	}

	/**
	 * The inventory slot a numeric keypad key uses: the keypad's two left columns, top to bottom, give the six slots (7 8 /
	 * 4 5 / 1 2); the nine-slot inventory takes the keypad as it lies (7 8 9 / 4 5 6 / 1 2 3).
	 *
	 * @return the slot index, or -1 for any other key
	 */
	static int inventorySlot(final int keycode, final int inventoryWidth) {
		if ((keycode < Input.Keys.NUMPAD_1) || (keycode > Input.Keys.NUMPAD_9)) {
			return -1;
		}
		final int digit = (keycode - Input.Keys.NUMPAD_0);
		final int row = 2 - ((digit - 1) / 3);
		final int column = (digit - 1) % 3;
		return column < inventoryWidth ? (row * inventoryWidth) + column : -1;
	}
}
